package com.infend.gtamodmanager;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

public final class AutoInstallActivity extends Activity {
 static final String PKG="com.rockstargames.gtasa";
 static final int PICK=401;
 static final String PREF="auto-mod-install";
 final ExecutorService worker=Executors.newSingleThreadExecutor();
 volatile CompletableFuture<ConflictGuard.Choice> pendingConflict;
 volatile BatchControl queue;
 boolean busy,alive=true;LinearLayout body;String last="";int accent=0xff72e0a0;String operationTitle="",operationStage="",operationBytes="";int archiveDone,archiveTotal;boolean operationCollapsed,controlsLocked,operationPaused;TextView stageText,byteText,queueText,pauseBtn,stopBtn;ProgressBar operationBar;
 @Override public void onCreate(Bundle saved){GarageUi.applyTheme(this);super.onCreate(saved);RetiredWorkshopCleanup.run(this);render();
   if(saved==null&&Environment.isExternalStorageManager()){
     String archive=getIntent().getStringExtra("download");
     if(archive!=null){try{
       File base=new File(getFilesDir(),"mod-downloads").getCanonicalFile(),file=new File(archive).getCanonicalFile();
       if(!file.toPath().startsWith(base.toPath())||!file.isFile()||!RecursiveArchives.FORMATS.contains(ModEngine.extension(file.getName())))throw new IOException("Архив недоступен");
       process(List.of(Uri.fromFile(file)));
     }catch(Exception e){alert(e.getMessage());}}else if(getIntent().getBooleanExtra("scan",false))discover();else if(getIntent().getBooleanExtra("pick",false))pick();
   }
 }
 @Override public void onResume(){super.onResume();if(!busy&&body!=null)render();}
 @Override public void onDestroy(){alive=false;BatchControl q=queue;if(q!=null)q.stop();CompletableFuture<ConflictGuard.Choice> waiting=pendingConflict;if(waiting!=null)waiting.complete(ConflictGuard.Choice.CANCEL);worker.shutdown();super.onDestroy();}
 @Override public void onBackPressed(){if(!busy)super.onBackPressed();}
 GamePaths paths(){return new GamePaths(Environment.getExternalStorageDirectory().toPath());}
 String gameVersion(){try{return getPackageManager().getPackageInfo(PKG,0).versionName;}catch(Exception e){return null;}}
 boolean amlMode(){return paths().aml(gameVersion());}
 android.content.SharedPreferences prefs(){return getSharedPreferences(PREF,MODE_PRIVATE);}
 void label(String s,int size){GarageUi.append(body,size>17?GarageUi.heading(this,s):GarageUi.caption(this,s),7);}
 void button(String name,Runnable r){TextView v=GarageUi.action(this,name,OutlineIcon.type(name),accent,false,()->{if(!busy)r.run();});v.setEnabled(!busy);v.setAlpha(busy?.65f:1f);GarageUi.append(body,v,7);}
 void primary(String name,String icon,Runnable r){TextView v=GarageUi.action(this,name,icon,accent,true,()->{if(!busy)r.run();});v.setEnabled(!busy);v.setAlpha(busy?.65f:1f);GarageUi.append(body,v,9);}
 void render(){
   accent=GarageUi.accent(this);LinearLayout root=GarageUi.shell(this);root.addView(GarageUi.toolbar(this,"Автоустановка","INFEND · "+BuildConfig.VERSION_NAME,accent,()->{if(!busy)finish();},"back",null,"",""));
   if(busy)root.addView(operationPanel());
   body=GarageUi.scrollBody(this,root);
   if(!Environment.isExternalStorageManager()){primary("Разрешить доступ к файлам","shield",()->startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName()))));return;}
   primary("Выбрать моды и установить","plus",this::pick);
   button("Автопоиск модов в Download",this::discover);
   button("Выбрать в системном проводнике",this::systemPick);
   label((amlMode()?"GTA 2.10 AML · "+paths().root+"\nCLEO: "+paths().cleo+"\n":"")+"Установка только во внешние каталоги и загрузчики. Закрой GTA. Используй доверенные архивы и ARM64 .so.",13);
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
   if(request!=PICK)return;LinkedHashSet<Uri> uris=new LinkedHashSet<>();
   if(data.getClipData()!=null)for(int i=0;i<data.getClipData().getItemCount();i++){Uri u=data.getClipData().getItemAt(i).getUri();if(u!=null)uris.add(u);}
   if(data.getData()!=null)uris.add(data.getData());
   ArrayList<Uri> extra=data.getParcelableArrayListExtra(Intent.EXTRA_STREAM);if(extra!=null)for(Uri u:extra)if(u!=null)uris.add(u);
   if(!uris.isEmpty())process(new ArrayList<>(uris));else alert("Проводник не передал ни одного файла");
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
     report.line("GTA SA MOD MANAGER "+BuildConfig.VERSION_NAME);
     report.line("Версия GTA: "+gameVersion());
     report.line("Выбрано файлов: "+uris.size());
     try(BatchWorkspace workspace=BatchWorkspace.open(root.toPath())){Path work=workspace.work;if(workspace.cleaned>0)report.line("Очищено временных папок прошлых автоустановок: "+workspace.cleaned);
       ModEngine engine=null;try{engine=paths().engine(gameVersion());}catch(IOException ex){report.line("! Каталог GTA недоступен: "+ex.getMessage());}
       // A selected DAT/TOC/TMB set is one transaction, not independent mods.
       List<List<Uri>> units=new ArrayList<>();Map<String,List<Uri>> dbUnits=new LinkedHashMap<>();Map<Uri,String> names=new HashMap<>();
       for(Uri uri:uris){String n;try{n=display(uri);}catch(IOException ex){n="file";}names.put(uri,n);
         String key=AssetFormats.dbKey(n);
         if(amlMode()&&key!=null){
           String bank=key.substring(0,key.lastIndexOf('.')),parent="";
           if("file".equals(uri.getScheme()))try{parent=localFile(uri).getParent();}catch(IOException ignored){}
           String group=parent+"\n"+bank;List<Uri> unit=dbUnits.get(group);
           if(unit==null){unit=new ArrayList<>();dbUnits.put(group,unit);units.add(unit);}unit.add(uri);
         }else units.add(new ArrayList<>(List.of(uri)));
       }
       // Attach selected bank manifest to its database batch only in the same directory.
       Iterator<List<Uri>> it=units.iterator();while(it.hasNext()){List<Uri> unit=it.next();if(unit.size()!=1)continue;
         Uri uri=unit.get(0);String n=names.get(uri).toLowerCase(Locale.ROOT);if(!n.endsWith(".txt"))continue;
         String parent="";if("file".equals(uri.getScheme()))try{parent=localFile(uri).getParent();}catch(IOException ignored){}
         List<Uri> db=dbUnits.get(parent+"\n"+n.substring(0,n.length()-4));if(db!=null&&db!=unit){db.add(uri);it.remove();}
       }
       int index=0,doneFiles=0;queueProgress(0,uris.size());for(List<Uri> unit:units){
         if(!control.checkpoint()){report.line("Очередь остановлена; уже установленные моды сохранены.");break;}
         String name="Пакет "+(++index);int start=report.installed.size();Path part=null;
         try{
           name=display(unit.get(0));if(unit.size()>1){String k=AssetFormats.dbKey(name);name=(k==null?name:k.substring(0,k.lastIndexOf('.')))+" · texdb";}
           step("Пакет "+index+"/"+units.size()+" · "+(doneFiles*100L/uris.size())+"% очереди\nРаспаковка: "+name);
           part=Files.createTempDirectory(work,"package-");List<RecursiveArchives.Item> items=new ArrayList<>();
           for(Uri uri:unit){
             String filename=display(uri);if(!ArchivePicker.supported(filename))throw new IOException("Не поддерживается как мод: "+filename);
             List<RecursiveArchives.Item> unpacked;try(InputStream in=openMod(uri)){if(in==null)throw new IOException("Нет доступа");unpacked=RecursiveArchives.unpack(part,measured(in,uri),filename);}
             if(amlMode()&&"file".equals(uri.getScheme())&&!RecursiveArchives.FORMATS.contains(ModEngine.extension(filename))&&unpacked.size()==1){
               Path file=localFile(uri).toPath(),library=paths().storage.resolve("Download/GTASAMODS"),download=paths().storage.resolve("Download");Path base=file.startsWith(library)?library:file.startsWith(download)?download:null;
               if(base!=null)unpacked=List.of(new RecursiveArchives.Item(base.relativize(file).toString().replace('\\','/'),unpacked.get(0).file));
             }
             items.addAll(unpacked);
           }
           if(engine!=null)AutoRouter.installLoader(engine,Environment.getExternalStorageDirectory().toPath(),name,items,report,this::resolveConflict);
           else AutoRouter.withoutLoader(items,report);
           report.line("Пакет "+index+": "+name);
           for(InstallHistory.Item installed:report.installed.subList(start,report.installed.size()))if(installed.type.equals("mod"))try{ModPreviews.save(this,installed.name,items);}catch(Exception ex){report.line("! Миниатюра не сохранена: "+ex.getMessage());}
         }catch(Exception ex){report.skip(name+" · "+ex.getMessage());}
         finally{if(part!=null)try{ModEngine.deleteTree(part);}catch(IOException cleanup){report.line("! Временные файлы будут очищены при завершении очереди.");}doneFiles+=unit.size();queueProgress(doneFiles,uris.size());if(report.installed.size()>start)try{new InstallHistory(new File(getFilesDir(),amlMode()?"install-history-210":"install-history").toPath()).save(name,new ArrayList<>(report.installed.subList(start,report.installed.size())));}catch(Exception ex){report.line("! Моды установлены, но запись истории не сохранена: "+ex.getMessage());}}
       }
       if(!control.seal())report.line("Очередь остановлена. Уже установленные компоненты сохранены.");
       lockQueue();
       String result=report.report();return ()->{last=result;render();};
     }
   });
 }
 interface Task{Runnable run()throws Exception;}
 void step(String s){runOnUiThread(()->{if(alive&&busy){operationStage=s;updateOperation();}});}
 void job(String title,Task task){
   if(busy)return;busy=true;operationTitle=title;operationStage="Подготовка…";operationBytes="";archiveDone=0;archiveTotal=0;controlsLocked=false;operationPaused=false;operationCollapsed=false;render();
   worker.execute(()->{try{Runnable done=task.run();runOnUiThread(()->{if(!alive)return;queue=null;busy=false;operationBar=null;render();if(done!=null)done.run();});}catch(Exception e){runOnUiThread(()->{if(!alive)return;queue=null;busy=false;operationBar=null;render();alert("Ошибка: "+e.getMessage());});}});
 }
}
