package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
final class SaveRestore {
 static final long LIMIT=16L*1024*1024;
 static boolean valid(String n){return n!=null&&n.matches("(?i)GTASAsf[0-9]{1,3}\\.b");}
 static byte[] digest(Path p)throws IOException{
   try{MessageDigest m=MessageDigest.getInstance("SHA-256");try(InputStream in=Files.newInputStream(p)){byte[] b=new byte[65536];int n;long total=0;while((n=in.read(b))!=-1){total+=n;if(total>LIMIT)throw new IOException("Сохранение слишком большое");m.update(b,0,n);}}return m.digest();}
   catch(NoSuchAlgorithmException e){throw new IOException(e);}
 }
 static String restore(Path folder,String n,InputStream in,boolean replace)throws IOException{
   if(!valid(n)||!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS)||!folder.toRealPath().equals(folder.toAbsolutePath().normalize()))throw new IOException("Недопустимый путь сохранения");
   Path dst=folder.resolve(n);Path existing=CleoManager.existing(folder,n);
   if(existing!=null&&!existing.equals(dst))throw new IOException("Конфликт регистра имени");
   boolean exists=existing!=null;
   if(exists&&(!replace||!Files.isRegularFile(dst,LinkOption.NOFOLLOW_LINKS)||Files.size(dst)>LIMIT))throw new IOException("Слот занят или недоступен");
   byte[] old=exists?digest(dst):null;Path stage=Files.createTempFile(folder,".gmm-save-",".tmp"),backup=null;
   try{
     long total=0;try(OutputStream o=Files.newOutputStream(stage)){byte[] b=new byte[65536];int k;while((k=in.read(b))!=-1){total+=k;if(total>LIMIT)throw new IOException("Лимит сохранения");o.write(b,0,k);}}
     if(total==0)throw new IOException("Пустое сохранение");
     if(exists){
       backup=folder.resolve(".gmm-backup-"+UUID.randomUUID()+"-"+n+".bak");
       Files.copy(dst,backup);if(!Arrays.equals(old,digest(backup))||!Arrays.equals(old,digest(dst)))throw new IOException("Слот изменился во время копирования; исходник не заменён");
       Files.move(stage,dst,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
     }else{
       if(CleoManager.existing(folder,n)!=null)throw new IOException("Слот появился после проверки");
       Files.move(stage,dst);
     }
     return "Восстановлено: "+n+(backup==null?"\nСуществующие сохранения не изменены.":"\nПредыдущая версия сохранена рядом: "+backup.getFileName());
   }finally{Files.deleteIfExists(stage);}
 }
}
