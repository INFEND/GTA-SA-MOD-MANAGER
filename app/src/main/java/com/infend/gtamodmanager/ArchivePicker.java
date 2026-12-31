package com.infend.gtamodmanager;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Environment;
import android.widget.*;
import android.view.*;
import android.graphics.Color;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Local multi-select with one shared selection across directories. */
final class ArchivePicker {
 interface Done{void accept(List<Uri> uris);}
 final Activity activity;final Done done;final LinkedHashSet<File> selected=new LinkedHashSet<>();
 final File root,library;File current;final SharedPreferences prefs;int sort;boolean descending;String query="";
 java.util.function.Predicate<String> accepted=ArchivePicker::supported; boolean single=false; String pickerTitle="Библиотека модов",actionLabel="Установить",folderKey="last-folder";
 static final String PREF="archive-picker";
 static final String[] SORT={"Дата изменения","Имя","Размер","Тип файла"};
 ArchivePicker(Activity a,Done d)throws IOException{this(a,d,false);}
 ArchivePicker(Activity a,Done d,boolean forceLibrary)throws IOException{
   activity=a;done=d;root=Environment.getExternalStorageDirectory().getCanonicalFile();prefs=a.getSharedPreferences(PREF,Context.MODE_PRIVATE);
   File downloads=new File(root,"Download");Files.createDirectories(downloads.toPath());library=ModEngine.directory(downloads.toPath().resolve(ModDiscovery.FOLDER)).toFile().getCanonicalFile();
   if(!within(root,library))throw new IOException("Каталог модов недоступен");
   File saved=new File(prefs.getString("last-folder",library.getAbsolutePath()));
   current=!forceLibrary&&saved.isDirectory()&&within(root,saved)?saved.getCanonicalFile():library;
   sort=Math.max(0,Math.min(3,prefs.getInt("sort",0)));descending=prefs.getBoolean("descending",sort==0);
 }
 ArchivePicker configure(String title,String action,boolean one,java.util.function.Predicate<String> filter,File initial,String key)throws IOException{
   pickerTitle=title;actionLabel=action;single=one;accepted=filter;folderKey=key;
   File saved=new File(prefs.getString(key,initial.getAbsolutePath()));
   current=saved.isDirectory()&&within(root,saved)?saved.getCanonicalFile():initial.isDirectory()&&within(root,initial)?initial.getCanonicalFile():library;
   return this;
 }
 static Comparator<File> order(int sort,boolean descending){
   Comparator<File> cmp;
   switch(sort){
     case 1:cmp=Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER);break;
     case 2:cmp=Comparator.comparingLong(File::length);break;
     case 3:cmp=Comparator.comparing(f->ModEngine.extension(f.getName()),String.CASE_INSENSITIVE_ORDER);break;
     default:cmp=Comparator.comparingLong(File::lastModified);
   }
   if(descending)cmp=cmp.reversed();
   return cmp.thenComparing(File::getName,String.CASE_INSENSITIVE_ORDER);
 }
 static String detail(File f){
   long n=f.length();String size=n>=1024L*1024*1024?String.format(Locale.ROOT,"%.2f ГБ",n/1073741824.0):n>=1024L*1024?String.format(Locale.ROOT,"%.1f МБ",n/1048576.0):String.format(Locale.ROOT,"%.1f КБ",n/1024.0);
   return size+" · "+new java.text.SimpleDateFormat("dd.MM.yyyy HH:mm",Locale.getDefault()).format(new Date(f.lastModified()))+" · "+ModEngine.extension(f.getName()).toUpperCase(Locale.ROOT);
 }
 static boolean supported(String name){String ext=ModEngine.extension(name);return RecursiveArchives.FORMATS.contains(ext)||ext.equals("so")||AmlRoutes.EXT.contains(ext)||ext.equals("img")||ModEngine.SAFE.contains(ext)||CleoManager.TYPES.contains(ext)||LuaRoutes.RES.contains(ext);}
 static boolean within(File root,File f)throws IOException{
   File base=root.getCanonicalFile(),target=f.getCanonicalFile();
   if(!target.toPath().startsWith(base.toPath())||Files.isSymbolicLink(f.toPath()))return false;
   Path relative=base.toPath().relativize(target.toPath());String n=relative.toString().replace('\\','/').toLowerCase(Locale.ROOT);
   return !n.equals("android/data")&&!n.startsWith("android/data/")&&!n.equals("android/obb")&&!n.startsWith("android/obb/");
 }
 void show(){
   if(activity.isFinishing()||activity.isDestroyed())return;
   try{
     prefs.edit().putString(folderKey,current.getAbsolutePath()).putInt("sort",sort).putBoolean("descending",descending).apply();
     File[] entries=current.listFiles(f->{try{return within(root,f)&&!f.getName().startsWith(".")&&(f.isDirectory()||f.isFile()&&accepted.test(f.getName()));}catch(IOException e){return false;}});
     List<File> dirs=new ArrayList<>(),files=new ArrayList<>();
     if(entries!=null)for(File f:entries){if(f.isDirectory())dirs.add(f);else files.add(f.getCanonicalFile());}
     Comparator<File> order=order(sort,descending);dirs.sort(order);files.sort(order);
     int accent=GarageUi.accent(activity);Dialog dialog=new Dialog(activity,android.R.style.Theme_Material_NoActionBar);
     LinearLayout layout=GarageUi.column(activity);layout.setBackgroundColor(Color.BLACK);
     dialog.setContentView(layout);
     Window window=dialog.getWindow();if(window!=null){window.setLayout(-1,-1);window.setStatusBarColor(Color.BLACK);window.setNavigationBarColor(Color.BLACK);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);}
     layout.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());v.setPadding(in.left,in.top,in.right,in.bottom);return i;});
     layout.addView(GarageUi.toolbar(activity,pickerTitle,"",accent,dialog::dismiss,"back",null,"",""));
     LinearLayout controls=GarageUi.column(activity);controls.setPadding(GarageUi.dp(activity,16),0,GarageUi.dp(activity,16),GarageUi.dp(activity,8));layout.addView(controls);
     TextView path=GarageUi.caption(activity,current.equals(root)?"/storage/emulated/0":"/"+root.toPath().relativize(current.toPath()).toString());path.setMaxLines(2);path.setEllipsize(android.text.TextUtils.TruncateAt.START);GarageUi.append(controls,path,6);
     LinearLayout folders=GarageUi.row(activity);
     TextView up=GarageUi.chip(activity,"↑  Выше",accent,false,()->{if(!current.equals(root)){dialog.dismiss();current=current.getParentFile();query="";show();}});
     up.setEnabled(!current.equals(root));if(current.equals(root))up.setAlpha(.4f);folders.addView(up,new LinearLayout.LayoutParams(0,-2,1));
     TextView home=GarageUi.chip(activity,"GTASAMODS",accent,current.equals(library),()->{dialog.dismiss();current=library;query="";show();});LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(0,-2,1.7f);fp.leftMargin=GarageUi.dp(activity,6);folders.addView(home,fp);GarageUi.append(controls,folders,8);
     EditText search=new EditText(activity);GarageUi.styleInput(search,accent);search.setHint("Поиск в папке");search.setText(query);GarageUi.append(controls,search,8);
     LinearLayout sorting=GarageUi.row(activity);TextView mode=GarageUi.chip(activity,SORT[sort],accent,false,()->new AlertDialog.Builder(activity).setTitle("Сортировка").setSingleChoiceItems(SORT,sort,(d,w)->{sort=w;descending=(sort==0||sort==2);d.dismiss();dialog.dismiss();show();}).setNegativeButton("Закрыть",null).show());
     sorting.addView(mode,new LinearLayout.LayoutParams(0,-2,2));TextView direction=GarageUi.chip(activity,descending?"↓":"↑",accent,false,()->{descending=!descending;dialog.dismiss();show();});direction.setContentDescription(descending?"По убыванию":"По возрастанию");LinearLayout.LayoutParams dp=new LinearLayout.LayoutParams(GarageUi.dp(activity,48),-2);dp.leftMargin=GarageUi.dp(activity,6);sorting.addView(direction,dp);GarageUi.append(controls,sorting,8);
     TextView info=GarageUi.caption(activity,"");GarageUi.append(controls,info,0);
     final List<File> visible=new ArrayList<>();
     ListView list=new ListView(activity);list.setDivider(null);list.setCacheColorHint(Color.TRANSPARENT);list.setPadding(GarageUi.dp(activity,16),0,GarageUi.dp(activity,16),0);list.setClipToPadding(false);
     BaseAdapter adapter=new BaseAdapter(){
       public int getCount(){return visible.size();}public Object getItem(int i){return visible.get(i);}public long getItemId(int i){return i;}
       public View getView(int pos,View old,ViewGroup parent){
         File f=visible.get(pos);boolean folder=f.isDirectory(),checked=selected.contains(f);LinearLayout outer=GarageUi.column(activity);outer.setPadding(0,0,0,GarageUi.dp(activity,5));
         LinearLayout row=GarageUi.row(activity);row.setPadding(GarageUi.dp(activity,12),GarageUi.dp(activity,10),GarageUi.dp(activity,12),GarageUi.dp(activity,10));row.setMinimumHeight(GarageUi.dp(activity,64));row.setBackground(GarageUi.shape(activity,checked?GarageUi.tint(accent,32):GarageUi.PANEL,checked?accent:GarageUi.BORDER,13));outer.addView(row);
         ImageView icon=new ImageView(activity);icon.setImageDrawable(new OutlineIcon(folder?"folder":"archive",accent,GarageUi.dp(activity,24)));icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);row.addView(icon,new LinearLayout.LayoutParams(GarageUi.dp(activity,34),GarageUi.dp(activity,38)));
         LinearLayout words=GarageUi.column(activity);words.setPadding(GarageUi.dp(activity,10),0,GarageUi.dp(activity,8),0);TextView name=GarageUi.text(activity,f.getName(),14,GarageUi.TEXT,true);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);words.addView(name);
         if(!folder){TextView meta=GarageUi.text(activity,detail(f),11,GarageUi.MUTED,false);meta.setPadding(0,GarageUi.dp(activity,4),0,0);words.addView(meta);}
         row.addView(words,new LinearLayout.LayoutParams(0,-2,1));TextView end=GarageUi.text(activity,folder?"›":checked?"✓":"○",22,checked?accent:GarageUi.MUTED,true);row.addView(end);outer.setContentDescription(f.getName()+(folder?", папка":checked?", выбран":", не выбран"));return outer;
       }
     };
     TextView empty=GarageUi.caption(activity,"Нет подходящих файлов в этой папке");empty.setGravity(Gravity.CENTER);FrameLayout listBox=new FrameLayout(activity);listBox.addView(list,new FrameLayout.LayoutParams(-1,-1));listBox.addView(empty,new FrameLayout.LayoutParams(-1,-1));layout.addView(listBox,new LinearLayout.LayoutParams(-1,0,1));list.setAdapter(adapter);
     LinearLayout bottom=GarageUi.column(activity);bottom.setPadding(GarageUi.dp(activity,16),GarageUi.dp(activity,8),GarageUi.dp(activity,16),GarageUi.dp(activity,12));bottom.setBackground(GarageUi.shape(activity,0xff090a0b,GarageUi.BORDER,0));layout.addView(bottom);
     TextView install=GarageUi.action(activity,actionLabel,"download",accent,true,()->{if(selected.isEmpty())return;List<Uri> uris=new ArrayList<>();for(File f:selected)uris.add(Uri.fromFile(f));dialog.dismiss();done.accept(uris);});
     Runnable update=()->{info.setText("Папок: "+dirs.size()+"  ·  Файлов: "+files.size()+"  ·  Выбрано: "+selected.size());install.setText(actionLabel+(selected.isEmpty()?"":" · "+selected.size()));install.setEnabled(!selected.isEmpty());install.setAlpha(selected.isEmpty()?.45f:1f);adapter.notifyDataSetChanged();empty.setVisibility(visible.isEmpty()?View.VISIBLE:View.GONE);};
     Runnable filter=()->{visible.clear();String q=query.trim().toLowerCase(Locale.ROOT);for(File f:dirs)if(f.getName().toLowerCase(Locale.ROOT).contains(q))visible.add(f);for(File f:files)if(f.getName().toLowerCase(Locale.ROOT).contains(q))visible.add(f);update.run();};
     search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){query=s.toString();filter.run();}public void afterTextChanged(android.text.Editable e){}});
     list.setOnItemClickListener((parent,view,position,id)->{File f=visible.get(position);if(f.isDirectory()){dialog.dismiss();current=f;query="";show();}else{if(!selected.remove(f)){if(single)selected.clear();selected.add(f);}update.run();}});
     LinearLayout actions=GarageUi.row(activity);TextView all=GarageUi.chip(activity,"Все в папке",accent,false,()->{selected.addAll(files);update.run();});TextView none=GarageUi.chip(activity,"Снять все",accent,false,()->{selected.clear();update.run();});actions.addView(all,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=GarageUi.dp(activity,6);actions.addView(none,p);if(!single)GarageUi.append(bottom,actions,8);GarageUi.append(bottom,install,0);
     filter.run();layout.setFocusableInTouchMode(true);layout.requestFocus();dialog.show();if(window!=null)window.setLayout(-1,-1);layout.requestApplyInsets();
   }catch(Exception e){Toast.makeText(activity,"Не удалось открыть папку: "+e.getMessage(),Toast.LENGTH_LONG).show();}
 }
}
