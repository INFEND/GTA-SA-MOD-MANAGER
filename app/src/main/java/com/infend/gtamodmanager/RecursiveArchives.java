package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
/** Bounded extraction of nested ZIP/RAR/7Z. Never writes archive paths directly to disk. */
final class RecursiveArchives {
 static final long LIMIT=16L*1024*1024*1024;
 static final int MAX_DEPTH=8,MAX_ENTRIES=100000;
 static final Set<String> FORMATS=Set.of("zip","rar","7z");
 static final class Item{final String path;final File file;Item(String p,File f){path=p;file=f;}String leaf(){return path.substring(path.lastIndexOf('/')+1);}}
 static final class Budget{long bytes;int entries;void entry()throws IOException{if(++entries>MAX_ENTRIES)throw new IOException("Лимит 100000 записей на пакет");}void add(int n)throws IOException{bytes+=n;if(bytes>LIMIT)throw new IOException("Лимит 16 ГиБ распаковки");}}
 static List<Item> unpack(Path work,InputStream in,String name)throws IOException{
   List<Item> items=new ArrayList<>();Budget b=new Budget();String leaf=ModEngine.safePath(name);
   if(leaf.contains("/"))throw new IOException("Неверное имя пакета");
   if(FORMATS.contains(ModEngine.extension(leaf)))walk(work,in,leaf,"",0,b,items);
   else{b.entry();File f=save(work,in,b);items.add(new Item(leaf,f));}
   return items;
 }
 static File save(Path work,InputStream in,Budget b)throws IOException{
   File f=Files.createTempFile(work,"entry-",".bin").toFile();long count=0;
   try(OutputStream out=new BufferedOutputStream(new FileOutputStream(f))){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1){b.add(n);count+=n;if(count>FileOperation.MAX_FILE)throw new IOException("Файл превышает 3900 МиБ");out.write(buffer,0,n);}}
   return f;
 }
 static void walk(Path work,InputStream in,String name,String prefix,int depth,Budget b,List<Item> items)throws IOException{
   if(depth>MAX_DEPTH)throw new IOException("Вложенность архивов превышает 8");
   ArchiveSupport.withZip(work,in,name,LIMIT,MAX_ENTRIES,FileOperation.MAX_FILE,z->{try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(z))){
     Set<String> seen=new HashSet<>();ZipEntry e;int files=0;
     while((e=zip.getNextEntry())!=null){
       b.entry();
       if(ModEngine.archiveMetadata(e.getName())){
         byte[] ignored=new byte[8192];int n;while((n=zip.read(ignored))!=-1)b.add(n);zip.closeEntry();if(!e.isDirectory())files++;continue;
       }
       String rel=ModEngine.safePath(e.getName()),path=prefix+rel;
       if(!seen.add(rel.toLowerCase(Locale.ROOT))||!GameSnapshot.safe(path))throw new IOException("Повтор или небезопасный путь: "+path);
       if(e.isDirectory()){if(zip.read()!=-1)throw new IOException("Некорректная папка");zip.closeEntry();continue;}
       files++;File data=save(work,zip,b);zip.closeEntry();
       if(FORMATS.contains(ModEngine.extension(rel))){
         try(InputStream nested=new FileInputStream(data)){walk(work,nested,rel,path+"/",depth+1,b,items);}finally{Files.deleteIfExists(data.toPath());}
       }else items.add(new Item(path,data));
     }
     if(files==0)throw new IOException("Пустой или неподдерживаемый архив: "+name);
   }return null;});
 }
}
