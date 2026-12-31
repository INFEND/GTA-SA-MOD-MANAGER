package com.infend.gtamodmanager;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.graphics.Color;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

/** Local IMG editor; no signing, no changes to APK or OBB. */
public final class ImgArchiveActivity extends Activity {
 final ExecutorService worker=Executors.newSingleThreadExecutor();
 int accent;boolean busy,alive=true;LinearLayout root,body;TextView status;
 ImgArchiveEditor.Snapshot snapshot;ImgArchiveEditor.Plan plan;Path work;
 interface Job {Runnable run()throws Exception;}
 @Override public void onCreate(Bundle b){GarageUi.applyTheme(this);super.onCreate(b);accent=GarageUi.accent(this);render();}
 @Override public void onBackPressed(){if(!busy)super.onBackPressed();}
 @Override protected void onDestroy(){alive=false;worker.submit(this::clearWork);worker.shutdown();super.onDestroy();}
 void clearWork(){if(work!=null){try{ModEngine.deleteTree(work);}catch(Exception ignored){}work=null;}}
 void alert(String s){if(alive&&!isFinishing())new AlertDialog.Builder(this).setMessage(s).setPositiveButton("OK",null).show();}
 void step(String s){runOnUiThread(()->{if(alive&&status!=null)status.setText(s);});}
 void job(String title,Job j){
   if(busy)return;busy=true;render();step(title);
   worker.execute(()->{try{Runnable done=j.run();runOnUiThread(()->{if(!alive)return;busy=false;render();done.run();});}
     catch(Exception e){runOnUiThread(()->{if(!alive)return;busy=false;render();alert(e.getMessage()==null?e.toString():e.getMessage());});}});
 }
 void action(String text,String icon,boolean primary,Runnable r){GarageUi.append(body,GarageUi.action(this,text,icon,accent,primary,()->{if(!busy)r.run();}),8);}
 void label(String text){GarageUi.append(body,GarageUi.caption(this,text),6);}
 void render(){
   root=GarageUi.shell(this);root.addView(GarageUi.toolbar(this,"IMG-редактор","GTA SA · VER2",accent,()->{if(!busy)finish();},"back",null,"",""));body=GarageUi.scrollBody(this,root);
   if(busy){status=GarageUi.caption(this,"Подготовка…");ProgressBar p=new ProgressBar(this);body.addView(p,new LinearLayout.LayoutParams(-1,GarageUi.dp(this,48)));body.addView(status);label("Не закрывай приложение до завершения операции.");return;}
   if(!Environment.isExternalStorageManager()){
     label("Для редактирования локальных IMG нужен доступ ко всем файлам.");action("Разрешить доступ","shield",true,()->{try{startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())));}catch(Exception e){startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));}});return;
   }
   if(snapshot==null){label("Массовая замена DFF, TXD, COL, IFP и других поддерживаемых ресурсов по имени записи. Перед каждой записью создаётся полная резервная копия.");action("Открыть IMG","folder",true,this::pickImg);label("Путь по умолчанию: Android_unprotected/data/com.rockstargames.gtasa/files/models. Можно открыть IMG из Download.");return;}
   LinearLayout card=GarageUi.card(this);card.addView(GarageUi.text(this,snapshot.file.getName(),20,GarageUi.TEXT,true));card.addView(GarageUi.caption(this,ArchivePicker.detail(snapshot.file)));card.addView(GarageUi.caption(this,snapshot.file.getParent()));card.addView(GarageUi.text(this,"Записей: "+snapshot.count+" · Ресурсов для замены: "+snapshot.names.size(),14,accent,true));GarageUi.append(body,card,10);
   action("Массовая замена","plus",true,this::pickResources);
   if(plan!=null){action("План замены · "+plan.replacements.size(),"layers",false,this::preview);action("Отчёт импорта · "+plan.skipped.size(),"info",false,this::report);}
   action("Содержимое IMG","folder",false,()->selectNames("Содержимое IMG",snapshot.names,false,null));
   action("История и откат","history",false,this::history);
   action("Открыть другой IMG","folder",false,this::pickImg);
   label("Применяй изменения только при закрытой GTA. Копии хранятся рядом с IMG в скрытой папке истории. APK и OBB не редактируются.");
 }
 @Override protected void onResume(){super.onResume();if(!busy)render();}
 File storage()throws IOException{return Environment.getExternalStorageDirectory().getCanonicalFile();}
 void guard(File file)throws IOException{
   File base=storage(),f=ImgArchiveEditor.checked(file);
   if(!ArchivePicker.within(base,f))throw new IOException("Выбери IMG в общей памяти");
   String rel=base.toPath().relativize(f.toPath()).toString().replace('\\','/');
   if(rel.toLowerCase(Locale.ROOT).startsWith("android_unprotected/obb/"))throw new IOException("OBB не изменяются");
   GamePaths g=new GamePaths(base.toPath());
   String xkiTarget=null;
   for(String prefix:AmlRoutes.XKI_ROOTS){Path r=AmlRoutes.xkiRoot(g,prefix);if(f.toPath().startsWith(r))xkiTarget=prefix+"/"+r.relativize(f.toPath()).toString().replace('\\','/');}
   if(xkiTarget!=null){
     if(!g.ready())throw new IOException("Каталог GTA недоступен");
     if(new ModEngine(g).aml.owns(xkiTarget))throw new IOException("IMG принадлежит активному моду. Сначала отключи мод в менеджере.");
   }else if(f.toPath().startsWith(g.root)){
     if(!f.toPath().startsWith(g.files)&&!f.toPath().startsWith(g.root.resolve("xkiloader")))throw new IOException("Для GTA разрешены только IMG в files или xkiloader");
     if(!g.ready())throw new IOException("Каталог GTA недоступен");
     String target=g.root.relativize(f.toPath()).toString().replace('\\','/');
     if(new ModEngine(g).aml.owns(target))throw new IOException("IMG принадлежит активному моду. Сначала отключи мод в менеджере.");
   }
 }
 void pickImg(){
   try{
     GamePaths g=new GamePaths(storage().toPath());
     new ArchivePicker(this,uris->{File f=new File(uris.get(0).getPath());job("Чтение IMG",()->{guard(f);ImgArchiveEditor.Snapshot inspected=ImgArchiveEditor.inspect(f);clearWork();return ()->{snapshot=inspected;plan=null;render();};});})
       .configure("Выбор IMG","Открыть",true,n->ModEngine.extension(n).equals("img"),g.files.resolve("models").toFile(),"last-img-folder").show();
   }catch(Exception e){alert(e.getMessage());}
 }
 void pickResources(){
   try{
     new ArchivePicker(this,this::prepare).configure("Файлы для замены","Сопоставить",false,n->ImgEditor.archiveSupported(n)||RecursiveArchives.FORMATS.contains(ModEngine.extension(n)),new File(storage(),"Download/GTASAMODS"),"last-img-input").show();
   }catch(Exception e){alert(e.getMessage());}
 }
 void prepare(List<Uri> uris){
   if(uris.size()>10000){alert("Не более 10000 выбранных файлов");return;}
   final ImgArchiveEditor.Snapshot s=snapshot;plan=null;
   job("Подготовка замен",()->{
     guard(s.file);ImgArchiveEditor.requireHash(s.file,s.hash);clearWork();
     work=Files.createTempDirectory(getCacheDir().toPath(),"img-editor-");
     List<RecursiveArchives.Item> items=new ArrayList<>();List<String> errors=new ArrayList<>();long bytes=0;
     for(int i=0;i<uris.size();i++){
       File f=new File(uris.get(i).getPath());step("Распаковка "+(i+1)+"/"+uris.size()+" · "+f.getName());
       try{
         if(!ArchivePicker.within(storage(),f)||!Files.isRegularFile(f.toPath(),LinkOption.NOFOLLOW_LINKS))throw new IOException("Недоступный файл");
         try(InputStream in=new BufferedInputStream(new FileInputStream(f))){
           List<RecursiveArchives.Item> part=RecursiveArchives.unpack(work,in,f.getName());
           for(RecursiveArchives.Item item:part){bytes+=item.file.length();if(bytes>RecursiveArchives.LIMIT||items.size()>=RecursiveArchives.MAX_ENTRIES)throw new IOException("Превышен общий лимит импорта");items.add(new RecursiveArchives.Item(f.getName()+"/"+item.path,item.file));}
         }
       }catch(Exception e){errors.add(f.getName()+" — "+e.getMessage());}
       if(bytes>RecursiveArchives.LIMIT||items.size()>=RecursiveArchives.MAX_ENTRIES)throw new IOException("Превышен общий лимит импорта");
     }
     ImgArchiveEditor.Plan p=ImgArchiveEditor.plan(s,items);p.skipped.addAll(errors);
     return ()->{plan=p;render();preview();};
   });
 }
 void report(){
   if(plan==null)return;
   selectNames("Пропущено / неоднозначно ("+plan.skipped.size()+")",plan.skipped,false,null);
 }
 void preview(){
   if(plan==null)return;
   if(plan.replacements.isEmpty()){alert("Подходящих замен нет. Открой отчёт импорта.");return;}
   final ImgArchiveEditor.Plan p=plan;
   selectNames("Замены: "+p.replacements.size()+" · пропущено: "+p.skipped.size(),new ArrayList<>(p.replacements.keySet()),true,selected->confirm("Заменить "+selected.size()+" записей?",()->job("Пересборка IMG",()->{
     ImgArchiveEditor.Backup b=ImgArchiveEditor.apply(p,new LinkedHashSet<>(selected),()->guard(p.source.file),this::step);
     clearWork();return ()->afterChange(p.source.file,"Заменено записей: "+selected.size()+"\nРезервная копия: "+b.file.getParent());
   })));
 }
 void afterChange(File f,String result){
   plan=null;snapshot=null;
   job("Проверка результата",()->{ImgArchiveEditor.Snapshot s=ImgArchiveEditor.inspect(f);return ()->{snapshot=s;render();alert(result);};});
 }
 void confirm(String title,Runnable action){
   new AlertDialog.Builder(this).setTitle(title).setMessage("Полностью закрой GTA. Будет создана проверенная полная копия текущего IMG. Продолжить?").setNegativeButton("Отмена",null).setPositiveButton("GTA закрыта",(d,w)->action.run()).show();
 }
 interface Selected {void accept(List<String> names);}
 void selectNames(String title,List<String> names,boolean editable,Selected callback){
   if(names.isEmpty()){alert("Список пуст");return;}
   List<String> visible=new ArrayList<>(names);Set<String> chosen=new LinkedHashSet<>();if(editable)chosen.addAll(names);
   LinearLayout box=GarageUi.column(this);box.setPadding(GarageUi.dp(this,14),0,GarageUi.dp(this,14),0);
   EditText search=new EditText(this);GarageUi.styleInput(search,accent);search.setHint("Поиск");box.addView(search);
   TextView counter=GarageUi.caption(this,"");box.addView(counter);
   ListView lv=new ListView(this);lv.setDivider(null);box.addView(lv,new LinearLayout.LayoutParams(-1,GarageUi.dp(this,340)));
   BaseAdapter adapter=new BaseAdapter(){
     public int getCount(){return visible.size();}public Object getItem(int p){return visible.get(p);}public long getItemId(int p){return p;}
     public View getView(int pos,View old,ViewGroup parent){String n=visible.get(pos);TextView v=GarageUi.text(ImgArchiveActivity.this,(editable?(chosen.contains(n)?"✓  ":"○  "):"")+n,14,editable&&chosen.contains(n)?accent:GarageUi.TEXT,false);v.setPadding(4,GarageUi.dp(ImgArchiveActivity.this,11),4,GarageUi.dp(ImgArchiveActivity.this,11));return v;}
   };lv.setAdapter(adapter);
   Runnable refresh=()->{counter.setText("Найдено: "+visible.size()+(editable?" · выбрано: "+chosen.size():""));adapter.notifyDataSetChanged();};
   search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int d){}public void onTextChanged(CharSequence s,int st,int b,int c){visible.clear();String q=s.toString().toLowerCase(Locale.ROOT);for(String n:names)if(n.toLowerCase(Locale.ROOT).contains(q))visible.add(n);refresh.run();}public void afterTextChanged(android.text.Editable e){}});
   if(editable){
     lv.setOnItemClickListener((parent,v,i,id)->{String n=visible.get(i);if(!chosen.remove(n))chosen.add(n);refresh.run();});
     LinearLayout row=GarageUi.row(this);row.addView(GarageUi.chip(this,"Выбрать найденные",accent,false,()->{chosen.addAll(visible);refresh.run();}),new LinearLayout.LayoutParams(0,-2,1));row.addView(GarageUi.chip(this,"Снять все",accent,false,()->{chosen.clear();refresh.run();}),new LinearLayout.LayoutParams(0,-2,1));box.addView(row);
   }
   refresh.run();AlertDialog.Builder builder=new AlertDialog.Builder(this).setTitle(title).setView(box).setNegativeButton("Закрыть",null);
   if(editable)builder.setPositiveButton("Применить",null);
   AlertDialog dialog=builder.show();if(editable)dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{if(chosen.isEmpty()){Toast.makeText(this,"Выбери ресурсы",Toast.LENGTH_SHORT).show();return;}dialog.dismiss();callback.accept(new ArrayList<>(chosen));});
 }
 void history(){
   final ImgArchiveEditor.Snapshot s=snapshot;
   job("Чтение истории",()->{List<ImgArchiveEditor.Backup> backups=ImgArchiveEditor.backups(s.file);return ()->{
     if(backups.isEmpty()){alert("Резервных копий пока нет.");return;}
     String[] labels=new String[backups.size()];
     for(int i=0;i<labels.length;i++){File f=backups.get(i).file;long time=Long.parseLong(f.getName().substring(0,13));labels[i]=new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm:ss",Locale.getDefault()).format(new Date(time))+" · "+ArchivePicker.detail(f).split(" · ")[0];}
     new AlertDialog.Builder(this).setTitle("История IMG").setItems(labels,(d,i)->backup(s,backups.get(i))).setNegativeButton("Закрыть",null).show();
   };});
 }
 void backup(ImgArchiveEditor.Snapshot s,ImgArchiveEditor.Backup b){
   new AlertDialog.Builder(this).setTitle("Восстановление IMG").setItems(new String[]{"Восстановить весь архив","Выбрать изменённые записи"},(d,i)->{
     if(i==0)restore(s,b,null);
     else job("Сравнение с резервной копией",()->{List<String> diff=ImgArchiveEditor.differences(s,b,this::step);return ()->{if(diff.isEmpty())alert("Изменённых общих записей нет. Для точного восстановления выбери весь архив.");else selectNames("Изменённые записи · "+diff.size(),diff,true,list->restore(s,b,list));};});
   }).setNegativeButton("Отмена",null).show();
 }
 void restore(ImgArchiveEditor.Snapshot s,ImgArchiveEditor.Backup b,List<String> names){
   confirm(names==null?"Восстановить весь IMG?":"Восстановить записей: "+names.size()+"?",()->job("Откат IMG",()->{
     ImgArchiveEditor.rollback(s,b,names,()->guard(s.file),this::step);clearWork();return ()->afterChange(s.file,names==null?"IMG восстановлен полностью.":"Восстановлено записей: "+names.size());
   }));
 }
}
