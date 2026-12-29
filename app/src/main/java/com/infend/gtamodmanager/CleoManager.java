package com.infend.gtamodmanager;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Manage only user-confirmed scripts, in the existing CLEO folder of the 2.11 port. */
final class CleoManager {
 static final long LIMIT=16L*1024*1024;
 static final Set<String> TYPES=Set.of("csa","csi","cs","fxt");
 final Path active, saved, temp;
 CleoManager(Path root)throws IOException{
   root=root.toRealPath();Path mod=root.resolve("modloader");
   active=mod.resolve("CLEO");
   if(!Files.isDirectory(mod,LinkOption.NOFOLLOW_LINKS)||!Files.isDirectory(active,LinkOption.NOFOLLOW_LINKS))throw new IOException("CLEO не найден в GTASA/modloader/CLEO. Сначала проверь загрузчик.");
   saved=ModEngine.directory(root.resolve("GMM-cleo-managed"));temp=ModEngine.directory(root.resolve("GMM-cleo-staging"));
 }
 static String name(String n)throws IOException{
   if(n==null||!ModEngine.safePath(n).equals(n)||n.contains("/")||n.contains("\\")||!TYPES.contains(ModEngine.extension(n)))throw new IOException("Допустимы отдельные CSA, CSI, CS и FXT");
   return n;
 }
 static Path existing(Path dir,String name)throws IOException{
   try(var items=Files.list(dir)){return items.filter(p->p.getFileName().toString().equalsIgnoreCase(name)).findFirst().orElse(null);}
 }
 static byte[] digest(Path p)throws IOException{
   if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>LIMIT)throw new IOException("Неожиданный файл: "+p.getFileName());
   try{MessageDigest d=MessageDigest.getInstance("SHA-256");try(InputStream in=Files.newInputStream(p)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}return d.digest();}
   catch(NoSuchAlgorithmException e){throw new IOException(e);}
 }
 void importFile(String raw,InputStream in)throws IOException{
   String n=name(raw);if(existing(active,n)!=null||existing(saved,n)!=null)throw new IOException("Файл с таким именем уже существует: "+n);
   Path p=Files.createTempFile(temp,"cleo-",".tmp");
   try{
      long total=0;try(OutputStream out=Files.newOutputStream(p)){byte[] b=new byte[65536];int k;while((k=in.read(b))!=-1){total+=k;if(total>LIMIT)throw new IOException("Лимит 16 МБ");out.write(b,0,k);}}
      if(total==0)throw new IOException("Пустой файл");
      ModEngine.move(p,saved.resolve(n));enable(n);
   }finally{Files.deleteIfExists(p);}
 }
 int state(String raw)throws IOException{
   String n=name(raw);Path copy=saved.resolve(n), game=existing(active,n);
   if(!Files.isRegularFile(copy,LinkOption.NOFOLLOW_LINKS))throw new IOException("Нет управляемой копии");
   if(game==null)return 0;
   if(!game.getFileName().toString().equals(n))return 2;
   return Arrays.equals(digest(copy),digest(game))?1:2;
 }
 List<String> list()throws IOException{
   List<String> names=new ArrayList<>();try(var items=Files.list(saved)){for(Path p:(Iterable<Path>)items::iterator)if(Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)&&TYPES.contains(ModEngine.extension(p.getFileName().toString())))names.add(p.getFileName().toString());}
   names.sort(String.CASE_INSENSITIVE_ORDER);return names;
 }
 void enable(String raw)throws IOException{
   String n=name(raw);if(state(n)!=0)throw new IOException("Существующий файл не будет заменён");
   Path p=Files.createTempFile(temp,"enable-",".tmp");
   try{Files.copy(saved.resolve(n),p,StandardCopyOption.REPLACE_EXISTING);if(existing(active,n)!=null)throw new IOException("Конфликт имени");ModEngine.move(p,active.resolve(n));}
   finally{Files.deleteIfExists(p);}
 }
 void disable(String raw)throws IOException{
   String n=name(raw);if(state(n)!=1)throw new IOException("Файл изменён извне или отключён. Автоматическое удаление запрещено.");
   Files.delete(active.resolve(n));
 }
 void remove(String raw)throws IOException{
   String n=name(raw);int s=state(n);if(s==2)throw new IOException("Скрипт изменён извне; не удаляю");if(s==1)disable(n);Files.delete(saved.resolve(n));
 }
}
