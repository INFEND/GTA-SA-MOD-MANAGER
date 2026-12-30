package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
/** Restore missing files only, never overwrites or removes existing game files. */
final class SnapshotRestore {
 static final Set<String> ROOTS=Set.of("GTASA","Android-media-GTA","AML210-data","AML210-cleo");
 static final Set<String> SKIP=Set.of("so","asi","dll","exe","apk","dex","jar","sh","bat","cmd","cs","csi","csa","lua","luac","cleo","scm","obb");
 static final class Plan {
   final Path stage;final Map<String,Path> roots;final List<String> files=new ArrayList<>(), skipped=new ArrayList<>();
   long total;
   Plan(Path stage,Map<String,Path> roots){this.stage=stage;this.roots=roots;}
   String report(){return "Восстановление только отсутствующих файлов: "+files.size()+"\nПропущено: "+skipped.size()+"\nРазмер распаковки: "+String.format(Locale.ROOT,"%.2f ГиБ",total/1073741824.0)+"\n"+ModEngine.Plan.part("Будут восстановлены",files)+ModEngine.Plan.part("Пропущены (существуют или требуют ручной установки)",skipped);}
 }
 static Path target(Map<String,Path> roots,String name)throws IOException{
   if(!GameSnapshot.safe(name))throw new IOException("Небезопасный путь: "+name);
   String[] a=name.split("/",2);if(a.length!=2||!ROOTS.contains(a[0])||!roots.containsKey(a[0]))throw new IOException("Неизвестный раздел снимка");
   Path base=roots.get(a[0]).toAbsolutePath().normalize(),p=base;
   if(!Files.isDirectory(base,LinkOption.NOFOLLOW_LINKS)||!base.toRealPath().equals(base))throw new IOException("Каталог недоступен: "+base);
   for(String part:a[1].split("/")){p=p.resolve(part);if(Files.isSymbolicLink(p))throw new IOException("Символическая ссылка: "+p);}
   if(!p.startsWith(base))throw new IOException("Выход из каталога");
   return p;
 }
 static boolean excluded(String name){
   String low=name.toLowerCase(Locale.ROOT);
   String[] a=low.split("/",3);
   if(a.length<3&&a.length<2)return true;
   return (a[0].startsWith("aml210-")&&(a[1].startsWith("gmm-")||a[0].equals("aml210-cleo")||a[1].equals("configs")||a[1].equals("mods")))||SKIP.contains(ModEngine.extension(low))||GameSnapshot.EXCLUDE.contains(a[1])||low.endsWith("/modloader.ini")||low.endsWith("/plugins.ini")||low.contains("/.data/")||low.contains("/gmm-cleo-managed/")||low.contains("/gmm-lua-managed/")||low.contains("/gmm-config-backups/")||low.contains("/gmm-profiles/")||low.contains("/gmm-trash/");
 }
 static Plan analyze(Path staging,Map<String,Path> roots,InputStream input)throws IOException{
   Path stage=Files.createTempDirectory(staging,"snapshot-restore-");Plan p=new Plan(stage,Map.copyOf(roots));Set<String> seen=new HashSet<>();int count=0;
   try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(input))){
     ZipEntry marker=zip.getNextEntry();if(marker==null||!"GMM-SNAPSHOT.txt".equals(marker.getName())||marker.isDirectory())throw new IOException("Не снимок GMM");
     ByteArrayOutputStream head=new ByteArrayOutputStream();ArchiveSupport.copy(zip,head,4096);if(!head.toString(StandardCharsets.UTF_8.name()).startsWith("GMM-SNAPSHOT-V1\n"))throw new IOException("Неизвестная версия снимка");zip.closeEntry();
     ZipEntry item;byte[] buf=new byte[65536];
     while((item=zip.getNextEntry())!=null){
       if(++count>GameSnapshot.COUNT||item.isDirectory())throw new IOException("Лимит записей или некорректный каталог");
       String name=item.getName();if(!seen.add(name.toLowerCase(Locale.ROOT)))throw new IOException("Повтор пути: "+name);
       Path dst=target(p.roots,name);boolean skip=excluded(name)||Files.exists(dst,LinkOption.NOFOLLOW_LINKS);
       Path local=stage.resolve(name).normalize();if(!local.startsWith(stage))throw new IOException("Выход из временного каталога");
       if(!skip)Files.createDirectories(local.getParent());
       long bytes=0;try(OutputStream out=skip?OutputStream.nullOutputStream():Files.newOutputStream(local,StandardOpenOption.CREATE_NEW)){
         int k;while((k=zip.read(buf))!=-1){bytes+=k;p.total+=k;if(p.total>GameSnapshot.MAX)throw new IOException("Лимит распаковки 16 ГиБ");out.write(buf,0,k);}
       }
       if(skip)p.skipped.add(name);else p.files.add(name);zip.closeEntry();
     }
     return p;
   }catch(IOException|RuntimeException ex){try{ModEngine.deleteTree(stage);}catch(IOException x){ex.addSuppressed(x);}throw ex;}
 }
 static String restore(Plan p)throws IOException{
   List<Path> added=new ArrayList<>(),dirs=new ArrayList<>();
   try{
     for(String n:p.files){
       Path dst=target(p.roots,n);if(Files.exists(dst,LinkOption.NOFOLLOW_LINKS))throw new IOException("Файл появился после анализа: "+n);
       Path parent=dst.getParent();List<Path> missing=new ArrayList<>();for(Path x=parent;!Files.exists(x,LinkOption.NOFOLLOW_LINKS);x=x.getParent())missing.add(x);Collections.reverse(missing);
       for(Path x:missing){Files.createDirectory(x);dirs.add(x);}
       target(p.roots,n);
       Path src=p.stage.resolve(n);if(!Files.isRegularFile(src,LinkOption.NOFOLLOW_LINKS))throw new IOException("Временный файл недоступен");
       Path temp=Files.createTempFile(parent,".gmm-restore-",".tmp");
       try{Files.copy(src,temp,StandardCopyOption.REPLACE_EXISTING);if(Files.exists(dst,LinkOption.NOFOLLOW_LINKS))throw new IOException("Файл уже есть");Files.move(temp,dst);added.add(dst);}finally{Files.deleteIfExists(temp);}
     }
     return "Восстановлено отсутствующих файлов: "+added.size()+"\nПропущено: "+p.skipped.size()+"\nСуществующие файлы не изменены. Скрипты и нативные плагины восстанавливай отдельно.";
   }catch(IOException|RuntimeException e){Collections.reverse(added);for(Path x:added)try{Files.deleteIfExists(x);}catch(IOException z){e.addSuppressed(z);}Collections.reverse(dirs);for(Path x:dirs)try{Files.deleteIfExists(x);}catch(IOException z){e.addSuppressed(z);}if(e.getSuppressed().length>0)throw new IOException("Ошибка; откат мог быть неполным: "+e.getMessage(),e);throw e;}
 }
 static void discard(Plan p)throws IOException{ModEngine.deleteTree(p.stage);}
}
