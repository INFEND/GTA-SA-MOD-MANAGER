package com.infend.gtamodmanager;
import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
/** A process-wide file lock protects the automatic install workspace from concurrent cleanup. */
final class BatchWorkspace implements AutoCloseable {
 final Path work;
 final FileChannel channel;
 final FileLock lock;
 final int cleaned;
 private BatchWorkspace(Path work,FileChannel c,FileLock l,int n){this.work=work;channel=c;lock=l;cleaned=n;}
 static BatchWorkspace open(Path root)throws IOException{
   if(!Files.isDirectory(root,LinkOption.NOFOLLOW_LINKS))throw new IOException("Каталог установки недоступен");
   Path marker=root.resolve("gmm-auto-install.lock");
   if(Files.isSymbolicLink(marker))throw new IOException("Небезопасный файл блокировки");
   FileChannel c=FileChannel.open(marker,StandardOpenOption.CREATE,StandardOpenOption.WRITE);
   FileLock l=null;
   try{
     try{l=c.tryLock();}catch(OverlappingFileLockException busy){throw new IOException("Уже идёт установка",busy);}
     if(l==null)throw new IOException("Уже идёт установка");
     int cleaned=0;
     try(var children=Files.list(root)){for(Path p:(Iterable<Path>)children::iterator){
       String name=p.getFileName().toString();
       if(name.matches("auto-batch-[0-9]+")&&Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS)){
         ModEngine.deleteTree(p);cleaned++;
       }
     }}
     return new BatchWorkspace(Files.createTempDirectory(root,"auto-batch-"),c,l,cleaned);
   }catch(IOException|RuntimeException ex){if(l!=null)try{l.release();}catch(IOException ignore){}c.close();throw ex;}
 }
 @Override public void close()throws IOException{
   try{ModEngine.deleteTree(work);}finally{try{lock.release();}finally{channel.close();}}
 }
}
