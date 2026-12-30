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
      ModEngine.move(p,saved.resolve(n));try{enable(n);}catch(IOException e){try{Files.deleteIfExists(saved.resolve(n));}catch(IOException cleanup){e.addSuppressed(cleanup);}throw e;}
   }finally{Files.deleteIfExists(p);}
 }
 List<String> importArchive(String raw,InputStream in)throws IOException{
   return ArchiveSupport.withZip(temp,in,raw,this::importZip);
 }
 List<String> importZip(InputStream in)throws IOException{
   Path stage=Files.createTempDirectory(temp,"batch-");List<String> names=new ArrayList<>(),installed=new ArrayList<>();Set<String> seen=new HashSet<>(),paths=new HashSet<>();long total=0;int count=0;
   try{
     try(java.util.zip.ZipInputStream zip=new java.util.zip.ZipInputStream(new BufferedInputStream(in))){
       java.util.zip.ZipEntry entry;
       while((entry=zip.getNextEntry())!=null){
         if(++count>10000)throw new IOException("Слишком много записей");
         if(ModEngine.archiveMetadata(entry.getName())){total+=ModEngine.drainMetadata(zip,128L*1024*1024-total);zip.closeEntry();continue;}
         String rel=ModEngine.safePath(entry.getName());
         if(!paths.add(rel.toLowerCase(Locale.ROOT)))throw new IOException("Повтор пути: "+rel);
         if(entry.isDirectory()){if(zip.read()!=-1)throw new IOException("Некорректная папка");zip.closeEntry();continue;}
         String n=rel.substring(rel.lastIndexOf('/')+1);String ext=ModEngine.extension(n);
         boolean script=TYPES.contains(ext);
         if(!script&&!ModEngine.docs(rel)&&!Set.of("txt","md","pdf","jpg","jpeg","png","webp").contains(ext))throw new IOException("Архив содержит неподдерживаемый файл: "+rel+"; смешанные моды установи отдельно");
         if(script){name(n);if(!seen.add(n.toLowerCase(Locale.ROOT))||existing(active,n)!=null||existing(saved,n)!=null)throw new IOException("Конфликт имени: "+n);if(names.size()>=100)throw new IOException("Не более 100 скриптов");names.add(n);}
         long bytes=0;try(OutputStream out=script?Files.newOutputStream(stage.resolve(n),StandardOpenOption.CREATE_NEW):OutputStream.nullOutputStream()){
           byte[] b=new byte[65536];int k;while((k=zip.read(b))!=-1){bytes+=k;total+=k;if(bytes>LIMIT||total>128L*1024*1024)throw new IOException("Лимит архива CLEO: 16 МБ/файл, 128 МБ всего");out.write(b,0,k);}
         }
         if(script&&bytes==0)throw new IOException("Пустой файл: "+n);zip.closeEntry();
       }
     }
     if(names.isEmpty())throw new IOException("В архиве нет скриптов CLEO");
     for(String n:names){try(InputStream file=Files.newInputStream(stage.resolve(n))){importFile(n,file);}installed.add(n);}
     return List.copyOf(installed);
   }catch(IOException|RuntimeException ex){
     Collections.reverse(installed);for(String n:installed)try{remove(n);}catch(IOException rollback){ex.addSuppressed(rollback);}
     if(ex.getSuppressed().length>0)throw new IOException("Ошибка импорта; откат мог быть неполным. Проверь список CLEO: "+ex.getMessage(),ex);
     throw ex;
   }finally{ModEngine.deleteTree(stage);}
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
