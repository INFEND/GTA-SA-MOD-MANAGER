package com.infend.gtamodmanager;
import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import androidx.core.content.FileProvider;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;
import org.json.*;
final class Updates {
 static final String REPO="INFEND/GTA-SA-MOD-MANAGER", API="https://api.github.com/repos/"+REPO+"/releases/latest", APK="GTA-SA-MOD-MANAGER.apk";
 static class Release {String tag,url,sha;long size;}
 static HttpURLConnection open(String url)throws IOException{
    URL u=new URL(url);if(!u.getProtocol().equals("https"))throw new IOException("Требуется HTTPS");
    HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setConnectTimeout(15000);c.setReadTimeout(30000);c.setRequestProperty("User-Agent","INFEND-GMM");return c;
 }
 static byte[] read(HttpURLConnection c,int max)throws IOException{
    try(InputStream in=c.getInputStream();ByteArrayOutputStream o=new ByteArrayOutputStream()){ArchiveSupport.copy(in,o,max);return o.toByteArray();}finally{c.disconnect();}
 }
 static Release latest()throws Exception{
    HttpURLConnection c=open(API);if(c.getResponseCode()==404){c.disconnect();return null;}
    JSONObject j=new JSONObject(new String(read(c,1024*1024),java.nio.charset.StandardCharsets.UTF_8));
    Release r=new Release();r.tag=j.getString("tag_name");JSONArray arr=j.getJSONArray("assets");
    for(int i=0;i<arr.length();i++){JSONObject x=arr.getJSONObject(i);if(APK.equals(x.getString("name"))){r.url=x.getString("browser_download_url");r.sha=x.optString("digest","");r.size=x.getLong("size");}}
    if(r.url==null||!r.url.startsWith("https://github.com/"+REPO+"/releases/download/")||r.size<=0||r.size>100*1024*1024)throw new IOException("Нет APK релиза");
    if(!r.sha.matches("sha256:[0-9a-fA-F]{64}")){String s=new String(read(open(r.url.substring(0,r.url.lastIndexOf('/')+1)+"SHA256SUMS.txt"),4096),java.nio.charset.StandardCharsets.UTF_8).trim().split("\\s+")[0];if(!s.matches("[0-9a-fA-F]{64}"))throw new IOException("Нет SHA-256");r.sha="sha256:"+s;}
    return r;
 }
 static boolean newer(String tag,String current){
    String a=tag.replaceFirst("^v","");if(!a.matches("[0-9]+\\.[0-9]+\\.[0-9]+")||!current.matches("[0-9]+\\.[0-9]+\\.[0-9]+"))return false;
    String[] x=a.split("\\."),y=current.split("\\.");for(int i=0;i<3;i++){int c=Integer.compare(Integer.parseInt(x[i]),Integer.parseInt(y[i]));if(c!=0)return c>0;}return false;
 }
 static final class Control {
   volatile int action; // 0: running, 1: pause, 2: cancel
   void check()throws InterruptedIOException{if(action!=0)throw new InterruptedIOException(action==2?"Загрузка отменена":"Загрузка приостановлена");}
 }
 interface Progress {void update(long done,long total,String stage);}
 static File dir(Context a)throws IOException{
    File d=new File(a.getFilesDir(),"updates");if(!d.isDirectory()&&!d.mkdirs())throw new IOException("Нет каталога");return d;
 }
 static File partial(Context a,Release r)throws IOException{
    if(!r.sha.matches("sha256:[0-9a-fA-F]{64}"))throw new IOException("Недопустимый SHA-256");
    return new File(dir(a),r.sha.substring(7).toLowerCase(Locale.ROOT)+".part");
 }
 static long saved(Context a,Release r){try{return Math.min(r.size,partial(a,r).length());}catch(IOException e){return 0;}}
 static boolean validRange(String value,long offset,long size){
    return ("bytes "+offset+"-"+(size-1)+"/"+size).equals(value);
 }
 static void discard(Context a,Release r)throws IOException{File p=partial(a,r);if(p.exists()&&!p.delete())throw new IOException("Не удалось удалить частичную загрузку");}
 static File download(Activity a,Release r,Control control,Progress progress)throws Exception{
    File dir=dir(a), part=partial(a,r), apk=new File(dir,"update.apk");
    if(apk.exists()&&!apk.delete())throw new IOException("Не удалось очистить предыдущий APK");
    File[] previous=dir.listFiles();if(previous!=null)for(File p:previous)if(p.getName().endsWith(".part")&&!p.equals(part))p.delete();
    boolean verified=false;HttpURLConnection c=null;
    try{
      control.check();long total=part.length();
      if(total>r.size){discard(a,r);total=0;}
      if(total<r.size){
        c=open(r.url);c.setRequestProperty("Accept-Encoding","identity");
        if(total>0)c.setRequestProperty("Range","bytes="+total+"-");
        int code=c.getResponseCode();
        if(code==206){if(!validRange(c.getHeaderField("Content-Range"),total,r.size))throw new IOException("Некорректный ответ Range");}
        else if(code==200){total=0;}
        else throw new IOException("HTTP "+code);
        progress.update(total,r.size,"Загрузка");control.check();
        try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(part,total>0)){
          byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){control.check();if(n>r.size-total){discard(a,r);throw new IOException("Размер превышен");}out.write(b,0,n);total+=n;progress.update(total,r.size,"Загрузка");}
        }
      }
      control.check();
      if(part.length()!=r.size)throw new IOException("Загрузка неполная; можно продолжить");
      progress.update(r.size,r.size,"Проверка SHA-256");
      MessageDigest md=MessageDigest.getInstance("SHA-256");
      try(InputStream in=new FileInputStream(part)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){control.check();md.update(b,0,n);}}
      StringBuilder h=new StringBuilder("sha256:");for(byte b:md.digest())h.append(String.format(Locale.ROOT,"%02x",b&255));
      if(!h.toString().equalsIgnoreCase(r.sha)){discard(a,r);throw new IOException("SHA-256 не совпадает; загрузка удалена");}
      control.check();
      if(!part.renameTo(apk))throw new IOException("Не удалось подготовить APK");
      progress.update(r.size,r.size,"Проверка подписи");
      PackageManager pm=a.getPackageManager();PackageInfo next=pm.getPackageArchiveInfo(apk.getAbsolutePath(),PackageManager.GET_SIGNING_CERTIFICATES),old=pm.getPackageInfo(a.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
      if(next==null||!a.getPackageName().equals(next.packageName)||next.getLongVersionCode()<=old.getLongVersionCode()||next.signingInfo==null||old.signingInfo==null||!new HashSet<>(Arrays.asList(next.signingInfo.getApkContentsSigners())).equals(new HashSet<>(Arrays.asList(old.signingInfo.getApkContentsSigners()))))throw new IOException("APK не подходит: версия, пакет или подпись. Debug и release требуют одинакового ключа для обновления.");
      control.check();verified=true;return apk;
    }finally{if(c!=null)c.disconnect();if(!verified&&apk.exists())apk.delete();if(control.action==2)discard(a,r);}
 }
 static void install(Activity a,File apk){a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(FileProvider.getUriForFile(a,a.getPackageName()+".updates",apk),"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
}
