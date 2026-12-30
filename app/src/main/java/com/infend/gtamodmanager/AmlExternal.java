package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Real pre-existing AML plugins / CLEO files, not guessed from package folder names. */
final class AmlExternal {
 final ModEngine e;final GamePaths g;final Path off;
 AmlExternal(ModEngine e)throws IOException{if(e.aml==null)throw new IOException("Не AML");this.e=e;g=e.aml.g;off=ModEngine.directory(e.root.resolve("GMM-external-off"));}
 static final class Entry{
   final String rel,name;final Path file;final boolean disabled;final int category;
   Entry(String r,Path f,boolean d){rel=r;name=(r.startsWith("cleo/")?"CLEO · ":r.startsWith("files/")?"F92 · ":"AML · ")+f.getFileName();file=f;disabled=d;category=r.startsWith("cleo/")?8:9;}
 }
 static boolean isId(String n){return n.startsWith("AML · ")||n.startsWith("CLEO · ")||n.startsWith("F92 · ");}
 String relative(String id)throws IOException{
   String leaf=id.substring(id.indexOf(" · ")+3);if(!ModEngine.safePath(leaf).equals(leaf)||leaf.contains("/"))throw new IOException("Некорректный файл");
   String rel=(id.startsWith("CLEO · ")?"cleo/":id.startsWith("F92 · ")?"files/f92plugins/":"mods/")+leaf;
   AmlRoutes.validate(rel);return rel;
 }
 List<Entry> list()throws IOException{
   List<Entry> list=new ArrayList<>();Map<String,List<AmlDeployment.Member>> managed=e.aml.stacks(e.aml.readOrder());
   for(String prefix:new String[]{"mods","files/f92plugins","cleo"}){
     Path p=prefix.equals("cleo")?g.cleo:g.root.resolve(prefix);
     Path disabled=off.resolve(prefix);
     for(boolean d:new boolean[]{false,true}){
       Path dir=d?disabled:p;if(!GamePaths.directory(dir))continue;
       try(var files=Files.list(dir)){for(Path f:(Iterable<Path>)files::iterator){
         if(!Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS))continue;
         String rel=prefix+"/"+f.getFileName();
         try{AmlRoutes.validate(rel);}catch(IOException invalid){continue;}
         if(!prefix.equals("cleo")&&!ModEngine.extension(rel).equals("so"))continue;
         if(managed.containsKey(AmlDeployment.key(rel)))continue;
         if(prefix.equals("cleo")&&Files.isRegularFile(e.root.resolve("GMM-cleo-managed").resolve(f.getFileName()),LinkOption.NOFOLLOW_LINKS))continue;
         list.add(new Entry(rel,f,d));
       }}
     }
   }
   list.sort(Comparator.comparing(a->a.name,String.CASE_INSENSITIVE_ORDER));return list;
 }
 Entry find(String id,boolean disabled)throws IOException{for(Entry x:list())if(x.name.equals(id)&&x.disabled==disabled)return x;throw new IOException("Файл отсутствует или управляется пакетом");}
 void toggle(String id,boolean enable)throws IOException{
   synchronized(AmlDeployment.class){
     Entry x=find(id,enable);Path dest=enable?AmlRoutes.destination(g,x.rel):off.resolve(x.rel);
     // It was already present in this installation; restore the exact previously disabled file.
     if(Files.exists(dest,LinkOption.NOFOLLOW_LINKS))throw new IOException("Файл назначения уже существует: "+dest);
     Files.createDirectories(dest.getParent());if(!GamePaths.directory(dest.getParent()))throw new IOException("Небезопасный каталог");
     ModEngine.move(x.file,dest);
   }
 }
}
