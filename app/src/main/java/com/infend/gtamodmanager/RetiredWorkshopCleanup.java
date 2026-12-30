package com.infend.gtamodmanager;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.nio.file.Files;
import java.security.KeyStore;

/** One-way upgrade cleanup. Never touches external archives, backups or the manager's OTA key. */
final class RetiredWorkshopCleanup {
 static synchronized void run(Context c){
   SharedPreferences target=c.getSharedPreferences("auto-mod-install",Context.MODE_PRIVATE);
   if(target.getBoolean("legacy-cleanup-complete",false))return;
   try{
     SharedPreferences old=c.getSharedPreferences("auto-apk-workshop",Context.MODE_PRIVATE);
     if(old.getBoolean("download-scan-initialized",false)&&!target.contains("download-scan-initialized"))
       if(!target.edit().putBoolean("download-scan-initialized",true).commit())return;
     KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
     if(ks.containsAlias("gmm-workshop-vault-v1"))ks.deleteEntry("gmm-workshop-vault-v1");
     Files.deleteIfExists(new File(c.getNoBackupFilesDir(),"workshop-key.enc").toPath());
     File[] temporary=c.getNoBackupFilesDir().listFiles(f->f.isFile()&&f.getName().startsWith("workshop-")&&f.getName().endsWith(".tmp"));
     if(temporary!=null)for(File f:temporary)Files.deleteIfExists(f.toPath());
     if(!old.edit().clear().commit())return;
     c.deleteSharedPreferences("auto-apk-workshop");
     target.edit().putBoolean("legacy-cleanup-complete",true).commit();
   }catch(Exception ignored){/* Retry on the next launch if Android Keystore is temporarily unavailable. */}
 }
 private RetiredWorkshopCleanup(){}
}
