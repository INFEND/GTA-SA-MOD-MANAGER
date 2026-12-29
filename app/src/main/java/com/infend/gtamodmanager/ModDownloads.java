package com.infend.gtamodmanager;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
final class ModDownloads {
 static final long LIMIT=1024L*1024*1024;
 static final Set<String> TYPES=Set.of("zip","rar","7z");
 static URL url(String raw)throws IOException{
   URL u=new URL(raw.trim());
   if(!"https".equalsIgnoreCase(u.getProtocol())||u.getUserInfo()!=null||u.getHost().isEmpty()||u.getRef()!=null||(u.getPort()!=-1&&u.getPort()!=443))throw new IOException("Нужна прямая HTTPS-ссылка без логина и нестандартного порта");
   return u;
 }
 static String archiveName(String raw)throws IOException{
   String n=raw.trim();if(!ModEngine.safePath(n).equals(n)||n.contains("/")||!TYPES.contains(ModEngine.extension(n))||n.length()>100)throw new IOException("Имя должно заканчиваться .zip, .rar или .7z");
   return n;
 }
 static String hash(String raw)throws IOException{
   String s=raw.trim().toLowerCase(Locale.ROOT);if(!s.isEmpty()&&!s.matches("[0-9a-f]{64}"))throw new IOException("SHA-256: 64 шестнадцатеричных символа");return s;
 }
 static boolean signature(byte[] h,String ext){
   return switch(ext){
     case "zip" -> h.length>=4&&h[0]==80&&h[1]==75&&((h[2]==3&&h[3]==4)||(h[2]==5&&h[3]==6));
     case "rar" -> h.length>=7&&h[0]==82&&h[1]==97&&h[2]==114&&h[3]==33&&h[4]==26&&h[5]==7&&(h[6]==0||h[6]==1);
     case "7z" -> h.length>=6&&h[0]==55&&h[1]==122&&(h[2]&255)==188&&(h[3]&255)==175&&h[4]==39&&h[5]==28;
     default -> false;
   };
 }
 interface Progress{void report(long done,long total);}
 static File download(File dir,String raw,String name,String expected,Updates.Control control,Progress progress)throws Exception{
   URL u=url(raw);name=archiveName(name);expected=hash(expected);
   if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Нет каталога загрузок");
   File target=new File(dir,name);
   for(String x:Objects.requireNonNull(dir.list()))if(x.equalsIgnoreCase(name))throw new IOException("Файл уже существует: "+name);
   File part=File.createTempFile("gmm-", ".part",dir);HttpURLConnection c=null;boolean ok=false;
   try{
     for(int i=0;i<=5;i++){
       control.check();c=Updates.open(u.toString());c.setInstanceFollowRedirects(false);c.setRequestProperty("Accept-Encoding","identity");
       int code=c.getResponseCode();if(code==301||code==302||code==303||code==307||code==308){String next=c.getHeaderField("Location");c.disconnect();c=null;if(next==null||i==5)throw new IOException("Слишком много перенаправлений");u=url(new URL(u,next).toString());continue;}
       if(code!=200)throw new IOException("HTTP "+code);break;
     }
     if(c==null)throw new IOException("Нет ответа");
     long total=c.getContentLengthLong();if(total>LIMIT)throw new IOException("Лимит загрузки 1 ГиБ");
     MessageDigest md=MessageDigest.getInstance("SHA-256");long done=0;
     try(InputStream in=c.getInputStream();OutputStream out=new BufferedOutputStream(new FileOutputStream(part))){
       byte[] first=in.readNBytes(8);if(!signature(first,ModEngine.extension(name)))throw new IOException("Ссылка вернула не архив указанного типа (возможно, HTML-страницу)");
       md.update(first);out.write(first);done=first.length;progress.report(done,total);
       byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){control.check();done+=n;if(done>LIMIT)throw new IOException("Лимит загрузки 1 ГиБ");md.update(b,0,n);out.write(b,0,n);progress.report(done,total);}
     }
     control.check();if(total>=0&&done!=total)throw new IOException("Загрузка неполная");
     StringBuilder h=new StringBuilder();for(byte b:md.digest())h.append(String.format(Locale.ROOT,"%02x",b&255));if(!expected.isEmpty()&&!expected.equals(h.toString()))throw new IOException("SHA-256 не совпадает");
     if(target.exists())throw new IOException("Файл уже существует");Files.move(part.toPath(),target.toPath());ok=true;return target;
   }finally{if(c!=null)c.disconnect();if(!ok)part.delete();}
 }
 static List<File> list(File dir){File[] files=dir.listFiles(f->f.isFile()&&TYPES.contains(ModEngine.extension(f.getName())));if(files==null)return List.of();Arrays.sort(files,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));return Arrays.asList(files);}
}
