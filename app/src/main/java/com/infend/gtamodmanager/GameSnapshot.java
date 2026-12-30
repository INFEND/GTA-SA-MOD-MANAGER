package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
final class GameSnapshot {
 static final long MAX=16L*1024*1024*1024;
 static final int COUNT=100000;
 static final Set<String> EXCLUDE=Set.of("gmm-staging","gmm-cleo-staging","gmm-lua-staging","gmm-deployment");
 static final class Entry {final Path file;final String name;final long size,modified;Entry(Path file,String name)throws IOException{this.file=file;this.name=name;size=Files.size(file);modified=Files.getLastModifiedTime(file,LinkOption.NOFOLLOW_LINKS).toMillis();}}
 static boolean safe(String path){if(path.length()>1000||path.contains(":")||path.contains("\\")||path.chars().anyMatch(c->c<32))return false;for(String p:path.split("/",-1))if(p.isEmpty()||p.equals(".")||p.equals("..")||p.length()>255)return false;return true;}
 static List<Entry> scan(Map<String,Path> roots)throws IOException{
   List<Entry> entries=new ArrayList<>();Set<String> seen=new HashSet<>();long total=0;
   for(var root:roots.entrySet()){
     Path base=root.getValue();if(!Files.exists(base,LinkOption.NOFOLLOW_LINKS))continue;
     if(!Files.isDirectory(base,LinkOption.NOFOLLOW_LINKS)||!base.toRealPath().equals(base.toAbsolutePath().normalize()))throw new IOException("Небезопасный каталог: "+base);
     try(var paths=Files.walk(base)){for(Path p:(Iterable<Path>)paths::iterator){
       Path relative=base.relativize(p);if(relative.toString().isEmpty())continue;
       if(EXCLUDE.contains(relative.getName(0).toString().toLowerCase(Locale.ROOT))||ImgArchiveEditor.historyPath(relative))continue;
       if(Files.isSymbolicLink(p))throw new IOException("Символическая ссылка: "+p);
       if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))continue;
       String path=root.getKey()+"/"+relative.toString().replace('\\','/');
       if(!safe(path)||!seen.add(path.toLowerCase(Locale.ROOT)))throw new IOException("Небезопасный путь: "+path);
       Entry e=new Entry(p,path);if(entries.size()>=COUNT||e.size>MAX-total)throw new IOException("Лимит копии 16 ГиБ / 100000 файлов");total+=e.size;entries.add(e);
     }}
   }
   if(entries.isEmpty())throw new IOException("Доступные игровые файлы не найдены");
   return entries;
 }
 static String write(List<Entry> entries,OutputStream output)throws IOException{
   long total=0;
   try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(output))){
     z.putNextEntry(new ZipEntry("GMM-SNAPSHOT.txt"));z.write("GMM-SNAPSHOT-V1\nRead-only export of accessible game and CLEO directories. Not a full game backup. Restore manually after inspection.\n".getBytes(StandardCharsets.UTF_8));z.closeEntry();
     byte[] buf=new byte[65536];
     for(Entry e:entries){
       if(!Files.isRegularFile(e.file,LinkOption.NOFOLLOW_LINKS)||Files.size(e.file)!=e.size||Files.getLastModifiedTime(e.file,LinkOption.NOFOLLOW_LINKS).toMillis()!=e.modified)throw new IOException("Файл изменился: "+e.name);
       z.putNextEntry(new ZipEntry(e.name));long remaining=e.size;
       try(InputStream in=Files.newInputStream(e.file)){while(remaining>0){int n=in.read(buf,0,(int)Math.min(buf.length,remaining));if(n<0)throw new IOException("Файл усечён: "+e.name);z.write(buf,0,n);remaining-=n;}if(in.read()!=-1)throw new IOException("Файл вырос: "+e.name);}
       if(Files.size(e.file)!=e.size||Files.getLastModifiedTime(e.file,LinkOption.NOFOLLOW_LINKS).toMillis()!=e.modified)throw new IOException("Файл изменился: "+e.name);
       z.closeEntry();total+=e.size;
     }
   }
   return "Снимок создан: "+entries.size()+" файлов, "+String.format(Locale.ROOT,"%.2f ГиБ",total/1073741824.0)+".\nСодержит доступные данные выбранной версии GTA. APK и OBB не включены. Восстановление вручную.";
 }
}
