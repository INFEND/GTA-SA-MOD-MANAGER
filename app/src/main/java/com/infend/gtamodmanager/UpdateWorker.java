package com.infend.gtamodmanager;
import android.app.*;
import android.content.*;
import android.os.Build;
import androidx.work.*;
import java.util.concurrent.TimeUnit;
public final class UpdateWorker extends Worker {
 private static final String KEY="gmm-ota", CHANNEL="gmm-updates";
 private static final long[] HOURS={0,1,3,6,12,24,72,168};
 private static final String[] LABELS={"выключена","1 час","3 часа","6 часов","12 часов","24 часа","3 дня","7 дней"};
 public UpdateWorker(Context c,WorkerParameters p){super(c,p);}
 static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences(KEY,0);}
 static int selection(Context c){return Math.max(0,Math.min(7,prefs(c).getInt("interval",0)));}
 static String label(Context c){return LABELS[selection(c)];}
 static void configure(Context c,int n){prefs(c).edit().putInt("interval",n).apply();schedule(c);}
 static void schedule(Context c){
   WorkManager w=WorkManager.getInstance(c);int n=selection(c);
   if(n==0){w.cancelUniqueWork(KEY);return;}
   Constraints constraints=new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
   w.enqueueUniquePeriodicWork(KEY,ExistingPeriodicWorkPolicy.UPDATE,new PeriodicWorkRequest.Builder(UpdateWorker.class,HOURS[n],TimeUnit.HOURS).setConstraints(constraints).build());
 }
 @Override public Result doWork(){
   Context c=getApplicationContext();
   try{
     if(selection(c)==0)return Result.success();
     Updates.Release r=Updates.latest();
     if(r==null||!Updates.newer(r.tag,BuildConfig.VERSION_NAME)||r.tag.equals(prefs(c).getString("notified","")))return Result.success();
     if(Build.VERSION.SDK_INT>=33&&c.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return Result.success();
     NotificationManager nm=c.getSystemService(NotificationManager.class);
     if(!nm.areNotificationsEnabled())return Result.success();
     nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Обновления приложения",NotificationManager.IMPORTANCE_DEFAULT));
     PendingIntent pi=PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
     nm.notify(42,new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle("Доступно обновление "+r.tag).setContentText("Открой менеджер и нажми «Проверка обновлений»").setContentIntent(pi).setAutoCancel(true).build());
     prefs(c).edit().putString("notified",r.tag).apply();return Result.success();
   }catch(Exception e){return Result.retry();}
 }
}
