package com.infend.gtamodmanager;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
/** Narrow Shizuku user service: stream a standalone APK to the Android package manager.
 * No arbitrary shell commands, removal, downgrade or signature bypass. */
public final class GtaInstallerService extends IGtaInstaller.Stub {
 @Override public synchronized String installGta(ParcelFileDescriptor apk,long size){
   if(apk==null)throw new IllegalArgumentException("Нет APK");
   Process process=null;ExecutorService tasks=Executors.newFixedThreadPool(2);
   try(InputStream input=new ParcelFileDescriptor.AutoCloseInputStream(apk)){
     if(size<=0||size>3900L*1024*1024||apk.getStatSize()!=size)throw new IOException("Размер APK изменился");
     Process p=new ProcessBuilder("/system/bin/pm","install","-r","--user","current","--pkg","com.rockstargames.gtasa","-S",Long.toString(size),"-").redirectErrorStream(true).start();
     process=p;
     Future<String> log=tasks.submit(()->{
       ByteArrayOutputStream out=new ByteArrayOutputStream();try(InputStream in=p.getInputStream()){
         byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){int save=Math.min(n,65536-out.size());if(save>0)out.write(b,0,save);}
       }return new String(out.toByteArray(),StandardCharsets.UTF_8);
     });
     Future<Long> send=tasks.submit(()->{
       long total=0;try(OutputStream out=p.getOutputStream()){
         byte[] b=new byte[262144];int n;while((n=input.read(b))!=-1){total+=n;if(total>size)throw new IOException("Размер APK увеличился");out.write(b,0,n);}
       }if(total!=size)throw new IOException("Размер APK уменьшился");return total;
     });
     try{send.get(20,TimeUnit.MINUTES);}catch(ExecutionException e){if(p.isAlive())p.destroy();throw new IOException("Передача APK не завершена: "+e.getCause().getMessage(),e);}
     if(!p.waitFor(20,TimeUnit.MINUTES))throw new IOException("Истёк тайм-аут Package Manager. Проверь фактическое состояние GTA.");
     String output=log.get(30,TimeUnit.SECONDS).trim();
     if(p.exitValue()!=0||!java.util.Arrays.asList(output.split("\\r?\\n")).contains("Success"))throw new IOException("Package Manager: "+output);
     return "Success";
   }catch(Exception ex){return "Не подтверждено: "+ex.getMessage();}
   finally{if(process!=null&&process.isAlive())process.destroyForcibly();tasks.shutdownNow();}
 }
 @Override public void destroy(){System.exit(0);}
}
