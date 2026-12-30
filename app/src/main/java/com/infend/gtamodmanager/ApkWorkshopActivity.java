package com.infend.gtamodmanager;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import androidx.core.content.FileProvider;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class ApkWorkshopActivity extends Activity {
 static final String PKG="com.rockstargames.gtasa";static final int REPLACE=301,KEY=302,IMG_REPLACE=303;
 final ExecutorService worker=Executors.newSingleThreadExecutor();
 final Map<String,Uri> replacements=new LinkedHashMap<>();
 final Map<String,Map<String,Uri>> imgChanges=new LinkedHashMap<>();String pendingImg,pendingImgFile;
 File source;Uri keyUri;String pendingEntry;List<String> entries=new ArrayList<>();
 LinearLayout body;boolean busy,alive=true,installPending;int accent;ProgressDialog progress;
 @Override public void onCreate(Bundle state){super.onCreate(state);accent=Color.parseColor("#72E0A0");render();String saved=getIntent().getStringExtra("apk");if(saved!=null&&!saved.isEmpty()&&Environment.isExternalStorageManager())openApk(saved);}
 @Override public void onResume(){super.onResume();if(installPending&&getPackageManager().canRequestPackageInstalls()){installPending=false;install();}}
 @Override public void onDestroy(){alive=false;worker.shutdown();super.onDestroy();}
 @Override public void onBackPressed(){if(busy){new AlertDialog.Builder(this).setMessage("Идёт обработка APK. Не закрывай приложение до завершения операции.").setPositiveButton("OK",null).show();}else super.onBackPressed();}
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 void alert(String text){if(alive)new AlertDialog.Builder(this).setTitle("APK-мастерская").setMessage(text).setPositiveButton("OK",null).show();}
 void label(String text,int size){TextView v=new TextView(this);v.setText(text);v.setTextColor(size>16?accent:0xffc0c0c0);v.setTextSize(size);v.setPadding(dp(8),dp(7),dp(8),dp(7));body.addView(v);}
 void button(String text,Runnable r){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextColor(accent);b.setCompoundDrawablesRelative(new OutlineIcon(OutlineIcon.type(text),accent,dp(20)),null,null,null);b.setOnClickListener(v->{if(!busy)r.run();});body.addView(b);}
 void render(){
   ScrollView s=new ScrollView(this);s.setBackgroundColor(Color.BLACK);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(12),dp(14),dp(12),dp(14));s.addView(body);setContentView(s);
   s.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets x=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(x.left,x.top,x.right,x.bottom);return i;});s.requestApplyInsets();
   label("APK-МАСТЕРСКАЯ",23);label("GTA SA · замена ресурсов с оригинальной подписью",14);
   if(!Environment.isExternalStorageManager()){button("Разрешить доступ к файлам",()->startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName()))));return;}
   button("Выбрать APK из Download",this::selectApk);label(source==null?"APK не выбран":source.getName()+"\n"+size(source.length())+" · "+entries.size()+" доступных ресурсов",13);
   if(source==null)return;
   button("Добавить замену IMG / ресурса",this::chooseEntry);button("Заменить DFF/TXD внутри IMG",this::chooseImg);button("Сертификат установленной GTA",this::showCert);
   for(var x:replacements.entrySet())label(x.getKey()+" · выбрана замена",13);
   for(var x:imgChanges.entrySet())for(String n:x.getValue().keySet())label(x.getKey()+" → "+n+" · замена",13);
   if(!replacements.isEmpty()||!imgChanges.isEmpty())button("Очистить очередь",()->{replacements.clear();imgChanges.clear();render();});
   button("Выбрать свой ключ подписи",()->pick(KEY));
   label(keyUri==null?"Ключ не выбран. Требуется оригинальный закрытый ключ GTA.":"Хранилище ключа выбрано. Пароли не сохраняются.",13);
   button("Подписать и перезаписать APK",this::credentials);
   button("Установить текущий APK",this::install);
   button("Откат из резервной копии",this::rollbackMenu);
   label("Оригинал сохраняется рядом с APK. Не удаляй резервные копии. Установленный APK напрямую не изменяется; Android запросит подтверждение установки.",13);
 }
 String size(long b){return String.format(Locale.ROOT,"%.2f ГиБ",b/1073741824.0);}
 File downloadRoot()throws IOException{return new File(Environment.getExternalStorageDirectory(),"Download").getCanonicalFile();}
 File checked(String path)throws IOException{
   File root=downloadRoot(),raw=new File(path);if(!raw.isAbsolute())raw=new File(root,path);
   File f=raw.getCanonicalFile();
   if(!f.toPath().startsWith(root.toPath())||!f.getName().toLowerCase(Locale.ROOT).endsWith(".apk")||!f.isFile()||Files.isSymbolicLink(raw.toPath())||f.length()<=0||f.length()>ApkEditor.MAX)throw new IOException("Нужен обычный APK до 3900 МиБ в Download");
   return f;
 }
 void selectApk(){
   try{File[] files=downloadRoot().listFiles(x->x.isFile()&&x.getName().toLowerCase(Locale.ROOT).endsWith(".apk")&&!x.getName().contains(".gmm-backup-"));
     List<File> rows=new ArrayList<>();if(files!=null)rows.addAll(Arrays.asList(files));rows.sort(Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));
     List<String> labels=new ArrayList<>();labels.add("Указать путь вручную");for(File f:rows)labels.add(f.getName()+" · "+size(f.length()));
     new AlertDialog.Builder(this).setTitle("APK в Download").setItems(labels.toArray(new String[0]),(d,w)->{if(w==0){EditText e=new EditText(this);e.setHint("Подпапка/имя.apk");new AlertDialog.Builder(this).setTitle("Путь внутри Download").setView(e).setNegativeButton("Отмена",null).setPositiveButton("Открыть",(x,k)->openApk(e.getText().toString())).show();}else openApk(rows.get(w-1).getAbsolutePath());}).setNegativeButton("Отмена",null).show();
   }catch(Exception e){alert(e.getMessage());}
 }
 void openApk(String path){job("Чтение APK",()->{File f=checked(path);checkMetadata(f);List<String> names=ApkEditor.entries(f);return ()->{source=f;entries=names;replacements.clear();imgChanges.clear();render();};});}
 void chooseEntry(){
   if(source==null)return;
   EditText search=new EditText(this);search.setSingleLine(true);search.setHint("Например: gta3.img, player.img, txd");
   new AlertDialog.Builder(this).setTitle("Поиск ресурса внутри APK").setView(search).setNegativeButton("Отмена",null).setPositiveButton("Найти",(d,w)->{
      String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);List<String> found=new ArrayList<>();for(String n:entries)if(n.toLowerCase(Locale.ROOT).contains(q)&&found.size()<250)found.add(n);
      if(found.isEmpty()){alert("Ресурс не найден");return;}
      new AlertDialog.Builder(this).setTitle("Выбери существующий ресурс (до 250 результатов)").setItems(found.toArray(new String[0]),(x,k)->{pendingEntry=found.get(k);pick(REPLACE);}).setNegativeButton("Отмена",null).show();
   }).show();
 }
 void showCert(){job("Сертификат GTA",()->{String sha=ApkEditor.fingerprint(installedCert());return ()->new AlertDialog.Builder(this).setTitle("SHA-256 сертификата GTA").setMessage(sha+"\nСравни с сертификатом собственного ключа. Это отпечаток, не закрытый ключ.").setPositiveButton("OK",null).setNeutralButton("Копировать",(d,w)->((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("GTA certificate",sha))).show();});}
 void chooseImg(){
   List<String> names=new ArrayList<>();for(String n:entries)if(ModEngine.extension(n).equals("img"))names.add(n);
   if(names.isEmpty()){alert("В APK нет доступных IMG");return;}
   new AlertDialog.Builder(this).setTitle("Выбери IMG внутри APK").setItems(names.toArray(new String[0]),(d,w)->inspectImg(names.get(w))).setNegativeButton("Отмена",null).show();
 }
 void inspectImg(String img){
   File apk=source;
   if(replacements.containsKey(img)){alert("Этот IMG уже выбран для полной замены. Очисти очередь для редактирования отдельных файлов.");return;}
   job("Чтение IMG",()->{File temp=File.createTempFile(".gmm-img-preview-",".img",apk.getParentFile());try{
     ApkEditor.extract(checked(apk.getAbsolutePath()),img,temp);List<String> names=ImgEditor.list(temp);return ()->searchImg(img,names);
   }finally{Files.deleteIfExists(temp.toPath());}});
 }
 void searchImg(String img,List<String> names){
   EditText field=new EditText(this);field.setSingleLine(true);field.setHint("Например: fam1.dff, player.txd");
   new AlertDialog.Builder(this).setTitle(img+" · "+names.size()+" моделей/текстур").setView(field).setNegativeButton("Отмена",null).setPositiveButton("Поиск",(d,w)->{
     String q=field.getText().toString().trim().toLowerCase(Locale.ROOT);List<String> found=new ArrayList<>();for(String n:names)if(n.toLowerCase(Locale.ROOT).contains(q)&&found.size()<250)found.add(n);
     if(found.isEmpty()){alert("Совпадений нет");return;}new AlertDialog.Builder(this).setTitle("Выбери ресурс (до 250)").setItems(found.toArray(new String[0]),(x,k)->{pendingImg=img;pendingImgFile=found.get(k);pick(IMG_REPLACE);}).setNegativeButton("Отмена",null).show();
   }).show();
 }
 int queued(){int n=replacements.size();for(var x:imgChanges.values())n+=x.size();return n;}
 void pick(int request){startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),request);}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;if(request==KEY)keyUri=data.getData();else if(request==REPLACE&&pendingEntry!=null){
   if(imgChanges.containsKey(pendingEntry)){alert("Этот IMG уже имеет отдельные замены");return;}
   if(queued()>=100&&!replacements.containsKey(pendingEntry)){alert("Лимит 100 ресурсов");return;}replacements.put(pendingEntry,data.getData());pendingEntry=null;
 }else if(request==IMG_REPLACE&&pendingImg!=null&&pendingImgFile!=null){
   Map<String,Uri> group=imgChanges.get(pendingImg);if(queued()>=100&&(group==null||!group.containsKey(pendingImgFile))){alert("Лимит 100 ресурсов");return;}
   imgChanges.computeIfAbsent(pendingImg,k->new LinkedHashMap<>()).put(pendingImgFile,data.getData());pendingImg=null;pendingImgFile=null;
 }render();}
 PackageInfo checkMetadata(File f)throws Exception{
   PackageManager pm=getPackageManager();PackageInfo installed=pm.getPackageInfo(PKG,PackageManager.GET_SIGNING_CERTIFICATES);
   if(installed.applicationInfo==null||installed.applicationInfo.splitSourceDirs!=null&&installed.applicationInfo.splitSourceDirs.length>0)throw new IOException("Эта мастерская поддерживает одиночный APK, не split-установку");
   PackageInfo candidate=pm.getPackageArchiveInfo(f.getAbsolutePath(),PackageManager.GET_SIGNING_CERTIFICATES);
   if(candidate==null||!PKG.equals(candidate.packageName)||candidate.applicationInfo==null||candidate.getLongVersionCode()!=installed.getLongVersionCode())throw new IOException("Выбери APK именно установленной версии GTA");
   if(installed.signingInfo==null||installed.signingInfo.getApkContentsSigners().length!=1)throw new IOException("Не удалось получить единственный сертификат установленной GTA");
   return candidate;
 }
 byte[] installedCert()throws Exception{return getPackageManager().getPackageInfo(PKG,PackageManager.GET_SIGNING_CERTIFICATES).signingInfo.getApkContentsSigners()[0].toByteArray();}
 void credentials(){
   if(source==null||(replacements.isEmpty()&&imgChanges.isEmpty())||keyUri==null){alert("Выбери APK, ресурсы и собственное хранилище ключа");return;}
   LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(16),dp(8),dp(16),dp(8));Spinner kind=new Spinner(this);kind.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"PKCS12","JKS","BKS"}));l.addView(kind);
   EditText pass=new EditText(this),alias=new EditText(this),kp=new EditText(this);pass.setHint("Пароль хранилища");kp.setHint("Пароль ключа (если отличается)");alias.setHint("Alias (необязательно для одного ключа)");for(EditText e:new EditText[]{pass,kp})e.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);l.addView(pass);l.addView(alias);l.addView(kp);
   new AlertDialog.Builder(this).setTitle("Подписать тем же ключом").setView(l).setMessage("Закрой GTA. Сначала проверяются сертификат, подпись и свободное место. Пароли не передаются и не сохраняются. Если ключ отличается, замена запрещена.").setNegativeButton("Отмена",null).setPositiveButton("GTA закрыта, обработать",(d,w)->{
     char[] p=pass.getText().toString().toCharArray(),k=kp.getText().toString().toCharArray();pass.getText().clear();kp.getText().clear();edit(kind.getSelectedItem().toString(),alias.getText().toString(),p,k);
   }).show();
 }
 void edit(String format,String alias,char[] password,char[] keyPassword){
   File input=source;Uri keyFile=keyUri;Map<String,Uri> changes=new LinkedHashMap<>(replacements);Map<String,Map<String,Uri>> nested=new LinkedHashMap<>();for(var x:imgChanges.entrySet())nested.put(x.getKey(),new LinkedHashMap<>(x.getValue()));
   job("Обработка APK",()->{
     Path stage=null;File unsigned=null,signed=null;try{
       File original=checked(input.getAbsolutePath());PackageInfo info=checkMetadata(original);byte[] expected=installedCert();
       step("Проверка подписи исходного APK");byte[] initial=ApkEditor.hash(original);ApkEditor.requireCert(ApkEditor.verifiedCert(original),expected);
       ApkEditor.Key key;try(InputStream in=getContentResolver().openInputStream(keyFile)){if(in==null)throw new IOException("Ключ недоступен");key=ApkEditor.readKey(in,format,password,alias,keyPassword);}
       ApkEditor.requireCert(key.cert.getEncoded(),expected);
       if(original.getUsableSpace()<original.length()*3+256L*1024*1024)throw new IOException("Недостаточно свободного места: нужны временные APK и резервная копия");
       stage=Files.createTempDirectory(original.getParentFile().toPath(),".gmm-replace-");
       Map<String,File> files=new LinkedHashMap<>();long sum=0;
       for(var x:changes.entrySet()){File temp=Files.createTempFile(stage,"resource-",".bin").toFile();try(InputStream in=getContentResolver().openInputStream(x.getValue());OutputStream out=new FileOutputStream(temp)){if(in==null)throw new IOException("Файл замены недоступен: "+x.getKey());ArchiveSupport.copy(in,out,ApkEditor.MAX);}sum+=temp.length();if(sum>ApkEditor.MAX||original.getUsableSpace()<original.length()*3+64L*1024*1024)throw new IOException("Недостаточно места для замен и копий");files.put(x.getKey(),temp);}
       for(var group:nested.entrySet()){
         if(files.containsKey(group.getKey()))throw new IOException("Дублирующаяся замена IMG");
         step("Извлечение "+group.getKey());File oldImg=Files.createTempFile(stage,"img-original-",".img").toFile(),newImg=Files.createTempFile(stage,"img-result-",".img").toFile();
         ApkEditor.extract(original,group.getKey(),oldImg);Map<String,File> inner=new LinkedHashMap<>();
         for(var x:group.getValue().entrySet()){File file=Files.createTempFile(stage,"img-resource-",".bin").toFile();try(InputStream in=getContentResolver().openInputStream(x.getValue());OutputStream out=new FileOutputStream(file)){if(in==null)throw new IOException("Ресурс IMG недоступен");ArchiveSupport.copy(in,out,65535L*2048);}inner.put(x.getKey(),file);}
         if(original.getUsableSpace()<oldImg.length()+original.length()*3+64L*1024*1024)throw new IOException("Недостаточно места для пересборки IMG");
         ImgEditor.rebuild(oldImg,newImg,inner,this::step);Files.delete(oldImg.toPath());for(File file:inner.values())Files.delete(file.toPath());files.put(group.getKey(),newImg);
       }
       unsigned=File.createTempFile(".gmm-unsigned-",".apk",original.getParentFile());signed=File.createTempFile(".gmm-signed-",".apk",original.getParentFile());
       ApkEditor.rewrite(original,unsigned,files,this::step);step("Подпись V1 / V2 / V3 и выравнивание");
       ApkEditor.sign(unsigned,signed,key,info.applicationInfo.minSdkVersion);checkMetadata(signed);ApkEditor.requireCert(ApkEditor.verifiedCert(signed),expected);
       step("Проверка содержимого APK");ApkEditor.verifyContent(original,signed,files,this::step);
       Files.deleteIfExists(unsigned.toPath());File backup=ApkEditor.commit(original,signed,initial,this::step);
       return ()->{replacements.clear();imgChanges.clear();render();new AlertDialog.Builder(this).setTitle("APK обновлён").setMessage("Оригинал: "+backup.getName()+"\nПодпись совпадает с установленной GTA. Теперь можно установить обновление.").setNegativeButton("Позже",null).setPositiveButton("Установить",(d,w)->install()).show();};
     }finally{Arrays.fill(password,'\0');Arrays.fill(keyPassword,'\0');if(unsigned!=null)Files.deleteIfExists(unsigned.toPath());if(signed!=null)Files.deleteIfExists(signed.toPath());if(stage!=null)ModEngine.deleteTree(stage);}
   });
 }
 void rollbackMenu(){
   if(source==null)return;File current=source;File[] backups=current.getParentFile().listFiles(x->x.isFile()&&x.getName().startsWith(current.getName()+".gmm-backup-")&&x.getName().endsWith(".apk"));
   if(backups==null||backups.length==0){alert("Нет резервных копий этого APK");return;}Arrays.sort(backups,Comparator.comparing(File::getName).reversed());
   new AlertDialog.Builder(this).setTitle("Оригинальные APK").setItems(Arrays.stream(backups).map(File::getName).toArray(String[]::new),(d,w)->new AlertDialog.Builder(this).setTitle("Восстановить копию?").setMessage("Текущая версия APK также будет сохранена. Закрой GTA.").setNegativeButton("Отмена",null).setPositiveButton("Восстановить",(q,k)->rollback(current,backups[w])).show()).setNegativeButton("Закрыть",null).show();
 }
 void rollback(File input,File backup){
   job("Откат APK",()->{File current=checked(input.getAbsolutePath()),old=checked(backup.getAbsolutePath());checkMetadata(old);ApkEditor.requireCert(ApkEditor.verifiedCert(old),installedCert());byte[] initial=ApkEditor.hash(current);if(current.getUsableSpace()<current.length()+old.length()+64L*1024*1024)throw new IOException("Недостаточно места");File temp=File.createTempFile(".gmm-rollback-",".apk",current.getParentFile());
     try{Files.copy(old.toPath(),temp.toPath(),StandardCopyOption.REPLACE_EXISTING);ApkEditor.requireCert(ApkEditor.hash(old),ApkEditor.hash(temp));ApkEditor.commit(current,temp,initial,this::step);return ()->openApk(current.getAbsolutePath());}finally{Files.deleteIfExists(temp.toPath());}
   });
 }
 void install(){
   if(source==null)return;
   if(!getPackageManager().canRequestPackageInstalls()){installPending=true;try{startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));}catch(Exception e){installPending=false;alert(e.getMessage());}return;}
   File file=source;job("Проверка перед установкой",()->{File apk=checked(file.getAbsolutePath());checkMetadata(apk);ApkEditor.requireCert(ApkEditor.verifiedCert(apk),installedCert());return ()->{try{Uri u=FileProvider.getUriForFile(this,getPackageName()+".updates",apk);startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(u,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){alert(e.getMessage());}};});
 }
 interface Task{Runnable run()throws Exception;}
 void step(String s){runOnUiThread(()->{if(alive&&progress!=null)progress.setMessage(s);});}
 void job(String title,Task t){
   if(busy)return;busy=true;progress=ProgressDialog.show(this,title,"Подготовка…",true,false);
   worker.execute(()->{try{Runnable done=t.run();runOnUiThread(()->{if(!alive)return;progress.dismiss();progress=null;busy=false;if(done!=null)done.run();});}
   catch(Throwable e){runOnUiThread(()->{if(!alive)return;progress.dismiss();progress=null;busy=false;alert("Ошибка: "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()));});}});
 }
}
