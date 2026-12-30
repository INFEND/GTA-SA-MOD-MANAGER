package com.infend.gtamodmanager;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
final class GithubCatalog {
 static final class Repo {final String name,description;final int stars;Repo(String n,String d,int s){name=n;description=d;stars=s;}}
 static final class Asset {final String name,url,sha,tag;final long size;Asset(String n,String u,String h,String t,long s){name=n;url=u;sha=h;tag=t;size=s;}}
 static String repo(String raw)throws IOException{if(raw==null||!raw.matches("[A-Za-z0-9_.-]{1,100}/[A-Za-z0-9_.-]{1,100}")||Arrays.stream(raw.split("/")).anyMatch(x->x.equals(".")||x.equals("..")))throw new IOException("Неверное имя репозитория");return raw;}
 static String query(String q)throws IOException{q=q.trim();if(q.isEmpty()||q.length()>100||q.chars().anyMatch(c->c<32))throw new IOException("Введите 1–100 символов");return URLEncoder.encode(q+" gta android",StandardCharsets.UTF_8.name());}
 static String get(String path)throws Exception{
   HttpURLConnection c=Updates.open("https://api.github.com"+path);c.setInstanceFollowRedirects(false);c.setRequestProperty("Accept","application/vnd.github+json");
   try{int code=c.getResponseCode();if(code==403||code==429)throw new IOException("Лимит GitHub API. Попробуй позже или открой сайт");if(code!=200)throw new IOException("GitHub HTTP "+code);return new String(Updates.read(c,2*1024*1024),StandardCharsets.UTF_8);}finally{c.disconnect();}
 }
 static List<Repo> search(String q)throws Exception{
   JSONArray a=new JSONObject(get("/search/repositories?q="+query(q)+"&sort=stars&order=desc&per_page=20")).getJSONArray("items");List<Repo> result=new ArrayList<>();
   for(int i=0;i<a.length()&&i<20;i++){JSONObject x=a.getJSONObject(i);if(x.optBoolean("archived"))continue;String name=repo(x.getString("full_name")),d=x.optString("description","");if(d.length()>300)d=d.substring(0,300);result.add(new Repo(name,d,x.optInt("stargazers_count")));}
   return result;
 }
 static List<Asset> assets(String raw)throws Exception{
   String r=repo(raw);JSONArray releases=new JSONArray(get("/repos/"+r+"/releases?per_page=10"));List<Asset> result=new ArrayList<>();
   for(int i=0;i<releases.length()&&result.size()<50;i++){
     JSONObject release=releases.getJSONObject(i);if(release.optBoolean("draft")||release.optBoolean("prerelease"))continue;JSONArray files=release.getJSONArray("assets");
     for(int k=0;k<files.length()&&result.size()<50;k++){JSONObject x=files.getJSONObject(k);String n=x.optString("name"),u=x.optString("browser_download_url"),hash=x.optString("digest"),tag=release.optString("tag_name");long size=x.optLong("size");
       if(!ModDownloads.TYPES.contains(ModEngine.extension(n))||size<=0||size>ModDownloads.LIMIT||!u.startsWith("https://github.com/"+r+"/releases/download/"))continue;
       try{ModDownloads.archiveName(n);ModDownloads.url(u);}catch(IOException invalid){continue;}
       result.add(new Asset(n,u,hash.matches("sha256:[0-9a-fA-F]{64}")?hash.substring(7):"",tag,size));
     }
   }
   return result;
 }
}
