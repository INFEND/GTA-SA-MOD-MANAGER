package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;
/** Read-only export. APK/data exports are not automatically installed or restored. */
final class GameExport {
 static final String PACKAGE="com.rockstargames.gtasa";
 static String apks(String base,String[] splits,String version,OutputStream out)throws IOException{
   List<GameSnapshot.Entry> entries=new ArrayList<>();
   Path p=Paths.get(base).toRealPath();entries.add(new GameSnapshot.Entry(p,"APK/base.apk"));
   if(splits!=null)for(String s:splits){Path x=Paths.get(s).toRealPath();String n=x.getFileName().toString();if(!n.matches("[A-Za-z0-9_.-]+\\.apk")||n.equalsIgnoreCase("base.apk"))throw new IOException("Некорректное имя split APK");entries.add(new GameSnapshot.Entry(x,"APK/"+n));}
   return write(entries,"GMM-APK-EXPORT-V1\nPackage: "+PACKAGE+"\nVersion: "+version+"\nBase APK and installed splits, read-only export.",out);
 }
 static String unprotectedFiles(GamePaths g,OutputStream out)throws IOException{
   Map<String,Path> roots=g.snapshotRoots();if(GamePaths.directory(g.obb))roots.put("AML210-obb",g.obb);if(!g.ready())throw new IOException("GTA 2.10 не найдена: "+g.files);return write(GameSnapshot.scan(roots),"GMM-AML210-EXPORT-V1\nAndroid_unprotected data, OBB and CLEO; read-only.",out);
 }
 static String protectedFiles(Path storage,OutputStream out)throws IOException{
   Map<String,Path> roots=new LinkedHashMap<>();List<String> missing=new ArrayList<>();
   for(String section:new String[]{"data","obb"}){
     Path dir=storage.resolve("Android").resolve(section).resolve(PACKAGE);
     try{
       BasicFileAttributes attrs=Files.readAttributes(dir,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
       if(!attrs.isDirectory()||!Files.isReadable(dir))throw new IOException("Нет доступа: "+dir);
       roots.put("Android-"+section,dir);
     }catch(NoSuchFileException e){missing.add(section+" отсутствует");}
   }
   if(roots.isEmpty())throw new IOException("Доступные каталоги Android/data и OBB не найдены");
   List<GameSnapshot.Entry> entries=GameSnapshot.scan(roots);
   return write(entries,"GMM-PROTECTED-EXPORT-V1\nExternal Android/data and OBB only, not internal /data/data.\n"+String.join("\n",missing),out);
 }
 static String write(List<GameSnapshot.Entry> entries,String info,OutputStream out)throws IOException{
   long total=0;Set<String> names=new HashSet<>();if(entries.isEmpty()||entries.size()>GameSnapshot.COUNT)throw new IOException("Нет файлов или превышен лимит");
   for(GameSnapshot.Entry e:entries){if(!GameSnapshot.safe(e.name)||!names.add(e.name.toLowerCase(Locale.ROOT))||e.size<0||e.size>GameSnapshot.MAX-total)throw new IOException("Повтор, небезопасный путь или лимит 16 ГиБ");total+=e.size;}
   try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(out))){
     zip.setLevel(1);zip.putNextEntry(new ZipEntry("GMM-EXPORT.txt"));zip.write((info+"\nExport only. Restore manually using compatible tools.\n").getBytes(StandardCharsets.UTF_8));zip.closeEntry();
     StringBuilder hashes=new StringBuilder();byte[] b=new byte[65536];
     for(GameSnapshot.Entry e:entries){
       check(e);zip.putNextEntry(new ZipEntry(e.name));
       MessageDigest md;try{md=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException ex){throw new IOException(ex);}
       long left=e.size;try(InputStream in=Files.newInputStream(e.file)){while(left>0){int n=in.read(b,0,(int)Math.min(left,b.length));if(n<0)throw new IOException("Файл усечён: "+e.name);zip.write(b,0,n);md.update(b,0,n);left-=n;}if(in.read()!=-1)throw new IOException("Файл вырос: "+e.name);}
       check(e);zip.closeEntry();for(byte x:md.digest())hashes.append(String.format(Locale.ROOT,"%02x",x&255));hashes.append("  ").append(e.name).append('\n');
     }
     zip.putNextEntry(new ZipEntry("SHA256SUMS.txt"));zip.write(hashes.toString().getBytes(StandardCharsets.UTF_8));zip.closeEntry();
   }
   return "Экспортировано файлов: "+entries.size()+"\nРазмер исходных данных: "+String.format(Locale.ROOT,"%.2f ГиБ",total/1073741824.0)+"\n"+info+"\nSHA-256 каждого файла записан в архиве. Восстановление вручную.";
 }
 static void check(GameSnapshot.Entry e)throws IOException{
   if(!Files.isRegularFile(e.file,LinkOption.NOFOLLOW_LINKS)||Files.size(e.file)!=e.size||Files.getLastModifiedTime(e.file,LinkOption.NOFOLLOW_LINKS).toMillis()!=e.modified)throw new IOException("Файл изменился: "+e.name);
 }
}
