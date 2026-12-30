package com.infend.gtamodmanager;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.util.*;
public final class GtaSaveService extends IGtaSaves.Stub {
 private static final File DIR=new File("/storage/emulated/0/Android/data/com.rockstargames.gtasa/files");
 private File folder()throws IOException{GamePaths paths=new GamePaths(java.nio.file.Paths.get("/storage/emulated/0"));File requested=paths.ready()?paths.files.toFile():DIR;File d=requested.getCanonicalFile();if(!d.equals(requested)||!d.isDirectory())throw new IOException("Каталог GTA недоступен");return d;}
 private boolean name(String n){return n!=null&&n.matches("(?i)GTASAsf[0-9]{1,3}\\.b");}
 @Override public String[] listSaves(){try{File[] files=folder().listFiles();if(files==null)throw new IOException("ADB не может читать каталог");ArrayList<String> names=new ArrayList<>();for(File x:files)if(name(x.getName())&&x.getCanonicalFile().equals(x)&&x.isFile()&&x.length()>0&&x.length()<=16L*1024*1024)names.add(x.getName());Collections.sort(names);return names.toArray(new String[0]);}catch(IOException e){throw new IllegalStateException(e.getMessage());}}
 @Override public ParcelFileDescriptor readSave(String n){try{if(!name(n))throw new IOException("Недопустимое имя");File x=new File(folder(),n);if(!x.getCanonicalFile().equals(x)||!x.isFile()||x.length()<=0||x.length()>16L*1024*1024)throw new IOException("Сохранение недоступно");return ParcelFileDescriptor.open(x,ParcelFileDescriptor.MODE_READ_ONLY);}catch(IOException e){throw new IllegalStateException(e.getMessage());}}
 @Override public synchronized String restoreSave(String n,ParcelFileDescriptor source,boolean replace){
   if(source==null)throw new IllegalArgumentException("Нет файла");
   try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(source)){return SaveRestore.restore(folder().toPath(),n,in,replace);}
   catch(IOException e){throw new IllegalStateException(e.getMessage());}
 }
 @Override public synchronized String exportProtected(ParcelFileDescriptor output){
   if(output==null)throw new IllegalArgumentException("Нет файла назначения");
   try(OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(output)){
     GamePaths paths=new GamePaths(java.nio.file.Paths.get("/storage/emulated/0"));return paths.ready()?GameExport.unprotectedFiles(paths,out):GameExport.protectedFiles(paths.storage,out);
   }catch(IOException e){throw new IllegalStateException(e.getMessage());}
 }
 @Override public void destroy(){System.exit(0);}
}
