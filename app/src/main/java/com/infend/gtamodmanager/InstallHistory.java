package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Private installation receipts. Rollback disables only components recorded as newly installed. */
final class InstallHistory {
 final Path dir;
 InstallHistory(Path dir)throws IOException{this.dir=ModEngine.directory(dir);}
 static final class Item{
   final String type,name;
   Item(String type,String name){this.type=type;this.name=name;}
   void validate()throws IOException{
     switch(type){case "mod":ModBackup.id(name);break;case "cleo":CleoManager.name(name);break;case "lua":LuaManager.name(name);break;default:throw new IOException("Неизвестный компонент");}
   }
 }
 static final class Receipt{
   final String id,title;final List<Item> items;
   Receipt(String id,String title,List<Item> items){this.id=id;this.title=title;this.items=items;}
 }
 static final String HEADER="GMM-INSTALL-1";
 void save(String title,List<Item> items)throws IOException{
   if(items.isEmpty())return;
   if(items.size()>100000)throw new IOException("Лимит истории");
   String id=System.currentTimeMillis()+"-"+UUID.randomUUID()+".receipt";
   String name=title.replaceAll("[\\p{Cntrl}]"," ").trim();if(name.length()>250)name=name.substring(0,250);
   List<String> rows=new ArrayList<>();rows.add(HEADER);rows.add(name);
   Set<String> unique=new HashSet<>();
   for(Item item:items){item.validate();String row=item.type+"\t"+item.name;if(!unique.add(row))throw new IOException("Повтор компонента");rows.add(row);}
   Path tmp=Files.createTempFile(dir,"receipt-",".tmp");
   try{Files.write(tmp,rows,StandardCharsets.UTF_8);ModEngine.move(tmp,dir.resolve(id));}finally{Files.deleteIfExists(tmp);}
 }
 Receipt read(String id)throws IOException{
   if(!id.matches("[0-9]+-[0-9a-f-]{36}\\.receipt"))throw new IOException("Неверная запись");
   Path p=dir.resolve(id);if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>16L*1024*1024)throw new IOException("Запись недоступна");
   List<String> rows=Files.readAllLines(p,StandardCharsets.UTF_8);if(rows.size()<3||rows.size()>100002||!HEADER.equals(rows.get(0)))throw new IOException("Неверный формат истории");
   List<Item> items=new ArrayList<>();Set<String> seen=new HashSet<>();
   for(int i=2;i<rows.size();i++){String[] fields=rows.get(i).split("\t",-1);if(fields.length!=2||!seen.add(rows.get(i)))throw new IOException("Повреждённая запись");Item item=new Item(fields[0],fields[1]);item.validate();items.add(item);}
   return new Receipt(id,rows.get(1),items);
 }
 List<Receipt> list()throws IOException{
   List<String> names=new ArrayList<>();try(var files=Files.list(dir)){for(Path p:(Iterable<Path>)files::iterator){String n=p.getFileName().toString();if(n.matches("[0-9]+-[0-9a-f-]{36}\\.receipt")&&Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))names.add(n);}}
   names.sort(Comparator.reverseOrder());List<Receipt> result=new ArrayList<>();for(String n:names){if(result.size()>=300)break;result.add(read(n));}return result;
 }
 static String change(ModEngine e,Path storage,List<Item> items,boolean enable)throws IOException{
   List<String> errors=new ArrayList<>();int done=0;
   for(Item i:items)try{
     i.validate();
     if(i.type.equals("mod")){
       boolean active=Files.isDirectory(e.mods.resolve(i.name),LinkOption.NOFOLLOW_LINKS),off=Files.isDirectory(e.disabled.resolve(i.name),LinkOption.NOFOLLOW_LINKS);
       if(active==off)throw new IOException("Мод отсутствует или дублируется");
       if(enable&&off){NativeImport.checkActivation(e,e.disabled.resolve(i.name));e.toggle(i.name,true);}
       else if(!enable&&active)e.toggle(i.name,false);
     }else if(i.type.equals("cleo")){
       CleoManager c=new CleoManager(e.root);int s=c.state(i.name);if(s==2)throw new IOException("Изменён извне");if(enable&&s==0)c.enable(i.name);if(!enable&&s==1)c.disable(i.name);
     }else{
       LuaManager l=new LuaManager(storage,e.root);int s=l.state(i.name);if(s==2)throw new IOException("Изменён извне");if(enable&&s==0)l.enable(i.name);if(!enable&&s==1)l.disable(i.name);
     }
     done++;
   }catch(IOException|RuntimeException ex){errors.add(i.type+" / "+i.name+": "+ex.getMessage());}
   return (enable?"Включено или уже активно: ":"Отключено или уже отключено: ")+done+"/"+items.size()+"\nОшибок: "+errors.size()+"\n"+String.join("\n",errors)+"\nAPK не изменён. Внешние моды не затронуты.";
 }
 static String trash(ModEngine e,List<Item> items)throws IOException{
   int done=0;List<String> errors=new ArrayList<>();
   for(Item i:items)try{i.validate();if(!i.type.equals("mod"))throw new IOException("Только папки модов");boolean a=Files.isDirectory(e.mods.resolve(i.name),LinkOption.NOFOLLOW_LINKS),b=Files.isDirectory(e.disabled.resolve(i.name),LinkOption.NOFOLLOW_LINKS);if(a==b)throw new IOException("Мод отсутствует или дублируется");e.remove(i.name,b);done++;}catch(IOException|RuntimeException ex){errors.add(i.name+": "+ex.getMessage());}
   return "Перемещено в корзину: "+done+"/"+items.size()+"\n"+String.join("\n",errors)+"\nВосстановление доступно через корзину.";
 }
}
