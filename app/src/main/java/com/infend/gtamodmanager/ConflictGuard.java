package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Protect active resources; never silently disable unrelated packs. */
final class ConflictGuard {
 static String key(String path)throws IOException{
   String normalized=AutoRouter.loaderPath(path);
   if(normalized==null)return null;
   return normalized.toLowerCase(Locale.ROOT);
 }
 static boolean same(Path a,Path b)throws IOException{
   if(Files.size(a)!=Files.size(b))return false;
   try(InputStream x=Files.newInputStream(a);InputStream y=Files.newInputStream(b)){
     byte[] u=new byte[65536],v=new byte[65536];
     for(;;){int n=x.readNBytes(u,0,u.length),m=y.readNBytes(v,0,v.length);if(n!=m||!Arrays.equals(u,0,n,v,0,m))return false;if(n==0)return true;}
   }
 }
 static List<String> conflicts(ModEngine e,ModEngine.Plan incoming,String excluded)throws IOException{
   Map<String,Path> proposed=new HashMap<>();
   for(String file:incoming.files){
     String k=key(file);if(k==null)continue;
     if(proposed.putIfAbsent(k,incoming.dir.resolve(file))!=null)throw new IOException("Повтор целевого ресурса: "+file);
   }
   List<String> conflicts=new ArrayList<>();int count=0;
   for(String mod:e.list(false)){
     if(mod.equals(excluded)||mod.equalsIgnoreCase("CLEO"))continue;
     Path root=e.mods.resolve(mod);
     try(var paths=Files.walk(root)){
       for(Path p:(Iterable<Path>)paths::iterator){
         if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))continue;
         if(++count>200000)throw new IOException("Лимит аудита активных модов");
         String rel=root.relativize(p).toString().replace('\\','/'),k;
         try{k=key(rel);}catch(IOException invalid){continue;}
         Path replacement=proposed.get(k);if(replacement==null)continue;
         if(!same(p,replacement)){
           if(conflicts.size()>=1000)throw new IOException("Слишком много конфликтов");
           conflicts.add(k+" ← "+mod+"/"+rel);
         }
       }
     }
   }
   return conflicts;
 }
 static void check(ModEngine e,ModEngine.Plan incoming,String excluded)throws IOException{
   List<String> conflicts=conflicts(e,incoming,excluded);
   if(!conflicts.isEmpty())throw new IOException("Активный ресурс с другим содержимым. Пакет игровых ресурсов не установлен; отключи конфликтующий мод и повтори импорт.\n"+String.join("\n",conflicts.subList(0,Math.min(30,conflicts.size()))));
 }
}
