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
 volatile BatchControl queue;
 static final int INSTALL_PERMISSION=403;
 boolean busy,alive=true,direct,installPending,chooseOnStart;LinearLayout body;String last="";int accent=0xff72e0a0;String operationTitle="",operationStage="",operationBytes="";int archiveDone,archiveTotal;boolean operationCollapsed,controlsLocked,operationPaused;TextView stageText,byteText,queueText,pauseBtn,stopBtn;ProgressBar operationBar;
 final rikka.shizuku.Shizuku.OnRequestPermissionResultListener installPermission=(code,result)->{if(code==INSTALL_PERMISSION)runOnUiThread(()->{if(!alive)return;if(result==PackageManager.PERMISSION_GRANTED)installPrivileged();else alert("Разрешение Shizuku не предоставлено. Можно использовать системную установку.");});};
 @Override public void onCreate(Bundle saved){GarageUi.applyTheme(this);super.onCreate(saved);rikka.shizuku.Shizuku.addRequestPermissionResultListener(installPermission);direct=getIntent().getBooleanExtra("direct",false);render();
   if(saved==null&&Environment.isExternalStorageManager()){
     String archive=getIntent().getStringExtra("download");
     if(archive!=null){try{
       File base=new File(getFilesDir(),"mod-downloads").getCanonicalFile(),file=new File(archive).getCanonicalFile();
       if(!file.toPath().startsWith(base.toPath())||!file.isFile()||!RecursiveArchives.FORMATS.contains(ModEngine.extension(file.getName())))throw new IOException("Архив недоступен");
       process(List.of(Uri.fromFile(file)));
     }catch(Exception e){alert(e.getMessage());}}else if(getIntent().getBooleanExtra("scan",false))discover();else if(getIntent().getBooleanExtra("pick",false))pick();
   }
 }
 @Override public void onResume(){super.onResume();if(!busy&&body!=null)render();if(installPending&&getPackageManager().canRequestPackageInstalls()){installPending=false;installSystem();}}
 @Override public void onDestroy(){alive=false;rikka.shizuku.Shizuku.removeRequestPermissionResultListener(installPermission);BatchControl q=queue;if(q!=null)q.stop();CompletableFuture<ConflictGuard.Choice> waiting=pendingConflict;if(waiting!=null)waiting.complete(ConflictGuard.Choice.CANCEL);worker.shutdown();super.onDestroy();}
 @Override public void onBackPressed(){if(!busy)super.onBackPressed();}
 GamePaths paths(){return new GamePaths(Environment.getExternalStorageDirectory().toPath());}
 String gameVersion(){try{return getPackageManager().getPackageInfo(PKG,0).versionName;}catch(Exception e){return null;}}
 boolean amlMode(){return paths().aml(gameVersion());}
 android.content.SharedPreferences prefs(){return getSharedPreferences(PREF,MODE_PRIVATE);}
 File remembered(){String path=prefs().getString("apk","");return path.isEmpty()?null:new File(path);}
 void label(String s,int size){GarageUi.append(body,size>17?GarageUi.heading(this,s):GarageUi.caption(this,s),7);}
 void button(String name,Runnable r){TextView v=GarageUi.action(this,name,OutlineIcon.type(name),accent,false,()->{if(!busy)r.run();});v.setEnabled(!busy);v.setAlpha(busy?.65f:1f);GarageUi.append(body,v,7);}
 void primary(String name,String icon,Runnable r){TextView v=GarageUi.action(this,name,icon,accent,true,()->{if(!busy)r.run();});v.setEnabled(!busy);v.setAlpha(busy?.65f:1f);GarageUi.append(body,v,9);}
 void render(){
   accent=GarageUi.accent(this);LinearLayout root=GarageUi.shell(this);root.addView(GarageUi.toolbar(this,direct?"APK-мастерская":"Автоустановка","INFEND · "+BuildConfig.VERSION_NAME,accent,()->{if(!busy)finish();},"back",null,"",""));
   if(busy)root.addView(operationPanel());
   body=GarageUi.scrollBody(this,root);
   if(!Environment.isExternalStorageManager()){primary("Разрешить доступ к файлам","shield",()->startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName()))));return;}
   File f=remembered();
   if(!direct){primary("Выбрать моды и установить","plus",this::pick);button("Автопоиск модов в Download",this::discover);button("Выбрать в системном проводнике",this::systemPick);}
   LinearLayout info=GarageUi.card(this);info.addView(GarageUi.text(this,f==null?"APK не выбран":f.getName(),17,GarageUi.TEXT,true));
   if(f!=null)info.addView(GarageUi.caption(this,f.isFile()?String.format(Locale.ROOT,"%.2f ГиБ",f.length()/1073741824.0):"Файл отсутствует"));
   boolean key=WorkshopVault.configured(this);info.addView(GarageUi.text(this,key?"●  Ключ сохранён локально":"○  Ключ не настроен",13,key?GarageUi.GREEN:GarageUi.WARN,true));GarageUi.append(body,info,9);
   if(direct)primary("Выбрать / изменить APK","apk",this::chooseApk);else button("Выбрать / изменить APK",this::chooseApk);
   button("Настроить ключ подписи один раз",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),KEY));
   if(key)button("Удалить сохранённый ключ",()->job("Удаление ключа",()->{WorkshopVault.clear(this);return ()->render();}));
   if(direct){primary("Выбрать несколько модов и установить","plus",this::pick);button("Автопоиск модов в Download",this::discover);button("Выбрать в системном проводнике",this::systemPick);}
   label("Установка и восстановление",19);
   CheckBox shizuku=new CheckBox(this);shizuku.setText("Устанавливать GTA через Shizuku (с разрешением)");shizuku.setChecked(prefs().getBoolean("shizuku-install",false));GarageUi.checkTint(shizuku,accent);shizuku.setEnabled(!busy);GarageUi.append(body,shizuku,8);
   shizuku.setOnCheckedChangeListener((v,checked)->prefs().edit().putBoolean("shizuku-install",checked).apply());
   if(f!=null){button("Установить подготовленный APK",this::installApk);button("Установить системным способом",this::installSystem);button("Восстановить отдельные ресурсы APK",this::recoveryMenu);button("Восстановить файлы внутри IMG",this::imgRecoveryMenu);}
   button("Ручная мастерская / откат",()->startActivity(new Intent(this,ApkWorkshopActivity.class).putExtra("apk",prefs().getString("apk",""))));
   label((amlMode()?"GTA 2.10 AML · "+paths().root+"\nCLEO: "+paths().cleo+"\n":"")+"Выбирай только доверенные архивы и ARM64 .so: они исполняют код в GTA. Закрой игру. APK и ключ не нужны для файлов с подтверждённым внешним путём.",13);
   if(!last.isEmpty()){label("Последний отчёт",19);LinearLayout report=GarageUi.card(this);report.addView(GarageUi.text(this,last,13,GarageUi.TEXT,false));GarageUi.append(body,report,8);button("Копировать отчёт",()->((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("GMM",last)));}
 }
 LinearLayout operationPanel(){
   LinearLayout wrapper=GarageUi.column(this);wrapper.setPadding(GarageUi.dp(this,16),0,GarageUi.dp(this,16),GarageUi.dp(this,8));
   LinearLayout card=GarageUi.card(this);wrapper.addView(card);
   LinearLayout header=GarageUi.row(this);TextView title=GarageUi.text(this,operationTitle,16,GarageUi.TEXT,true);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
   TextView collapse=GarageUi.chip(this,operationCollapsed?"Развернуть":"Свернуть",accent,false,()->{operationCollapsed=!operationCollapsed;render();});header.addView(collapse);GarageUi.append(card,header,7);
   queueText=GarageUi.text(this,"",13,accent,true);GarageUi.append(card,queueText,5);
   operationBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);operationBar.setMax(100);operationBar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));operationBar.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(accent));GarageUi.append(card,operationBar,6);
   stageText=GarageUi.text(this,"",13,GarageUi.TEXT,false);byteText=GarageUi.text(this,"",12,GarageUi.MUTED,false);GarageUi.append(card,stageText,6);GarageUi.append(card,byteText,6);
   stageText.setVisibility(operationCollapsed?View.GONE:View.VISIBLE);byteText.setVisibility(operationCollapsed?View.GONE:View.VISIBLE);
   BatchControl control=queue;if(control!=null){
     LinearLayout controls=GarageUi.row(this);pauseBtn=GarageUi.chip(this,operationPaused?"Продолжить":"Пауза",accent,false,()->{if(controlsLocked)return;boolean pause=control.pause();operationPaused=pause;pauseBtn.setText(pause?"Продолжить":"Пауза");operationStage=pause?"Пауза после текущего архива…":"Продолжение…";updateOperation();});
     stopBtn=GarageUi.chip(this,"Остановить",GarageUi.WARN,false,()->{control.stop();controlsLocked=true;operationStage="Остановка после текущего архива…";updateOperation();});
     controls.addView(pauseBtn,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=GarageUi.dp(this,6);controls.addView(stopBtn,p);GarageUi.append(card,controls,0);
   }else{pauseBtn=null;stopBtn=null;}updateOperation();return wrapper;
 }
 void updateOperation(){
   if(!busy||operationBar==null)return;boolean known=archiveTotal>0&&!controlsLocked;
   queueText.setText(known?"Архивы: "+archiveDone+" / "+archiveTotal+" · "+(archiveDone*100/archiveTotal)+"%": "Обработка");
   operationBar.setIndeterminate(!known);if(known)operationBar.setProgress(archiveDone*100/archiveTotal);
   stageText.setText(operationStage);byteText.setText(operationBytes);if(pauseBtn!=null){pauseBtn.setEnabled(!controlsLocked);pauseBtn.setAlpha(controlsLocked?.4f:1f);}if(stopBtn!=null){stopBtn.setEnabled(!controlsLocked);stopBtn.setAlpha(controlsLocked?.4f:1f);}
 }
 void queueProgress(int done,int total){runOnUiThread(()->{if(alive&&busy){archiveDone=done;archiveTotal=total;operationBytes="";updateOperation();}});}
 void lockQueue(){runOnUiThread(()->{if(alive&&busy){controlsLocked=true;operationBytes="";updateOperation();}});}
 InputStream measured(InputStream input,Uri uri){
   long size=-1;try{if("file".equals(uri.getScheme()))size=localFile(uri).length();else try(android.database.Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.SIZE},null,null,null)){if(c!=null&&c.moveToFirst()&&!c.isNull(0))size=c.getLong(0);}}catch(Exception ignored){}
   final long total=size;return new FilterInputStream(input){long bytes,start=SystemClock.elapsedRealtime(),last=start;
     void report(long n){if(n<=0)return;bytes+=n;long now=SystemClock.elapsedRealtime();if(now-last<250&&bytes!=total)return;last=now;double rate=bytes/(Math.max(1,now-start)/1000.0)/1048576.0;
       String line=String.format(Locale.ROOT,"Чтение: %.1f МБ%s · %.1f МБ/с",bytes/1048576.0,total>0?String.format(Locale.ROOT," / %.1f МБ",total/1048576.0):"",rate);
       runOnUiThread(()->{if(alive&&busy){operationBytes=line;updateOperation();}});
     }
     @Override public int read()throws IOException{int n=in.read();if(n>=0)report(1);return n;}
     @Override public int read(byte[] b,int off,int len)throws IOException{int n=in.read(b,off,len);report(n);return n;}
   };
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
 void pick(){
   if(!prefs().getBoolean("download-scan-initialized",false)){discover();return;}
   openPicker(false);
 }
 void openPicker(boolean library){try{new ArchivePicker(this,this::process,library).show();}catch(IOException e){alert(e.getMessage());}}
 void discover(){
   job("Автопоиск модов",()->{
     File root=getExternalFilesDir(null);if(root==null)throw new IOException("Хранилище недоступно");
     File downloads=downloadRoot();Files.createDirectories(downloads.toPath());
     try(BatchWorkspace workspace=BatchWorkspace.open(root.toPath())){
       ModDiscovery.Result result=ModDiscovery.scan(downloads.toPath(),workspace.work,this::step);
       prefs().edit().putBoolean("download-scan-initialized",true).apply();
       return ()->{last=result.report();render();openPicker(true);};
     }
   });
 }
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
     msg.append(amlMode()?"\n\nОбъединить: оба пакета остаются включёнными, но общий файл берётся из последнего включённого пакета. Исходный файл резервируется.":"\n\nОбъединить: оба мода активны, жёлтый индикатор покажет причину. Результат зависит от приоритета загрузчика.");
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
   if(busy)return;BatchControl control=new BatchControl();queue=control;
   job("Автоматическая установка",()->{
     AutoRouter.Result report=new AutoRouter.Result();File root=getExternalFilesDir(null);if(root==null)throw new IOException("Внешнее хранилище недоступно");
     boolean patched=false;report.line("Выбрано файлов: "+uris.size());
     try(BatchWorkspace workspace=BatchWorkspace.open(root.toPath())){Path work=workspace.work;if(workspace.cleaned>0)report.line("Очищено временных папок прошлых автоустановок: "+workspace.cleaned);
       ModEngine engine=null;try{engine=paths().engine(gameVersion());}catch(IOException ex){report.line("! Каталог GTA недоступен: "+ex.getMessage());}
       if(!direct&&engine==null)report.line("! Каталог GTA отсутствует. Только подтверждённые ресурсы могут быть направлены в APK.");
       int index=0;queueProgress(0,uris.size());for(Uri uri:uris){
         if(!control.checkpoint()){report.line("Очередь остановлена; уже установленные моды сохранены.");break;}
         String name="Архив "+(++index);int start=report.installed.size();
         try{
           name=display(uri);step("Архив "+index+"/"+uris.size()+" · "+((index-1)*100L/uris.size())+"% очереди\nРаспаковка: "+name);
           Path part=Files.createTempDirectory(work,"package-");List<RecursiveArchives.Item> items;
           try(InputStream in=openMod(uri)){if(in==null)throw new IOException("Нет доступа");items=RecursiveArchives.unpack(part,measured(in,uri),name);}
           if(amlMode()&&"file".equals(uri.getScheme())&&!RecursiveArchives.FORMATS.contains(ModEngine.extension(name))&&items.size()==1){Path file=localFile(uri).toPath();Path library=paths().storage.resolve("Download/GTASAMODS");Path download=paths().storage.resolve("Download");Path base=file.startsWith(library)?library:file.startsWith(download)?download:null;if(base!=null){String rel=base.relativize(file).toString().replace('\\','/');items=List.of(new RecursiveArchives.Item(rel,items.get(0).file));}}
           if(engine!=null)AutoRouter.installLoader(engine,Environment.getExternalStorageDirectory().toPath(),name,items,direct,report,this::resolveConflict);
           else AutoRouter.withoutLoader(items,direct,report);
           report.line("Пакет "+index+": "+name);
           for(InstallHistory.Item installed:report.installed.subList(start,report.installed.size()))if(installed.type.equals("mod"))try{ModPreviews.save(this,installed.name,items);}catch(Exception ex){report.line("! Миниатюра не сохранена: "+ex.getMessage());}
           // Loader-only data no longer needed. Retain APK candidates until final combined rewrite.
           Set<File> keep=new HashSet<>();for(var x:report.apk)keep.add(x.file);for(var x:items)if(!keep.contains(x.file))Files.deleteIfExists(x.file.toPath());
         }catch(Exception ex){report.skip(name+" · "+ex.getMessage());}
         finally{queueProgress(index,uris.size());if(report.installed.size()>start)try{new InstallHistory(new File(getFilesDir(),amlMode()?"install-history-210":"install-history").toPath()).save(name,new ArrayList<>(report.installed.subList(start,report.installed.size())));}catch(Exception ex){report.line("! Моды установлены, но запись истории не сохранена: "+ex.getMessage());}}
       }
       if(!control.seal()){report.line("APK-этап отменён. Уже установленные компоненты сохранены.");for(var x:report.apk)report.line("Не установлен в APK: "+x.path);}
       else if(report.apk.isEmpty()){
         report.line("✓ APK и подпись пропущены: нет ресурсов для APK.");
       }else{
         lockQueue();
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
 void recoveryMenu(){selectRecoveryBackup(false);}
 void imgRecoveryMenu(){selectRecoveryBackup(true);}
 void selectRecoveryBackup(boolean inner){
   File original=remembered();if(original==null)return;
   try{
     File apk=checked(original);File[] backups=apk.getParentFile().listFiles(x->x.isFile()&&x.getName().startsWith(apk.getName()+".gmm-backup-")&&x.getName().endsWith(".apk"));
     if(backups==null||backups.length==0){alert("Нет резервных APK");return;}Arrays.sort(backups,Comparator.comparing(File::getName).reversed());
     new AlertDialog.Builder(this).setTitle("Источник оригинальных ресурсов").setItems(Arrays.stream(backups).map(File::getName).toArray(String[]::new),(d,w)->{if(inner)chooseRecoveryImg(apk,backups[w]);else recoveryInspect(apk,backups[w]);}).setNegativeButton("Отмена",null).show();
   }catch(Exception e){alert(e.getMessage());}
 }
 void chooseRecoveryImg(File original,File backup){
   job("Поиск изменённых IMG",()->{File apk=checked(original),old=checked(backup);metadata(apk);metadata(old);byte[] expected=cert();ApkEditor.requireCert(ApkEditor.verifiedCert(apk),expected);ApkEditor.requireCert(ApkEditor.verifiedCert(old),expected);
     List<String> names=new ArrayList<>();for(String n:ApkResourceRecovery.different(apk,old))if(AutoRouter.isImg(n))names.add(n);
     return ()->{if(names.isEmpty()){alert("Изменённых IMG нет");return;}new AlertDialog.Builder(this).setTitle("Выбери IMG").setItems(names.toArray(new String[0]),(d,w)->inspectImgRecovery(apk,old,names.get(w))).setNegativeButton("Отмена",null).show();};
   });
 }
 void inspectImgRecovery(File apk,File old,String name){
   job("Сравнение файлов внутри IMG",()->{File root=getExternalFilesDir(null);if(root==null)throw new IOException("Хранилище недоступно");
     try(BatchWorkspace workspace=BatchWorkspace.open(root.toPath())){
       File current=Files.createTempFile(workspace.work,"current-",".img").toFile(),backup=Files.createTempFile(workspace.work,"backup-",".img").toFile();
       ApkEditor.extract(checked(apk),name,current);ApkEditor.extract(checked(old),name,backup);
       List<String> changed=ImgResourceRecovery.different(current,backup,this::step);
       return ()->{if(changed.isEmpty()){alert("Нет отличающихся записей, существующих в обеих версиях IMG");return;}
         boolean[] selected=new boolean[changed.size()];new AlertDialog.Builder(this).setTitle("Восстановить файлы · "+name).setMultiChoiceItems(changed.toArray(new String[0]),selected,(d,w,v)->selected[w]=v).setNegativeButton("Отмена",null).setPositiveButton("Восстановить",(d,w)->{
           List<String> chosen=new ArrayList<>();for(int i=0;i<selected.length;i++)if(selected[i])chosen.add(changed.get(i));if(chosen.isEmpty()){alert("Ничего не выбрано");return;}recoverResources(apk,old,chosen,name);
         }).show();
       };
     }
   });
 }
 void recoveryInspect(File original,File backup){
   job("Сравнение APK",()->{File apk=checked(original),old=checked(backup);metadata(apk);metadata(old);byte[] expected=cert();ApkEditor.requireCert(ApkEditor.verifiedCert(apk),expected);ApkEditor.requireCert(ApkEditor.verifiedCert(old),expected);
     List<String> names=ApkResourceRecovery.different(apk,old);return ()->{
       if(names.isEmpty()){alert("Отличающихся ресурсов не найдено");return;}
       boolean[] selected=new boolean[names.size()];new AlertDialog.Builder(this).setTitle("Выбери ресурсы для отката").setMultiChoiceItems(names.toArray(new String[0]),selected,(d,w,v)->selected[w]=v).setNegativeButton("Отмена",null).setPositiveButton("Восстановить",(d,w)->{
         List<String> chosen=new ArrayList<>();for(int i=0;i<selected.length;i++)if(selected[i])chosen.add(names.get(i));if(chosen.isEmpty()){alert("Ничего не выбрано");return;}recoverResources(apk,old,chosen);
       }).show();
     };
   });
 }
 void recoverResources(File original,File backup,List<String> chosen){recoverResources(original,backup,chosen,null);}
 void recoverResources(File original,File backup,List<String> chosen,String img){
   job("Откат ресурсов APK",()->{
     File apk=checked(original),old=checked(backup);PackageInfo info=metadata(apk);metadata(old);byte[] expected=cert(),initial=ApkEditor.hash(apk);
     ApkEditor.requireCert(ApkEditor.verifiedCert(apk),expected);ApkEditor.requireCert(ApkEditor.verifiedCert(old),expected);ApkEditor.Key key=WorkshopVault.load(this);ApkEditor.requireCert(key.cert.getEncoded(),expected);
     if(apk.getUsableSpace()<apk.length()*3+256L*1024*1024)throw new IOException("Недостаточно свободного места");
     File root=getExternalFilesDir(null);if(root==null)throw new IOException("Хранилище недоступно");
     try(BatchWorkspace workspace=BatchWorkspace.open(root.toPath())){
       Map<String,File> files;
       if(img==null)files=ApkResourceRecovery.extractSelected(old,workspace.work,chosen);
       else{
         File current=Files.createTempFile(workspace.work,"current-",".img").toFile(),originalImg=Files.createTempFile(workspace.work,"backup-",".img").toFile(),result=Files.createTempFile(workspace.work,"result-",".img").toFile();
         ApkEditor.extract(apk,img,current);ApkEditor.extract(old,img,originalImg);ImgResourceRecovery.restore(current,originalImg,result,chosen,this::step);Files.delete(current.toPath());Files.delete(originalImg.toPath());files=Map.of(img,result);
       }
       File unsigned=File.createTempFile(".gmm-auto-unsigned-",".apk",apk.getParentFile()),signed=null;
       try{
         signed=File.createTempFile(".gmm-auto-signed-",".apk",apk.getParentFile());ApkEditor.rewrite(apk,unsigned,files,this::step);step("Подпись восстановленного APK");ApkEditor.sign(unsigned,signed,key,info.applicationInfo.minSdkVersion);metadata(signed);ApkEditor.requireCert(ApkEditor.verifiedCert(signed),expected);ApkEditor.verifyContent(apk,signed,files,this::step);Files.deleteIfExists(unsigned.toPath());File prior=ApkEditor.commit(apk,signed,initial,this::step);
         return ()->{last="Восстановлено ресурсов: "+chosen.size()+"\nПредыдущее состояние сохранено: "+prior.getName();render();installApk();};
       }finally{Files.deleteIfExists(unsigned.toPath());if(signed!=null)Files.deleteIfExists(signed.toPath());}
     }
   });
 }
 void installApk(){
   if(!prefs().getBoolean("shizuku-install",false)){installSystem();return;}
   if(!ShizukuGtaInstaller.ready()){alert("Shizuku недоступен. Запусти его или выбери системную установку.");return;}
   try{if(rikka.shizuku.Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED){rikka.shizuku.Shizuku.requestPermission(INSTALL_PERMISSION);return;}installPrivileged();}
   catch(Exception e){alert("Shizuku: "+e.getMessage());}
 }
 void installPrivileged(){
   job("Установка через Shizuku",()->{
     File apk=checked(remembered());metadata(apk);ApkEditor.requireCert(ApkEditor.verifiedCert(apk),cert());step("Android Package Manager · передача и установка GTA");
     String result=ShizukuGtaInstaller.install(this,apk);
     if(!"Success".equals(result))return ()->{last=result;render();alert(result+"\nПроверь установленную GTA. При необходимости используй системную установку.");};
     metadata(apk);ApkEditor.requireCert(ApkEditor.verifiedCert(apk),cert());
     return ()->{last="GTA: установка через Shizuku подтверждена Package Manager. "+apk.getName();render();};
   });
 }
 void installSystem(){
   if(!getPackageManager().canRequestPackageInstalls()){installPending=true;try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}catch(Exception e){installPending=false;alert(e.getMessage());}return;}
   job("Проверка перед установкой",()->{File apk=checked(remembered());metadata(apk);ApkEditor.requireCert(ApkEditor.verifiedCert(apk),cert());return ()->{try{Uri u=FileProvider.getUriForFile(this,getPackageName()+".updates",apk);startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(u,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){alert(e.getMessage());}};});
 }
 interface Task{Runnable run()throws Exception;}
 void step(String s){runOnUiThread(()->{if(alive&&busy){operationStage=s;updateOperation();}});}
 void job(String title,Task task){
   if(busy)return;busy=true;operationTitle=title;operationStage="Подготовка…";operationBytes="";archiveDone=0;archiveTotal=0;controlsLocked=false;operationPaused=false;operationCollapsed=false;render();
   worker.execute(()->{try{Runnable done=task.run();runOnUiThread(()->{if(!alive)return;queue=null;busy=false;operationBar=null;render();if(done!=null)done.run();});}catch(Exception e){runOnUiThread(()->{if(!alive)return;queue=null;busy=false;operationBar=null;render();alert("Ошибка: "+e.getMessage());});}});
 }
}
