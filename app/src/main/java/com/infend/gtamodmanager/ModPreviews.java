package com.infend.gtamodmanager;
import android.content.Context;
import android.graphics.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Only local images explicitly named as previews/screenshots are used as thumbnails. */
final class ModPreviews {
 static File path(Context c,String id)throws IOException{ModBackup.id(id);return new File(new File(c.getFilesDir(),"mod-previews"),id+".png");}
 static boolean previewName(String raw){
   String n=raw.substring(raw.lastIndexOf('/')+1).toLowerCase(Locale.ROOT),ext=ModEngine.extension(n);
   if(!Set.of("png","jpg","jpeg","webp").contains(ext))return false;
   return n.matches(".*(preview|screenshot|screen[0-9_ -]|cover|thumb|превью|скриншот|обложка).*");
 }
 static void save(Context c,String id,List<RecursiveArchives.Item> items)throws IOException{
   File out=path(c,id);if(out.isFile())return;
   for(RecursiveArchives.Item item:items){
     if(!previewName(item.path)||item.file.length()<=0||item.file.length()>16L*1024*1024)continue;
     BitmapFactory.Options info=new BitmapFactory.Options();info.inJustDecodeBounds=true;BitmapFactory.decodeFile(item.file.getAbsolutePath(),info);
     if(info.outWidth<=0||info.outHeight<=0||info.outWidth>16384||info.outHeight>16384)continue;
     BitmapFactory.Options opt=new BitmapFactory.Options();opt.inSampleSize=1;while(Math.max(info.outWidth,info.outHeight)/opt.inSampleSize>320)opt.inSampleSize*=2;
     Bitmap image=BitmapFactory.decodeFile(item.file.getAbsolutePath(),opt);if(image==null)continue;
     try{
       Files.createDirectories(out.getParentFile().toPath());File tmp=File.createTempFile("preview-",".tmp",out.getParentFile());
       try{try(OutputStream stream=new FileOutputStream(tmp)){if(!image.compress(Bitmap.CompressFormat.PNG,100,stream))throw new IOException("Не удалось сохранить превью");}Files.move(tmp.toPath(),out.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
       finally{Files.deleteIfExists(tmp.toPath());}
       return;
     }finally{image.recycle();}
   }
 }
 static Bitmap read(Context c,String id){
   try{File f=path(c,id);if(f.isFile()&&f.length()<=1024*1024)return BitmapFactory.decodeFile(f.getAbsolutePath());}catch(IOException ignored){}return null;
 }
}
