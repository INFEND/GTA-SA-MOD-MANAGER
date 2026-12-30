package com.infend.gtamodmanager;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import androidx.core.content.FileProvider;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class AutoInstallActivity extends Activity {
 static final String PKG="com.rockstargames.gtasa";
 static final int PICK=401,KEY=402;
 static final String PREF="auto-apk-workshop";
 final ExecutorService worker=Executors.newSingleThreadExecutor();
 volatile CompletableFuture<ConflictGuard.Choice> pendingConflict;
 boolean busy,alive=true,direct,installPending,chooseOnStart;LinearLayout body;ProgressDialog progress;String last="";int accent=0xff72e0a0;
 @Override public void onCreate(Bundle saved){super.onCreate(saved);direct=getIntent().getBooleanExtra("direct",false);render();
   if(saved==null&&Environment.isExternalStorageManager()){
     String archive=getIntent().getStringExtra("download");
     if(archive!=null){try{
       File base=new File(getFilesDir(),"mod-downloads").getCanonicalFile(),file=new File(archive).getCanonicalFile();
       if(!file.toPath().startsWith(base.toPath())||!file.isFile()||!RecursiveArchives.FORMATS.contains(ModEngine.extension(file.getName())))throw new IOException("Архив недоступен");
       process(List.of(Uri.fromFile(file)));
     }catch(Exception e){alert(e.getMessage());}}else if(getIntent().getBooleanExtra("pick",false))pick();
   }
 }
 @Override public void onResume(){super.onResume();if(!busy&&body!=null)render();if(installPending&&getPackageManager().canRequestPackageInstalls()){installPending=false;installApk();}}
 @Override public void onDestroy(){alive=false;CompletableFuture<ConflictGuard.Choice> waiting=pendingConflict;if(waiting!=null)waiting.complete(ConflictGuard.Choice.CANCEL);worker.shutdown();super.onDestroy();}
 @Override public void onBackPressed(){if(!busy)super.onBackPressed();}
 android.content.SharedPreferences prefs(){return getSharedPreferences(PREF,MODE_PRIVATE);}
 File remembered(){String path=prefs().getString("apk","");return path.isEmpty()?null:new File(path);}
 void label(String s,int size){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(size>17?accent:0xffcccccc);v.setPadding(10,12,10,12);body.addView(v);}
 void button(String name,Runnable r){Button b=new Button(this);b.setText(name);b.setAllCaps(false);b.setTextColor(accent);b.setOnClickListener(v->{if(!busy)r.run();});body.addView(b);}
 void render(){
   ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(Color.BLACK);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(16,16,16,16);scroll.addView(body);setContentView(scroll);
   scroll.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets x=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(x.left,x.top,x.right,x.bottom);return i;});scroll.requestApplyInsets();
   label(direct?"APK-МАСТЕРСКАЯ":"АВТОУСТАНОВКА",23);
   if(!Environment.isExternalStorageManager()){button("Разрешить доступ к файлам",()->startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName()))));return;}
   File f=remembered();label("APK: "+(f==null?"не выбран":f.getName()+(f.isFile()?"":" · отсутствует"))+"\nКлюч: "+(WorkshopVault.configured(this)?"сохранён локально":"не настроен"),14);
   button("Выбрать / изменить APK",this::chooseApk);button("Настроить ключ подписи один раз",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),KEY));
   if(WorkshopVault.configured(this))button("Удалить сохранённый ключ",()->job("Удаление ключа",()->{WorkshopVault.clear(this);return ()->render();}));
   button("＋ Выбрать несколько модов и установить",this::pick);button("Выбрать в системном проводнике",this::systemPick);
   if(f!=null)button("Установить подготовленный APK",this::installApk);
   button("Ручная мастерская / откат",()->startActivity(new Intent(this,ApkWorkshopActivity.class).putExtra("apk",prefs().getString("apk",""))));
   label("Выбирай только доверенные архивы. Перед импортом полностью закрой GTA. Поддерживаются вложенные ZIP/RAR/7Z до 8 уровней. Моды включаются автоматически. Без IMG автоустановка не открывает APK и не требует ключ. В мастерской при прямой замене ресурсов подпись и резервная копия обязательны. Android может запросить подтверждение установки.",13);
   if(!last.isEmpty()){label(last,14);button("Копировать отчёт",()->((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("GMM",last)));}
 }
 void alert(String s){if(alive)new AlertDialog.Builder(this).setTitle("GTA SA MOD MANAGER").setMessage(s).setPositiveButton("OK",null).show();}
 File downloadRoot()throws IOException{return new File(Environment.getExternalStorageDirectory(),"Download").getCanonicalFile();}
 File checked(File raw)throws IOException{
   if(raw==null)throw new IOException("Сначала выбери APK в мастерской");
   File f=raw.getCanonicalFile();if(!f.toPath().startsWith(downloadRoot().toPath())||!f.isFile()||Files.isSymbolicLink(raw.toPath())||!f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")||f.length()<=0||f.length()>ApkEditor.MAX)throw new IOException("Нужен APK в Download до 3900 МиБ");return f;
 }
 PackageInfo metadata(File f)throws Exception{
   PackageManager pm=getPackageManager();PackageInfo i=pm.getPackageInfo(PKG,PackageManager.GET_SIGNING_CERTIFICATES),p=pm.getPackageArchiveInfo(f.getAbsolutePath(),PackageManager.GET_SIGNING_CERTIFICATES);
   if(i.applicationInfo==null||i.applicationInfo.splitSourceDirs!=null&&i.applicationInfo.splitSourceDirs.length>0||p==null||p.applicationInfo==null||!PKG.equals(p.packageName)||p.getLongVersionCode()!=i.getLongVersionCode())throw new IOException("Нужен одиночный APK установленной версии GTA");
   return p;
 }
 byte[] cert()throws Exception{PackageInfo i=getPackageManager().getPackageInfo(PKG,PackageManager.GET_SIGNING_CERTIFICATES);if(i.signingInfo==null||i.signingInfo.getApkContentsSigners().length!=1)throw new IOException("Не удалось получить сертификат GTA");return i.signingInfo.getApkContentsSigners()[0].toByteArray();}
 void chooseApk(){
   try{File[] all=downloadRoot().listFiles(f->f.isFile()&&f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")&&!f.getName().contains(".gmm-backup-")&&!f.getName().startsWith("."));
     List<File> files=all==null?new ArrayList<>():new ArrayList<>(Arrays.asList(all));files.sort(Comparator.comparing(File::getName));List<String> rows=new ArrayList<>();rows.add("Ввести путь внутри Download");for(File f:files)rows.add(f.getName());
     new AlertDialog.Builder(this).setTitle("Выбрать APK GTA").setItems(rows.toArray(new String[0]),(d,w)->{if(w==0){EditText e=new EditText(this);e.setHint("Подпапка/игра.apk");new AlertDialog.Builder(this).setView(e).setNegativeButton("Отмена",null).setPositiveButton("Выбрать",(q,k)->{try{remember(new File(downloadRoot(),e.getText().toString()));}catch(Exception ex){alert(ex.getMessage());}}).show();}else remember(files.get(w-1));}).setNegativeButton("Отмена",null).show();
   }catch(Exception e){alert(e.getMessage());}
 }
 void remember(File raw){job("Проверка APK",()->{File f=checked(raw);metadata(f);ApkEditor.requireCert(ApkEditor.verifiedCert(f),cert());prefs().edit().putString("apk",f.getAbsolutePath()).apply();return ()->render();});}
 void pick(){try{new ArchivePicker(this,this::process).show();}catch(IOException e){alert(e.getMessage());}}
 void systemPick(){startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),PICK);}
 @Override protected void onActivityResult(int request,int result,Intent data){
   super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null)return;
   if(request==KEY&&data.getData()!=null){keyDialog(data.getData());return;}
   if(request!=PICK)return;LinkedHashSet<Uri> uris=new LinkedHashSet<>();
   if(data.getClipData()!=null)for(int i=0;i<data.getClipData().getItemCount();i++){Uri u=data.getClipData().getItemAt(i).getUri();if(u!=null)uris.add(u);}
   if(data.getData()!=null)uris.add(data.getData());
   ArrayList<Uri> extra=data.getParcelableArrayListExtra(Intent.EXTRA_STREAM);if(extra!=null)for(Uri u:extra)if(u!=null)uris.add(u);
   if(!uris.isEmpty())process(new ArrayList<>(uris));else alert("Проводник не передал ни одного файла");
 }
 void keyDialog(Uri uri){
   LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);Spinner format=new Spinner(this);format.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"PKCS12","JKS","BKS"}));form.addView(format);
   EditText pass=new EditText(this),alias=new EditText(this),keypass=new EditText(this);pass.setHint("Пароль хранилища");alias.setHint("Alias (если несколько)");keypass.setHint("Пароль ключа (если другой)");for(EditText e:new EditText[]{pass,keypass})e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);form.addView(pass);form.addView(alias);form.addView(keypass);
   new AlertDialog.Builder(this).setTitle("Настройка подписи один раз").setMessage("Ключ будет зашифрован Android Keystore и сохранён только на телефоне. Нужен закрытый ключ установленной GTA. Пароль не сохраняется.").setView(form).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(d,w)->{
     String kind=format.getSelectedItem().toString(),a=alias.getText().toString();char[] p=pass.getText().toString().toCharArray(),k=keypass.getText().toString().toCharArray();pass.getText().clear();keypass.getText().clear();
     job("Импорт ключа",()->{try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Нет доступа");ApkEditor.Key key=ApkEditor.readKey(in,kind,p,a,k);ApkEditor.requireCert(key.cert.getEncoded(),cert());WorkshopVault.save(this,key);return ()->render();}finally{Arrays.fill(p,'\0');Arrays.fill(k,'\0');}});
   }).show();
 }
 String display(Uri uri)throws IOException{
   if("file".equals(uri.getScheme()))return localFile(uri).getName();
   try(android.database.Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)return c.getString(0);}
   throw new IOException("Имя файла недоступно");
 }
 File localFile(Uri uri)throws IOException{
   File raw=new File(uri.getPath()),file=raw.getCanonicalFile(),downloads=new File(getFilesDir(),"mod-downloads").getCanonicalFile();
   boolean privateDownload=file.toPath().startsWith(downloads.toPath());
   if(!file.isFile()||!ArchivePicker.supported(file.getName())||Files.isSymbolicLink(raw.toPath())||(!privateDownload&&!ArchivePicker.within(Environment.getExternalStorageDirectory(),raw)))throw new IOException("Недопустимый путь мода");
   return file;
 }
 InputStream openMod(Uri uri)throws IOException{return "file".equals(uri.getScheme())?new FileInputStream(localFile(uri)):getContentResolver().openInputStream(uri);}
 ConflictGuard.Choice resolveConflict(List<ConflictGuard.Hit> hits)throws IOException{
   CompletableFuture<ConflictGuard.Choice> answer=new CompletableFuture<>();pendingConflict=answer;
   runOnUiThread(()->{
     if(!alive||isFinishing()){answer.complete(ConflictGuard.Choice.CANCEL);return;}
     StringBuilder msg=new StringBuilder("Совпадающие ресурсы с разным содержимым: "+hits.size()+"\n");
     Set<String> mods=new LinkedHashSet<>();for(ConflictGuard.Hit hit:hits){mods.add(hit.mod);}
     for(int i=0;i<Math.min(30,hits.size());i++)msg.append("\n• ").append(hits.get(i).text());
     msg.append("\n\nОбъединить: оба мода активны, жёлтый индикатор покажет причину. Ресурсы не сливаются физически; результат зависит от приоритета загрузчика.");
     msg.append("\nОтключить другие: сохранить их папки в отключённых (").append(mods.size()).append(").");
     AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Конфликт модов").setMessage(msg.toString())
       .setPositiveButton("Объединить",(d,w)->answer.complete(ConflictGuard.Choice.MERGE))
       .setNeutralButton("Отключить другие",(d,w)->answer.complete(ConflictGuard.Choice.DISABLE))
       .setNegativeButton("Отмена",(d,w)->answer.complete(ConflictGuard.Choice.CANCEL)).create();
     dialog.setOnDismissListener(d->answer.complete(ConflictGuard.Choice.CANCEL));dialog.show();
     if(mods.stream().anyMatch(n->!ConflictGuard.switchable(n)))dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);
   });
   try{return answer.get();}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("Установка прервана",e);}catch(ExecutionException e){throw new IOException("Ошибка выбора конфликта",e);}finally{pendingConflict=null;}
 }
 void process(List<Uri> uris){
   job("Автоматическая установка",()->{
     AutoRouter.Result report=new AutoRouter.Result();File root=getExternalFilesDir(null);if(root==null)throw new IOException("Внешнее хранилище недоступно");
     boolean patched=false;report.line("Выбрано файлов: "+uris.size());
     try(BatchWorkspace workspace=BatchWorkspace.open(root.toPath())){Path work=workspace.work;if(workspace.cleaned>0)report.line("Очищено временных папок прошлых автоустановок: "+workspace.cleaned);
       ModEngine engine=null;try{engine=new ModEngine(Environment.getExternalStorageDirectory().toPath().resolve("GTASA"));}catch(IOException ex){report.line("! Mod Loader недоступен: "+ex.getMessage());}
       if(!direct&&engine==null)report.line("! Mod Loader отсутствует. Только IMG могут быть направлены в APK.");
       int index=0;for(Uri uri:uris){
         String name="Архив "+(++index);int start=report.installed.size();
         try{
           name=display(uri);step("Архив "+index+"/"+uris.size()+" · "+((index-1)*100L/uris.size())+"% очереди\nРаспаковка: "+name);
           Path part=Files.createTempDirectory(work,"package-");List<RecursiveArchives.Item> items;
           try(InputStream in=openMod(uri)){if(in==null)throw new IOException("Нет доступа");items=RecursiveArchives.unpack(part,in,name);}
           if(engine!=null)AutoRouter.installLoader(engine,Environment.getExternalStorageDirectory().toPath(),name,items,direct,report,this::resolveConflict);
           else AutoRouter.withoutLoader(items,direct,report);
           report.line("Пакет "+index+": "+name);
           // Loader-only data no longer needed. Retain APK candidates until final combined rewrite.
           Set<File> keep=new HashSet<>();for(var x:report.apk)keep.add(x.file);for(var x:items)if(!keep.contains(x.file))Files.deleteIfExists(x.file.toPath());
         }catch(Exception ex){report.skip(name+" · "+ex.getMessage());}
         finally{if(report.installed.size()>start)try{new InstallHistory(new File(getFilesDir(),"install-history").toPath()).save(name,new ArrayList<>(report.installed.subList(start,report.installed.size())));}catch(Exception ex){report.line("! Моды установлены, но запись истории не сохранена: "+ex.getMessage());}}
       }
       if(report.apk.isEmpty()){
         report.line("✓ APK и подпись пропущены: нет ресурсов для APK.");
       }else{
         try{
           File apk=checked(remembered());AutoApk.Plan plan=AutoApk.plan(apk,work,report.apk,report,this::step);
           if(plan.files.isEmpty()&&plan.inner.isEmpty())report.line("✓ Пересборка и подпись пропущены: нет подходящих замен.");
           else{
             PackageInfo metadata=metadata(apk);byte[] cert=cert(),initial=ApkEditor.hash(apk);ApkEditor.requireCert(ApkEditor.verifiedCert(apk),cert);ApkEditor.Key key=WorkshopVault.load(this);ApkEditor.requireCert(key.cert.getEncoded(),cert);
             if(apk.getUsableSpace()<apk.length()*3+256L*1024*1024)throw new IOException("Недостаточно места для пересборки и копии");
             int count=AutoApk.materialize(plan,work,this::step);
             File unsigned=File.createTempFile(".gmm-auto-unsigned-",".apk",apk.getParentFile()),signed=null;
             try{signed=File.createTempFile(".gmm-auto-signed-",".apk",apk.getParentFile());step("Сборка APK");ApkEditor.rewrite(apk,unsigned,plan.files,this::step);step("Подпись APK");ApkEditor.sign(unsigned,signed,key,metadata.applicationInfo.minSdkVersion);metadata(signed);ApkEditor.requireCert(ApkEditor.verifiedCert(signed),cert);ApkEditor.verifyContent(apk,signed,plan.files,this::step);Files.deleteIfExists(unsigned.toPath());File backup=ApkEditor.commit(apk,signed,initial,this::step);patched=true;report.active+=count;report.line("✓ APK: "+count+" замен. Оригинал: "+backup.getName());}
             finally{Files.deleteIfExists(unsigned.toPath());if(signed!=null)Files.deleteIfExists(signed.toPath());}
           }
         }catch(Exception e){report.skip("APK не изменён: "+e.getMessage()+"; компоненты для APK не установлены");for(var item:report.apk)report.line("Не установлен в APK: "+item.path);}
       }
       final boolean launch=patched;String result=report.report();return ()->{last=result;render();if(launch)installApk();};
     }
   });
 }
 void installApk(){
   if(!getPackageManager().canRequestPackageInstalls()){installPending=true;try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}catch(Exception e){installPending=false;alert(e.getMessage());}return;}
   job("Проверка перед установкой",()->{File apk=checked(remembered());metadata(apk);ApkEditor.requireCert(ApkEditor.verifiedCert(apk),cert());return ()->{try{Uri u=FileProvider.getUriForFile(this,getPackageName()+".updates",apk);startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(u,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){alert(e.getMessage());}};});
 }
 interface Task{Runnable run()throws Exception;}
 void step(String s){runOnUiThread(()->{if(alive&&progress!=null)progress.setMessage(s);});}
 void job(String title,Task task){if(busy)return;busy=true;progress=ProgressDialog.show(this,title,"Подготовка…",true,false);worker.execute(()->{try{Runnable done=task.run();runOnUiThread(()->{if(!alive)return;progress.dismiss();progress=null;busy=false;if(done!=null)done.run();});}catch(Exception e){runOnUiThread(()->{if(!alive)return;progress.dismiss();progress=null;busy=false;alert("Ошибка: "+e.getMessage());});}});}
}
