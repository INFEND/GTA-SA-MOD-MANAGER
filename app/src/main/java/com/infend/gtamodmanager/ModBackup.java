package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

final class ModBackup {
 static final long TOTAL=4L*1024*1024*1024;
 static final int COUNT=40000;
 static final String MARKER="GMM-BACKUP-V1", AML_MARKER="GMM-AML210-BACKUP-V1";
 static String id(String n)throws IOException{
   if(!n.startsWith(ModEngine.PREFIX)||n.length()>130||n.contains("/")||!ModEngine.safePath(n).equals(n))throw new IOException("Недопустимое имя мода");
   return n;
 }
 static void validateFile(String rel)throws IOException{
   if(!ModEngine.safePath(rel).equals(rel)||!ModEngine.SAFE.contains(ModEngine.extension(rel))||ModEngine.docs(rel)||rel.toLowerCase(Locale.ROOT).endsWith("modloader.ini")||rel.toLowerCase(Locale.ROOT).endsWith("plugins.ini")||rel.toLowerCase(Locale.ROOT).startsWith("android/")||rel.toLowerCase(Locale.ROOT).contains("/android/"))throw new IOException("Неподдерживаемый файл: "+rel);
 }
 static boolean nativeFile(String rel){return !rel.contains("/")&&rel.toLowerCase(Locale.ROOT).endsWith(".so")&&!rel.toLowerCase(Locale.ROOT).startsWith("libstd.")&&!Set.of("libgame.so","libmodloader.so","libaml.so","libcleo.so","libshadowhook.so").contains(rel.toLowerCase(Locale.ROOT));}
 static void validateBackupFile(String rel,Path path)throws IOException{
   if(nativeFile(rel)){if(!ModEngine.safePath(rel).equals(rel))throw new IOException("Некорректный путь");NativeImport.validate(path);}
   else validateFile(rel);
 }
 static String exportMods(ModEngine e,OutputStream out)throws IOException{
   int count=0,groups=0;long total=0;Set<String> seen=new HashSet<>();
   try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(out))){
     z.putNextEntry(new ZipEntry(e.aml!=null?AML_MARKER:MARKER));z.closeEntry();
     for(boolean inactive:new boolean[]{false,true})for(String n:e.list(inactive)){
       if(!n.startsWith(ModEngine.PREFIX))continue;id(n);Path folder=(inactive?e.disabled:e.mods).resolve(n);boolean hasFiles=false;
       try(var paths=Files.walk(folder)){
         for(Path p:(Iterable<Path>)paths::iterator){
           if(Files.isSymbolicLink(p))throw new IOException("Символическая ссылка: "+p);
           if(Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))continue;
           if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))throw new IOException("Необычный файл: "+p);
           String rel=folder.relativize(p).toString().replace('\\','/');if(e.aml!=null)AmlRoutes.validateContent(rel,p);else validateBackupFile(rel,p);
           String path=(inactive?"disabled/":"active/")+n+"/"+rel;
           if(!seen.add(path.toLowerCase(Locale.ROOT))||++count>COUNT)throw new IOException("Повтор или лимит файлов");
           z.putNextEntry(new ZipEntry(path));long size=0;try(InputStream in=Files.newInputStream(p)){byte[] b=new byte[65536];int k;while((k=in.read(b))!=-1){size+=k;total+=k;if(size>(e.aml!=null&&ModEngine.extension(rel).equals("img")?FileOperation.MAX_FILE:ModEngine.LIMIT)||total>TOTAL)throw new IOException("Лимит копии 4 ГиБ / 1 ГиБ на файл");z.write(b,0,k);}}z.closeEntry();hasFiles=true;
         }
       }
       if(hasFiles)groups++;
     }
     if(count==0)throw new IOException("Нет управляемых модов для копирования");
   }
   return "Копия создана: "+groups+" модов, "+count+" файлов.\nВключённые и отключённые моды сохранены; CLEO и внешние моды не включены.";
 }
 static String restore(ModEngine e,InputStream in)throws IOException{
   Path stage=Files.createTempDirectory(e.staging,"backup-");Map<String,Path> groups=new LinkedHashMap<>();List<Path> added=new ArrayList<>();Set<String> seen=new HashSet<>();int count=0;long total=0;
   try{
     try(ZipInputStream z=new ZipInputStream(new BufferedInputStream(in))){
       ZipEntry first=z.getNextEntry();if(first==null||!(e.aml!=null?AML_MARKER:MARKER).equals(first.getName())||first.isDirectory()||z.read()!=-1)throw new IOException("Это не резервная копия GMM");z.closeEntry();
       ZipEntry x;while((x=z.getNextEntry())!=null){
         if(x.isDirectory()||++count>COUNT)throw new IOException("Некорректная запись или лимит файлов");
         String path=ModEngine.safePath(x.getName());if(!path.equals(x.getName())||!seen.add(path.toLowerCase(Locale.ROOT)))throw new IOException("Повтор или небезопасный путь");
         String[] parts=path.split("/",3);if(parts.length!=3||!Set.of("active","disabled").contains(parts[0]))throw new IOException("Некорректная структура копии");
         id(parts[1]);if(e.aml!=null)AmlRoutes.validate(parts[2]);else if(!nativeFile(parts[2]))validateFile(parts[2]);String key=parts[0]+"/"+parts[1].toLowerCase(Locale.ROOT);Path dir=groups.get(key);
         if(dir==null){if(groups.size()>=1000)throw new IOException("Лимит 1000 модов");String name=ModEngine.cleanName(parts[1].substring(ModEngine.PREFIX.length()));dir=Files.createDirectory(stage.resolve(ModEngine.PREFIX+name+"_restore_"+UUID.randomUUID().toString().substring(0,8)));groups.put(key,dir);}
         Path target=dir.resolve(parts[2]).normalize();if(!target.startsWith(dir))throw new IOException("Выход из каталога");Files.createDirectories(target.getParent());
         long bytes=0;try(OutputStream o=Files.newOutputStream(target,StandardOpenOption.CREATE_NEW)){byte[] b=new byte[65536];int k;while((k=z.read(b))!=-1){bytes+=k;total+=k;if(bytes>(e.aml!=null&&ModEngine.extension(parts[2]).equals("img")?FileOperation.MAX_FILE:ModEngine.LIMIT)||total>TOTAL)throw new IOException("Лимит распаковки");o.write(b,0,k);}}if(e.aml!=null)AmlRoutes.validateContent(parts[2],target);else validateBackupFile(parts[2],target);z.closeEntry();
       }
     }
     if(groups.isEmpty())throw new IOException("Пустая копия");
     for(Path p:groups.values()){Path dest=e.disabled.resolve(p.getFileName());if(Files.exists(e.mods.resolve(p.getFileName()),LinkOption.NOFOLLOW_LINKS))throw new IOException("Конфликт имени");ModEngine.move(p,dest);added.add(dest);}
     return "Восстановлено копий: "+added.size()+" ("+count+" файлов).\nВсе помещены в отключённые моды под новыми именами. Текущие моды не заменены. Включай нужные после проверки.";
   }catch(IOException|RuntimeException ex){
     for(Path p:added)try{ModEngine.deleteTree(p);}catch(IOException rollback){ex.addSuppressed(rollback);}
     if(ex.getSuppressed().length>0)throw new IOException("Восстановление не завершено, откат мог быть неполным: "+ex.getMessage(),ex);throw ex;
   }finally{ModEngine.deleteTree(stage);}
 }
}
