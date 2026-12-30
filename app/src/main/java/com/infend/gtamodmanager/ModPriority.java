package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.*;
import java.util.*;
final class ModPriority {
 final Path config, backup; final ModEngine e;
 ModPriority(ModEngine e)throws IOException{this.e=e;config=e.mods.resolve("modloader.ini");backup=ModEngine.directory(e.root.resolve("GMM-config-backups"));}
 static String section(String line){String t=line.trim();return t.startsWith("[")&&t.endsWith("]")?t.substring(1,t.length()-1):null;}
 static String key(String line){String t=line.trim();if(t.startsWith(";")||t.startsWith("#"))return "";int i=t.indexOf('=');return i<0?"":t.substring(0,i).trim();}
 static String value(String line){String v=line.substring(line.indexOf('=')+1).trim();int p=v.indexOf(';');if(p>=0)v=v.substring(0,p);p=v.indexOf('#');if(p>=0)v=v.substring(0,p);return v.trim();}
 static String profile(List<String> lines)throws IOException{
   String section="",profile=null;
   for(String line:lines){String h=section(line);if(h!=null){section=h;continue;}if(section.equalsIgnoreCase("Folder.Config")&&key(line).equalsIgnoreCase("Profile")){if(profile!=null)throw new IOException("Повтор Profile");profile=value(line);}}
   if(profile==null||!profile.matches("[A-Za-z0-9_ -]{1,64}"))throw new IOException("Не удалось определить активный профиль загрузчика");
   return profile;
 }
 static List<String> edit(List<String> original,String mod,int priority)throws IOException{
   if(priority<1||priority>100)throw new IOException("Приоритет 1–100");ModBackup.id(mod);
   if(mod.contains("=")||mod.contains(";")||mod.contains("#")||mod.contains("[")||mod.contains("]"))throw new IOException("Недопустимое имя INI");
   List<String> lines=new ArrayList<>(original);String p=profile(lines),section="Profiles."+p+".Priority";int start=-1,end=lines.size(),found=-1;
   for(int i=0;i<lines.size();i++){String h=section(lines.get(i));if(h!=null){if(start>=0&&end==lines.size())end=i;if(h.equalsIgnoreCase(section)){if(start>=0)throw new IOException("Повтор секции приоритета");start=i;}}}
   if(start<0){lines.add("");lines.add("["+section+"]");lines.add(mod+" = "+priority);return lines;}
   for(int i=start+1;i<end;i++)if(key(lines.get(i)).equalsIgnoreCase(mod)){if(found>=0)throw new IOException("Повтор приоритета мода");found=i;}
   if(found<0)lines.add(end,mod+" = "+priority);else lines.set(found,mod+" = "+priority);
   return lines;
 }
 List<String> backups()throws IOException{
   List<String> rows=new ArrayList<>();try(var paths=Files.list(backup)){for(Path p:(Iterable<Path>)paths::iterator){String n=p.getFileName().toString();if(n.matches("modloader-[0-9a-f-]{36}\\.ini")&&Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)&&Files.size(p)<=1024*1024)rows.add(n);}}rows.sort(String.CASE_INSENSITIVE_ORDER);return rows;
 }
 String restore(String name)throws IOException{
   if(!backups().contains(name))throw new IOException("Копия не найдена");
   if(!Files.isRegularFile(config,LinkOption.NOFOLLOW_LINKS)||Files.size(config)>1024*1024)throw new IOException("Текущий INI недоступен");
   byte[] old=Files.readAllBytes(config),next=Files.readAllBytes(backup.resolve(name));String raw=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(next)).toString();profile(Arrays.asList(raw.split("\\r?\\n",-1)));
   Path previous=backup.resolve("modloader-"+UUID.randomUUID()+".ini");Files.write(previous,old,StandardOpenOption.CREATE_NEW);
   Path temp=Files.createTempFile(e.mods,".gmm-restore-",".tmp");
   try{Files.write(temp,next);if(!Arrays.equals(old,Files.readAllBytes(config)))throw new IOException("INI изменился извне");Files.move(temp,config,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(temp);}
   return "INI восстановлен. Предыдущий файл сохранён: "+previous.getFileName()+"\nПерезапусти GTA.";
 }
 String set(String mod,int priority)throws IOException{
   if(!e.list(false).contains(mod))throw new IOException("Мод не активен");
   if(!Files.isRegularFile(config,LinkOption.NOFOLLOW_LINKS)||Files.size(config)>1024*1024)throw new IOException("modloader.ini не найден или слишком большой");
   byte[] old=Files.readAllBytes(config);String raw=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(old)).toString();if(raw.startsWith("\uFEFF"))throw new IOException("INI с BOM пока не поддерживается");
   String sep=raw.contains("\r\n")?"\r\n":"\n";List<String> lines=Arrays.asList(raw.split("\\r?\\n",-1));List<String> changed=edit(lines,mod,priority);
   Path copy=backup.resolve("modloader-"+UUID.randomUUID()+".ini");Files.write(copy,old,StandardOpenOption.CREATE_NEW);
   Path tmp=Files.createTempFile(e.mods,".gmm-priority-",".tmp");
   try{Files.write(tmp,String.join(sep,changed).getBytes(StandardCharsets.UTF_8));if(!Arrays.equals(old,Files.readAllBytes(config)))throw new IOException("INI изменился извне");Files.move(tmp,config,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(tmp);}
   return "Приоритет "+priority+" записан в профиль "+profile(lines)+".\nПерезапусти GTA. Резервная копия: "+copy.getFileName();
 }
}
