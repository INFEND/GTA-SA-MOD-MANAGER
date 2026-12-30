package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
/** Content-aware revisions for auto-installed asset folders. No external mods are modified. */
final class AutoVersions {
 final ModEngine e;final Path index;
 AutoVersions(ModEngine engine)throws IOException{e=engine;index=ModEngine.directory(e.root.resolve("GMM-auto-index"));}
 static String hex(byte[] bytes){StringBuilder s=new StringBuilder();for(byte b:bytes)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
 static MessageDigest sha(){try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}}
 static String digest(Path dir)throws IOException{
   MessageDigest d=sha();List<Path> paths=new ArrayList<>();
   if(!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS))throw new IOException("Папка мода отсутствует");
   try(var walk=Files.walk(dir)){for(Path p:(Iterable<Path>)walk::iterator){
     if(Files.isSymbolicLink(p))throw new IOException("Ссылка в моде");
     if(Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))continue;
     if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||paths.size()>=100000)throw new IOException("Недопустимый файл или лимит записей");paths.add(p);
   }}
   paths.sort(Comparator.comparing(p->dir.relativize(p).toString()));
   byte[] b=new byte[65536];for(Path p:paths){String rel=dir.relativize(p).toString().replace('\\','/');try{AmlRoutes.validate(rel);}catch(IOException notAml){ModBackup.validateBackupFile(rel,p);}d.update(rel.getBytes(StandardCharsets.UTF_8));d.update((byte)0);
     MessageDigest content=sha();try(InputStream in=Files.newInputStream(p)){int n;while((n=in.read(b))!=-1)content.update(b,0,n);}
     d.update(content.digest());
   }return hex(d.digest());
 }
 Path record(String title){return index.resolve(hex(sha().digest(title.toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8)))+".txt");}
 static final class Entry{final String id,hash;Entry(String id,String hash){this.id=id;this.hash=hash;}}
 Entry read(Path p)throws IOException{
   if(!Files.exists(p,LinkOption.NOFOLLOW_LINKS))return null;
   if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>1024)throw new IOException("Некорректная запись версии");
   List<String> a=Files.readAllLines(p,StandardCharsets.UTF_8);if(a.size()!=3||!"GMM-AUTO-1".equals(a.get(0))||!a.get(2).matches("[0-9a-f]{64}"))throw new IOException("Некорректная запись версии");
   return new Entry(ModBackup.id(a.get(1)),a.get(2));
 }
 void save(Path p,String id,String hash)throws IOException{
   ModBackup.id(id);Path tmp=Files.createTempFile(index,"revision-",".tmp");
   try{Files.write(tmp,List.of("GMM-AUTO-1",id,hash),StandardCharsets.UTF_8);Files.move(tmp,p,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(tmp);}
 }
 static final class Outcome{
   final String id,previous;final boolean changed;final String note;
   Outcome(String id,String previous,boolean changed,String note){this.id=id;this.previous=previous;this.changed=changed;this.note=note;}
 }
 Outcome install(String title,ModEngine.Plan plan)throws IOException{return install(title,plan,null);}
 Outcome install(String title,ModEngine.Plan plan,ConflictGuard.Resolver resolver)throws IOException{
   String hash=digest(plan.dir);Path rec=record(title);Entry old=read(rec);
   if(old!=null&&Files.isDirectory(e.mods.resolve(old.id),LinkOption.NOFOLLOW_LINKS)&&old.hash.equals(hash))return installInternal(title,plan);
   String excluded=null;
   if(old!=null&&(Files.isDirectory(e.mods.resolve(old.id),LinkOption.NOFOLLOW_LINKS)||Files.isDirectory(e.disabled.resolve(old.id),LinkOption.NOFOLLOW_LINKS))){
     Path previous=Files.isDirectory(e.mods.resolve(old.id),LinkOption.NOFOLLOW_LINKS)?e.mods.resolve(old.id):e.disabled.resolve(old.id);
     if(!old.hash.equals(digest(previous)))throw new IOException("Предыдущая версия изменена вручную: "+old.id);
     excluded=old.id;
   }
   try(ConflictGuard.Decision d=ConflictGuard.decide(e,plan,excluded,resolver)){
     Outcome outcome=installInternal(title,plan);d.commit();
     String note=outcome.note;
     if(!d.disabled.isEmpty())note+="\nОтключены конфликтующие моды: "+String.join(", ",d.disabled);
     return new Outcome(outcome.id,outcome.previous,outcome.changed,note);
   }
 }
 private Outcome installInternal(String title,ModEngine.Plan plan)throws IOException{
   String hash=digest(plan.dir);Path rec=record(title);Entry old=read(rec);
   if(old!=null){
     Path active=e.mods.resolve(old.id),off=e.disabled.resolve(old.id);
     boolean a=Files.isDirectory(active,LinkOption.NOFOLLOW_LINKS),b=Files.isDirectory(off,LinkOption.NOFOLLOW_LINKS);
     if(a&&b)throw new IOException("Две копии предыдущей версии: "+old.id);
     if(a||b){
       Path previous=a?active:off;
       if(!old.hash.equals(digest(previous)))throw new IOException("Предыдущая версия изменена вручную. Автообновление отменено: "+old.id);
       if(old.hash.equals(hash)){
         if(b)e.toggle(old.id,true);
         return new Outcome(old.id,null,b,b?"Уже установленный мод включён":"Точная копия уже установлена; дубликат не создан");
       }
       // Update only the previously tracked package. Install new first, then retire old.
       String id=e.install(plan);boolean retired=false;
       try{
         if(a){e.toggle(old.id,false);retired=true;}
         save(rec,id,hash);
       }catch(IOException|RuntimeException ex){
         try{if(Files.isDirectory(e.mods.resolve(id),LinkOption.NOFOLLOW_LINKS))e.remove(id,false);}catch(IOException rollback){ex.addSuppressed(rollback);}
         if(retired)try{e.toggle(old.id,true);}catch(IOException rollback){ex.addSuppressed(rollback);}
         throw ex;
       }
       return new Outcome(id,old.id,true,"Обновлён пакет; предыдущая версия сохранена отключённой: "+old.id);
     }
   }
   String id=e.install(plan);
   try{save(rec,id,hash);}catch(IOException|RuntimeException ex){try{e.remove(id,false);}catch(IOException rollback){ex.addSuppressed(rollback);}throw ex;}
   return new Outcome(id,null,true,"Новый пакет");
 }
}
