package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
final class ModProfiles {
 final ModEngine e;final Path dir;
 ModProfiles(ModEngine e)throws IOException{this.e=e;dir=ModEngine.directory(e.root.resolve("GMM-profiles"));}
 static String name(String n)throws IOException{if(n==null||!n.matches("[\\p{L}\\p{N}_ -]{1,48}")||!n.equals(n.trim()))throw new IOException("Имя: 1–48 букв, цифр, пробелов, дефисов");return n;}
 List<String> list()throws IOException{List<String> r=new ArrayList<>();try(var paths=Files.list(dir)){for(Path p:(Iterable<Path>)paths::iterator){String n=p.getFileName().toString();if(n.endsWith(".profile")&&Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))r.add(n.substring(0,n.length()-8));}}r.sort(String.CASE_INSENSITIVE_ORDER);return r;}
 void save(String raw)throws IOException{String n=name(raw);for(String x:list())if(x.equalsIgnoreCase(n))throw new IOException("Профиль уже существует");List<String> active=new ArrayList<>();for(String x:e.list(false))if(x.startsWith(ModEngine.PREFIX))active.add(ModBackup.id(x));if(active.size()>1000)throw new IOException("Лимит профиля");Path tmp=Files.createTempFile(dir,"profile-",".tmp");try{Files.write(tmp,active,StandardCharsets.UTF_8);ModEngine.move(tmp,dir.resolve(n+".profile"));}finally{Files.deleteIfExists(tmp);}}
 String apply(String raw)throws IOException{
   Path p=dir.resolve(name(raw)+".profile");if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>256*1024)throw new IOException("Профиль недоступен");
   List<String> rows=Files.readAllLines(p,StandardCharsets.UTF_8);if(rows.size()>1000)throw new IOException("Лимит профиля");Set<String> want=new HashSet<>();for(String x:rows)if(!want.add(ModBackup.id(x)))throw new IOException("Повтор в профиле");
   Set<String> active=new HashSet<>(),disabled=new HashSet<>();for(String x:e.list(false))if(x.startsWith(ModEngine.PREFIX))active.add(x);for(String x:e.list(true))if(x.startsWith(ModEngine.PREFIX))disabled.add(x);
   for(String x:active)if(disabled.contains(x))throw new IOException("Дублирующийся мод: "+x);
   for(String x:want)if(!active.contains(x)&&!disabled.contains(x))throw new IOException("Не найден мод из профиля: "+x+" (восстанови его из корзины)");
   List<String> turnedOff=new ArrayList<>(),turnedOn=new ArrayList<>();
   try{for(String x:active)if(!want.contains(x)){e.toggle(x,false);turnedOff.add(x);}for(String x:want)if(disabled.contains(x)){e.toggle(x,true);turnedOn.add(x);}}
   catch(IOException ex){for(String x:turnedOn)try{e.toggle(x,false);}catch(IOException r){ex.addSuppressed(r);}for(String x:turnedOff)try{e.toggle(x,true);}catch(IOException r){ex.addSuppressed(r);}if(ex.getSuppressed().length>0)throw new IOException("Откат профиля неполный; проверь список модов",ex);throw ex;}
   return "Профиль применён. Включено: "+turnedOn.size()+", отключено: "+turnedOff.size()+". CLEO и внешние моды не затронуты.";
 }
}
