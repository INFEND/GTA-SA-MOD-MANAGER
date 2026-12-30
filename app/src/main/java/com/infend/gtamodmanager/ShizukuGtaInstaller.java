package com.infend.gtamodmanager;
import android.app.Activity;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.concurrent.*;
import rikka.shizuku.Shizuku;

final class ShizukuGtaInstaller {
 static boolean ready(){try{return Shizuku.pingBinder()&&!Shizuku.isPreV11();}catch(Exception e){return false;}}
 /** Called off the UI thread after an explicit opt-in and Shizuku permission. */
 static String install(Activity a,File apk)throws Exception{
   if(!ready()||Shizuku.checkSelfPermission()!=android.content.pm.PackageManager.PERMISSION_GRANTED)throw new IOException("Shizuku не запущен или разрешение не выдано");
   Shizuku.UserServiceArgs args=new Shizuku.UserServiceArgs(new ComponentName(a,GtaInstallerService.class)).daemon(false).processNameSuffix("gmm_installer").version(BuildConfig.VERSION_CODE);
   CompletableFuture<IGtaInstaller> connected=new CompletableFuture<>();
   ServiceConnection connection=new ServiceConnection(){
     public void onServiceConnected(ComponentName n,IBinder b){connected.complete(IGtaInstaller.Stub.asInterface(b));}
     public void onServiceDisconnected(ComponentName n){connected.completeExceptionally(new IOException("Shizuku отключён"));}
   };
   CompletableFuture<Boolean> binding=new CompletableFuture<>();
   a.runOnUiThread(()->{try{Shizuku.bindUserService(args,connection);binding.complete(true);}catch(Exception ex){binding.completeExceptionally(ex);}});
   try{
     binding.get(15,TimeUnit.SECONDS);IGtaInstaller service=connected.get(20,TimeUnit.SECONDS);
     try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(apk,ParcelFileDescriptor.MODE_READ_ONLY)){return service.installGta(fd,apk.length());}
   }finally{a.runOnUiThread(()->{try{Shizuku.unbindUserService(args,connection,true);}catch(Exception ignored){}});}
 }
}
