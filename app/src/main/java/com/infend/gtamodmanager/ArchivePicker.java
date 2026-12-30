package com.infend.gtamodmanager;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Environment;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Local multi-select with one shared selection across directories. */
final class ArchivePicker {
 interface Done{void accept(List<Uri> uris);}
 final Activity activity;final Done done;final LinkedHashSet<File> selected=new LinkedHashSet<>();
 final File root,library;File current;final SharedPreferences prefs;int sort;boolean descending;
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
 static boolean supported(String name){String ext=ModEngine.extension(name);return RecursiveArchives.FORMATS.contains(ext)||ext.equals("img")||ModEngine.SAFE.contains(ext)||CleoManager.TYPES.contains(ext)||ext.equals("lua");}
 static boolean within(File root,File f)throws IOException{
   File base=root.getCanonicalFile(),target=f.getCanonicalFile();
   if(!target.toPath().startsWith(base.toPath())||Files.isSymbolicLink(f.toPath()))return false;
   Path relative=base.toPath().relativize(target.toPath());String n=relative.toString().replace('\\','/').toLowerCase(Locale.ROOT);
   return !n.equals("android/data")&&!n.startsWith("android/data/")&&!n.equals("android/obb")&&!n.startsWith("android/obb/");
 }
 void show(){
   if(activity.isFinishing()||activity.isDestroyed())return;
   try{
     prefs.edit().putString("last-folder",current.getAbsolutePath()).putInt("sort",sort).putBoolean("descending",descending).apply();
     File[] entries=current.listFiles(f->{try{return within(root,f)&&!f.getName().startsWith(".")&&(f.isDirectory()||f.isFile()&&supported(f.getName()));}catch(IOException e){return false;}});
     List<File> dirs=new ArrayList<>(),files=new ArrayList<>();
     if(entries!=null)for(File f:entries){if(f.isDirectory())dirs.add(f);else files.add(f);}
     Comparator<File> order=order(sort,descending);dirs.sort(order);files.sort(order);
     LinearLayout layout=new LinearLayout(activity);layout.setOrientation(LinearLayout.VERTICAL);int pad=(int)(12*activity.getResources().getDisplayMetrics().density);layout.setPadding(pad,0,pad,0);
     TextView info=new TextView(activity);info.setText(current.getAbsolutePath()+"\nВыбрано: "+selected.size());layout.addView(info);
     Runnable update=()->info.setText(current.getAbsolutePath()+"\nВыбрано: "+selected.size());
     LinearLayout sorting=new LinearLayout(activity);Button mode=new Button(activity),direction=new Button(activity),home=new Button(activity);mode.setText(SORT[sort]);direction.setText(descending?"↓":"↑");home.setText("GTASAMODS");
     sorting.addView(mode,new LinearLayout.LayoutParams(0,-2,2));sorting.addView(direction,new LinearLayout.LayoutParams(0,-2,0.8f));sorting.addView(home,new LinearLayout.LayoutParams(0,-2,1.8f));layout.addView(sorting);
     mode.setOnClickListener(v->new AlertDialog.Builder(activity).setTitle("Сортировка").setSingleChoiceItems(SORT,sort,(d,w)->{sort=w;descending=(sort==0||sort==2);d.dismiss();((AlertDialog)layout.getTag()).dismiss();show();}).setNegativeButton("Закрыть",null).show());
     direction.setOnClickListener(v->{descending=!descending;((AlertDialog)layout.getTag()).dismiss();show();});
     home.setOnClickListener(v->{current=library;((AlertDialog)layout.getTag()).dismiss();show();});
     if(!current.equals(root)){Button up=new Button(activity);up.setText("↑ На уровень выше");layout.addView(up);up.setOnClickListener(v->{AlertDialog dialog=(AlertDialog)layout.getTag();dialog.dismiss();current=current.getParentFile();show();});}
     LinearLayout tools=new LinearLayout(activity);Button all=new Button(activity),none=new Button(activity);all.setText("Все в папке");none.setText("Снять все");tools.addView(all,new LinearLayout.LayoutParams(0,-2,1));tools.addView(none,new LinearLayout.LayoutParams(0,-2,1));layout.addView(tools);
     ListView list=new ListView(activity);list.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
     List<String> labels=new ArrayList<>();for(File f:dirs)labels.add("▸ "+f.getName()+"/");for(File f:files)labels.add(f.getName()+"\n"+detail(f));
     list.setAdapter(new ArrayAdapter<String>(activity,android.R.layout.simple_list_item_multiple_choice,labels));layout.addView(list,new LinearLayout.LayoutParams(-1,(int)(300*activity.getResources().getDisplayMetrics().density)));
     for(int i=0;i<files.size();i++)list.setItemChecked(dirs.size()+i,selected.contains(files.get(i).getCanonicalFile()));
     list.setOnItemClickListener((parent,view,position,id)->{
       if(position<dirs.size()){list.setItemChecked(position,false);((AlertDialog)layout.getTag()).dismiss();try{current=dirs.get(position).getCanonicalFile();show();}catch(IOException e){Toast.makeText(activity,e.getMessage(),Toast.LENGTH_LONG).show();}return;}
       try{File file=files.get(position-dirs.size()).getCanonicalFile();if(list.isItemChecked(position))selected.add(file);else selected.remove(file);update.run();}catch(IOException e){list.setItemChecked(position,false);}
     });
     all.setOnClickListener(v->{for(int i=0;i<files.size();i++)try{selected.add(files.get(i).getCanonicalFile());list.setItemChecked(dirs.size()+i,true);}catch(IOException ignored){}update.run();});
     none.setOnClickListener(v->{selected.clear();list.clearChoices();list.requestLayout();update.run();});
     AlertDialog dialog=new AlertDialog.Builder(activity).setTitle("Выбор модов").setView(layout).setNegativeButton("Отмена",null).setPositiveButton("Установить",null).create();
     layout.setTag(dialog);dialog.show();dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{if(selected.isEmpty()){Toast.makeText(activity,"Выбери хотя бы один файл",Toast.LENGTH_SHORT).show();return;}List<Uri> uris=new ArrayList<>();for(File f:selected)uris.add(Uri.fromFile(f));dialog.dismiss();done.accept(uris);});
   }catch(Exception e){Toast.makeText(activity,"Не удалось открыть папку: "+e.getMessage(),Toast.LENGTH_LONG).show();}
 }
}
