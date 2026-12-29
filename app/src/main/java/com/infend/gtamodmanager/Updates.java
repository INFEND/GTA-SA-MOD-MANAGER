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
 static File download(Activity a,Release r)throws Exception{
    File dir=new File(a.getCacheDir(),"updates");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Нет каталога");
    File apk=new File(dir,"update.apk");HttpURLConnection c=open(r.url);boolean ok=false;
    try{
      MessageDigest md=MessageDigest.getInstance("SHA-256");long total=0;
      try(InputStream in=c.getInputStream();OutputStream out=new FileOutputStream(apk)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){if((total+=n)>r.size)throw new IOException("Размер превышен");md.update(b,0,n);out.write(b,0,n);}}
      StringBuilder h=new StringBuilder("sha256:");for(byte b:md.digest())h.append(String.format(Locale.ROOT,"%02x",b&255));if(total!=r.size||!h.toString().equalsIgnoreCase(r.sha))throw new IOException("SHA-256 / размер не совпадает");
      PackageManager pm=a.getPackageManager();PackageInfo next=pm.getPackageArchiveInfo(apk.getAbsolutePath(),PackageManager.GET_SIGNING_CERTIFICATES),old=pm.getPackageInfo(a.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
      if(next==null||!a.getPackageName().equals(next.packageName)||next.getLongVersionCode()<=old.getLongVersionCode()||next.signingInfo==null||old.signingInfo==null||!new HashSet<>(Arrays.asList(next.signingInfo.getApkContentsSigners())).equals(new HashSet<>(Arrays.asList(old.signingInfo.getApkContentsSigners()))))throw new IOException("APK не подходит: версия, пакет или подпись. Debug и release требуют одинакового ключа для обновления.");
      ok=true;return apk;
    }finally{c.disconnect();if(!ok)apk.delete();}
 }
 static void install(Activity a,File apk){a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(FileProvider.getUriForFile(a,a.getPackageName()+".updates",apk),"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
}
