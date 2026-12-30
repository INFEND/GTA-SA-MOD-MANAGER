package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
/** Crash recovery for GMM-owned files. Journal is written before any mutation. */
final class SafeMode {
 final ModEngine e;final Path storage,journal;
 SafeMode(ModEngine e,Path storage)throws IOException{this.e=e;this.storage=storage;journal=e.root.resolve("GMM-safe-mode.txt");}
 static final String HEADER="GMM-SAFE-MODE-1";
 static class Item {final String kind,name;Item(String k,String n){kind=k;name=n;}String line(){return kind+"\t"+name;}}
 boolean pending(){return Files.exists(journal,LinkOption.NOFOLLOW_LINKS);}
 private CleoManager cleo()throws IOException{return new CleoManager(e.root);}
 private LuaManager lua()throws IOException{return new LuaManager(storage,e.root);}
 private List<Item> snapshot()throws IOException{
   List<Item> rows=new ArrayList<>();
   for(String n:e.list(false))if(n.startsWith(ModEngine.PREFIX)){ModBackup.id(n);rows.add(new Item("mod",n));}
   if(Files.isDirectory(e.root.resolve("GMM-cleo-managed"),LinkOption.NOFOLLOW_LINKS)){
     CleoManager c=cleo();for(String n:c.list())if(c.state(n)==1)rows.add(new Item("cleo",n));
   }
   if(Files.isDirectory(e.root.resolve("GMM-lua-managed"),LinkOption.NOFOLLOW_LINKS)){
     LuaManager l=lua();for(String n:l.list())if(l.state(n)==1)rows.add(new Item("lua",n));
   }
   if(rows.size()>2000)throw new IOException("Лимит 2000 компонентов");
   return rows;
 }
 private List<Item> read()throws IOException{
   if(!Files.isRegularFile(journal,LinkOption.NOFOLLOW_LINKS)||Files.size(journal)>1024*1024)throw new IOException("Журнал безопасного режима недоступен");
   List<String> lines=Files.readAllLines(journal,StandardCharsets.UTF_8);
   if(lines.isEmpty()||!HEADER.equals(lines.get(0))||lines.size()>2001)throw new IOException("Неверный журнал");
   Set<String> seen=new HashSet<>();List<Item> items=new ArrayList<>();
   for(int i=1;i<lines.size();i++){String[] p=lines.get(i).split("\t",-1);if(p.length!=2||!seen.add(lines.get(i)))throw new IOException("Повреждённый журнал");
     switch(p[0]){case "mod":ModBackup.id(p[1]);break;case "cleo":CleoManager.name(p[1]);break;case "lua":LuaManager.name(p[1]);break;default:throw new IOException("Неизвестный тип");}
     items.add(new Item(p[0],p[1]));
   }return items;
 }
 private int state(Item i)throws IOException{
   switch(i.kind){
     case "cleo":return cleo().state(i.name);
     case "lua":return lua().state(i.name);
     default:
       boolean a=Files.isDirectory(e.mods.resolve(i.name),LinkOption.NOFOLLOW_LINKS),b=Files.isDirectory(e.disabled.resolve(i.name),LinkOption.NOFOLLOW_LINKS);
       return a==b?2:a?1:0;
   }
 }
 private void change(Item i,boolean enable)throws IOException{
   int s=state(i);if(s==2)throw new IOException("Изменён или отсутствует");
   if(s==(enable?1:0))return;
   switch(i.kind){case "cleo":if(enable)cleo().enable(i.name);else cleo().disable(i.name);break;
     case "lua":if(enable)lua().enable(i.name);else lua().disable(i.name);break;
     default:e.toggle(i.name,enable);
   }
 }
 String enter()throws IOException{
   List<Item> rows;
   if(pending())rows=read();
   else{
     rows=snapshot();if(rows.isEmpty())return "Нет активных компонентов GMM для отключения.";
     List<String> lines=new ArrayList<>();lines.add(HEADER);for(Item i:rows)lines.add(i.line());
     Path temp=Files.createTempFile(e.root,".safe-mode-",".tmp");
     try{Files.write(temp,lines,StandardCharsets.UTF_8);ModEngine.move(temp,journal);}finally{Files.deleteIfExists(temp);}
   }
   return apply(rows,false);
 }
 String restore()throws IOException{return apply(read(),true);}
 private String apply(List<Item> rows,boolean enable)throws IOException{
   List<String> errors=new ArrayList<>();int done=0;
   for(Item i:rows)try{change(i,enable);done++;}catch(IOException|RuntimeException ex){errors.add(i.kind+" / "+i.name+": "+ex.getMessage());}
   if(enable&&errors.isEmpty())Files.delete(journal);
   return (enable?"Возвращено в активное состояние: ":"Отключено или уже было отключено: ")+done+"/"+rows.size()+"\n"+(errors.isEmpty()?(enable?"Журнал закрыт.":"Журнал сохранён. После проверки GTA можно восстановить набор."):"Ошибки: "+errors.size()+"\n"+String.join("\n",errors)+"\nЖурнал сохранён для повторной попытки.")+"\nВнешние моды не изменены.";
 }
}
