package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.apache.commons.compress.archivers.zip.*;
/** Restore chosen existing resources from an earlier signed APK, not the full archive. */
final class ApkResourceRecovery {
 static List<String> different(File current,File backup)throws IOException{
   List<String> names=new ArrayList<>();
   try(ZipFile a=ZipFile.builder().setFile(current).get();ZipFile b=ZipFile.builder().setFile(backup).get()){
     Set<String> seen=new HashSet<>();Enumeration<ZipArchiveEntry> rows=a.getEntries();int count=0;
     while(rows.hasMoreElements()){
       ZipArchiveEntry x=rows.nextElement();if(++count>ApkEditor.MAX_ENTRIES||!seen.add(x.getName()))throw new IOException("Некорректный каталог APK");
       if(x.isDirectory()||!ApkEditor.allowed(x.getName()))continue;
       ZipArchiveEntry old=b.getEntry(x.getName());if(old!=null&&!old.isDirectory()&&old.getSize()>0&&(old.getSize()!=x.getSize()||old.getCrc()!=x.getCrc()))names.add(x.getName());
     }
   }
   names.sort(String.CASE_INSENSITIVE_ORDER);return names;
 }
 static Map<String,File> extractSelected(File backup,Path work,List<String> selected)throws IOException{
   if(selected.isEmpty()||selected.size()>ApkEditor.MAX_ENTRIES)throw new IOException("Выбери ресурсы");
   Map<String,File> changes=new LinkedHashMap<>();
   for(String name:selected){
     if(changes.containsKey(name)||!ApkEditor.allowed(name))throw new IOException("Некорректный выбор");
     File file=Files.createTempFile(work,"restore-resource-",".bin").toFile();
     ApkEditor.extract(backup,name,file);if(file.length()==0)throw new IOException("Пустой оригинал: "+name);changes.put(name,file);
   }
   return changes;
 }
}
