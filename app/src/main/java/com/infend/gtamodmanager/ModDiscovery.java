package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.zip.*;
import org.apache.commons.compress.archivers.sevenz.*;
import com.github.junrar.Archive;
import com.github.junrar.ArchiveOptions;
import com.github.junrar.rarfile.FileHeader;

/** Discover recognizable GTA resources without treating every downloaded archive as a mod. */
final class ModDiscovery {
 static final String FOLDER="GTASAMODS";
 static final int MAX_SCAN=200000,MAX_ARCHIVE_ENTRIES=100000,MAX_NESTED_DEPTH=4;
 static final long NESTED_LIMIT=64L*1024*1024,TOTAL_NESTED=256L*1024*1024;
 static final Set<String> STRONG=Set.of("dff","txd","img","csi","csa","ifp","ipl","ide","col","gxt","fxt","rrr","fxp");
 static final Set<String> GAME_NAMES=Set.of("handling.cfg","vehicles.ide","peds.ide","weapon.dat","timecyc.dat","timecycp.dat","pedstats.dat","carcols.dat","carmods.dat","object.dat","surfinfo.dat","surface.dat","stream.ini","gta.dat","popcycle.dat","shopping.dat","animgrp.dat","default.ide","water.dat","water1.dat","fonts.dat","melee.dat","clothes.dat","pedgrp.dat","cargrp.dat","furnitur.dat","procobj.dat","plants.dat","colorcycle.dat","statdisp.dat","ar_stats.dat","gtasa_weapon_config.dat","effects.fxp","effects_pc.fxp","gta3.img","player.img","gta_int.img");
 static final class Result{
   int scanned,found,moved,errors;boolean limited;final List<String> lines=new ArrayList<>();
   void line(String s){if(lines.size()<100)lines.add(s);}
   String report(){return "Проверено файлов: "+scanned+"\nНайдено модов/ресурсов: "+found+"\nПеренесено: "+moved+"\nОшибок: "+errors+(limited?"\nДостигнут предел сканирования.":"")+"\n\n"+String.join("\n",lines);}
 }
 static boolean recognizedName(String raw){
   String n=raw.replace('\\','/').toLowerCase(Locale.ROOT),leaf=n.substring(n.lastIndexOf('/')+1),ext=ModEngine.extension(leaf);
   if(AmlRoutes.rejected(leaf))return false;
   if(FontRoutes.route(n)!=null&&FontRoutes.fontExt(ext))return true;
   if(STRONG.contains(ext)||GAME_NAMES.contains(leaf)||leaf.matches("[a-z0-9_]+\\.(pvr|etc|dxt)\\.(dat|toc|tmb)"))return true;
   boolean gta=n.contains("gtasa")||n.contains("gta_sa")||n.contains("gta-sa")||n.contains("san andreas")||n.contains("san_andreas")||n.contains("modloader/")||n.contains("cleo/")||n.contains("monetloader/")||n.contains("moonloader/")||n.contains("android_unprotected/")||n.contains("com.rockstargames.gtasa/")||n.contains("panmods/")||n.contains("f92plugins/")||n.contains("xkiloader/")||n.contains("texdb/");
   return gta&&(AmlRoutes.EXT.contains(ext)||ModEngine.SAFE.contains(ext)||Set.of("lua","cs","so","asi").contains(ext));
 }
 static boolean archive(String n){return RecursiveArchives.FORMATS.contains(ModEngine.extension(n));}
 static boolean loose(Path path,String relative)throws IOException{
   String ext=ModEngine.extension(relative);
   if(ext.equals("so")){if(!AmlRoutes.nativeName(path.getFileName().toString()))return false;try{NativeImport.validate(path);return recognizedName(relative)||relative.toLowerCase(Locale.ROOT).contains("aml");}catch(IOException e){return false;}}
   if(!recognizedName(relative)||Files.size(path)==0)return false;
   if(ImgEditor.supported(relative)){try{ImgEditor.validate(path.toFile(),path.getFileName().toString());return true;}catch(IOException e){return false;}}
   if(ext.equals("img")){try(RandomAccessFile f=new RandomAccessFile(path.toFile(),"r")){ImgImport.table(f);return true;}catch(IOException e){return false;}}
   // The remaining formats are recognized by GTA-specific name/extension. Generic Lua and CFG need context.
   return true;
 }
 static final class Budget{
   long nested;int entries;
   void entry()throws IOException{if(++entries>MAX_ARCHIVE_ENTRIES)throw new IOException("Лимит проверки записей архива");}
   void nested(long n)throws IOException{if(n<0||n>NESTED_LIMIT||nested>TOTAL_NESTED-n)throw new IOException("Лимит проверки вложенных архивов");nested+=n;}
 }
 static boolean inspect(Path file,String filename,Path temp,int depth,Budget budget)throws IOException{
   if(depth>MAX_NESTED_DEPTH)return false;
   String ext=ModEngine.extension(filename);
   if(ext.equals("zip")){
     try(ZipFile zip=new ZipFile(file.toFile())){
       List<ZipEntry> nested=new ArrayList<>();
       Enumeration<? extends ZipEntry> entries=zip.entries();
       while(entries.hasMoreElements()){ZipEntry x=entries.nextElement();budget.entry();if(x.isDirectory())continue;String name=x.getName();if(ModEngine.archiveMetadata(name))continue;ModEngine.safePath(name);
         if(recognizedName(filename+"/"+name))return true;
         if(archive(name)&&x.getSize()>0&&x.getSize()<=NESTED_LIMIT&&nested.size()<64)nested.add(x);
       }
       if(depth==MAX_NESTED_DEPTH)return false;
       for(ZipEntry x:nested){budget.nested(x.getSize());Path part=Files.createTempFile(temp,"scan-",".bin");
         try(InputStream in=zip.getInputStream(x);OutputStream out=Files.newOutputStream(part)){ArchiveSupport.copy(in,out,NESTED_LIMIT);}
         try{if(inspect(part,x.getName(),temp,depth+1,budget))return true;}finally{Files.deleteIfExists(part);}
       }
       return false;
     }
   }
   if(ext.equals("rar")){
     try(Archive ar=new Archive(file.toFile(),ArchiveOptions.builder().maxDictionarySize(128L*1024*1024).build())){
       if(ar.isEncrypted())return false;
       FileHeader x;while((x=ar.nextFileHeader())!=null){
         budget.entry();if(x.isDirectory()||x.isEncrypted()||x.isSplitBefore()||x.isSplitAfter())continue;
         String n=x.getFileName();if(ModEngine.archiveMetadata(n))continue;ModEngine.safePath(n);
         if(recognizedName(filename+"/"+n))return true;
         long size=x.getFullUnpackSize();
         if(depth<MAX_NESTED_DEPTH&&archive(n)&&size>0&&size<=NESTED_LIMIT){
           budget.nested(size);Path part=Files.createTempFile(temp,"scan-",".bin");
           try{
             try(OutputStream raw=Files.newOutputStream(part);OutputStream out=bounded(raw,NESTED_LIMIT)){ar.extractFile(x,out);}
             if(inspect(part,n,temp,depth+1,budget))return true;
           }finally{Files.deleteIfExists(part);}
         }
       }
       return false;
     }catch(IOException e){throw e;}catch(Exception e){throw new IOException("RAR: "+e.getMessage(),e);}
   }
   if(ext.equals("7z")){
     // Header-only pass first. If necessary, stream only nested archives in a second pass.
     boolean hasNested=false;
     try(SevenZFile ar=SevenZFile.builder().setFile(file.toFile()).setMaxMemoryLimitKiB(131072).get()){
       for(SevenZArchiveEntry x:ar.getEntries()){
         budget.entry();if(x.isDirectory())continue;String n=x.getName();if(ModEngine.archiveMetadata(n))continue;ModEngine.safePath(n);
         if(recognizedName(filename+"/"+n))return true;
         if(archive(n)&&x.getSize()>0&&x.getSize()<=NESTED_LIMIT)hasNested=true;
       }
     }
     if(!hasNested||depth==MAX_NESTED_DEPTH)return false;
     // Reuse the bounded normalizer for solid archives; leaves originals untouched on failure.
     try(InputStream source=Files.newInputStream(file)){return ArchiveSupport.withZip(temp,source,filename,z->{
       try(ZipInputStream in=new ZipInputStream(z)){ZipEntry x;long skipped=0;byte[] b=new byte[65536];
         while((x=in.getNextEntry())!=null){
           if(!x.isDirectory()&&archive(x.getName())){
             Path part=Files.createTempFile(temp,"scan-",".bin");
             try{
               try(OutputStream out=Files.newOutputStream(part)){ArchiveSupport.copy(in,out,NESTED_LIMIT);}
               budget.nested(Files.size(part));if(inspect(part,x.getName(),temp,depth+1,budget))return true;
             }finally{Files.deleteIfExists(part);}
           }else{int n;while((n=in.read(b))!=-1){skipped+=n;if(skipped>ModEngine.LIMIT)throw new IOException("Лимит вложенной проверки");}}
           in.closeEntry();
         }return false;
       }
     });}
   }
   return false;
 }
 static OutputStream bounded(OutputStream delegate,long max){
   return new FilterOutputStream(delegate){long count;
     public void write(int b)throws IOException{if(++count>max)throw new IOException("Лимит вложенного архива");out.write(b);}
     public void write(byte[] b,int off,int len)throws IOException{if((count+=len)>max)throw new IOException("Лимит вложенного архива");out.write(b,off,len);}
   };
 }
 static Path destination(Path base,Path relative)throws IOException{
   Path parent=base.resolve(relative).normalize().getParent();if(parent==null||!parent.startsWith(base))throw new IOException("Недопустимый путь назначения");
   Path p=base;
   for(Path part:base.relativize(parent)){p=p.resolve(part);if(Files.exists(p,LinkOption.NOFOLLOW_LINKS)&&!Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))throw new IOException("Путь назначения занят");Files.createDirectories(p);}
   String leaf=relative.getFileName().toString();int dot=leaf.lastIndexOf('.');String stem=dot>0?leaf.substring(0,dot):leaf,suffix=dot>0?leaf.substring(dot):"";
   Set<String> names=new HashSet<>();try(var list=Files.list(parent)){for(Path x:(Iterable<Path>)list::iterator)names.add(x.getFileName().toString().toLowerCase(Locale.ROOT));}
   for(int i=0;i<10000;i++){String name=i==0?leaf:stem+" ("+i+")"+suffix;if(!names.contains(name.toLowerCase(Locale.ROOT)))return parent.resolve(name);}
   throw new IOException("Нет свободного имени");
 }
 static Result scan(Path download,Path work,FileOperation.Progress progress)throws IOException{
   Path root=download.toRealPath();if(!Files.isDirectory(root,LinkOption.NOFOLLOW_LINKS))throw new IOException("Download недоступен");
   Path target=ModEngine.directory(root.resolve(FOLDER));if(!target.toRealPath().equals(target))throw new IOException("Небезопасная папка GTASAMODS");
   Result report=new Result();
   Files.walkFileTree(root,new SimpleFileVisitor<Path>(){
     @Override public FileVisitResult preVisitDirectory(Path dir,BasicFileAttributes attr){
       if(!dir.equals(root)&&(dir.equals(target)||dir.getFileName().toString().startsWith(".")))return FileVisitResult.SKIP_SUBTREE;
       return FileVisitResult.CONTINUE;
     }
     @Override public FileVisitResult visitFile(Path file,BasicFileAttributes attrs){
       if(!attrs.isRegularFile()||attrs.isSymbolicLink())return FileVisitResult.CONTINUE;
       if(++report.scanned>MAX_SCAN){report.limited=true;return FileVisitResult.TERMINATE;}
       if(report.scanned%32==0)progress.step("Проверено: "+report.scanned+" · найдено: "+report.found);
       String name=file.getFileName().toString(),relative=root.relativize(file).toString().replace('\\','/');
       if(name.startsWith(".")||name.contains(".gmm-backup-"))return FileVisitResult.CONTINUE;
       try{
         boolean candidate;
         if(archive(name)){progress.step("Проверка архива: "+name+"\nНайдено: "+report.found);candidate=inspect(file,name,work,0,new Budget());}
         else candidate=loose(file,relative);
         if(!candidate)return FileVisitResult.CONTINUE;
         report.found++;
         if(Files.size(file)!=attrs.size()||!Files.getLastModifiedTime(file,LinkOption.NOFOLLOW_LINKS).equals(attrs.lastModifiedTime())||!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))throw new IOException("Файл изменился во время проверки");
         // Archives are gathered at the library root; loose resources retain their relative directories.
         Path dest=destination(target,archive(name)?Paths.get(name):root.relativize(file));
         Files.move(file,dest);report.moved++;report.line(relative+" → "+target.relativize(dest));
       }catch(Exception ex){report.errors++;report.line("! "+relative+" · "+ex.getMessage());}
       return FileVisitResult.CONTINUE;
     }
     @Override public FileVisitResult visitFileFailed(Path file,IOException ex){report.errors++;report.line("! "+file.getFileName()+" · "+ex.getMessage());return FileVisitResult.CONTINUE;}
   });
   return report;
 }
}
