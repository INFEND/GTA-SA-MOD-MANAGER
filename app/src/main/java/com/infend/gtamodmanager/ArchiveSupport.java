package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.apache.commons.compress.archivers.sevenz.*;
import com.github.junrar.Archive;
import com.github.junrar.ArchiveOptions;
import com.github.junrar.rarfile.FileHeader;
final class ArchiveSupport {
 static ModEngine.Plan analyze(ModEngine e,InputStream in,String name)throws IOException{
    String ext=ModEngine.extension(name);if(!ext.equals("rar")&&!ext.equals("7z"))return e.analyze(in,name);
    return withZip(e.staging,in,name,normalized->e.analyze(normalized,name.substring(0,name.length()-ext.length())+"zip"));
 }
 interface ZipJob<T>{T read(InputStream zip)throws IOException;}
 static <T> T withZip(Path staging,InputStream in,String name,ZipJob<T> job)throws IOException{
    return withZip(staging,in,name,ModEngine.LIMIT,ModEngine.MAX_FILES,ModEngine.LIMIT,job);
 }
 static <T> T withZip(Path staging,InputStream in,String name,long maximum,int maxEntries,long maxFile,ZipJob<T> job)throws IOException{
    String ext=ModEngine.extension(name);if(ext.equals("zip"))return job.read(in);
    if(!ext.equals("rar")&&!ext.equals("7z"))throw new IOException("Неизвестный формат архива");
    Path work=Files.createTempDirectory(staging,"archive-");
    try {
      Path source=work.resolve("source."+ext),zip=work.resolve("normalized.zip");
      try(OutputStream o=Files.newOutputStream(source)){copy(in,o,maxFile);}
      try(ZipOutputStream z=new ZipOutputStream(Files.newOutputStream(zip))){
        Writer w=new Writer(z,maximum,maxEntries,maxFile);
        if(ext.equals("7z")){
          try(SevenZFile ar=SevenZFile.builder().setFile(source.toFile()).setMaxMemoryLimitKiB(131072).get()){
            SevenZArchiveEntry x;byte[] buf=new byte[65536];
            while((x=ar.getNextEntry())!=null){if(!w.start(x.getName(),x.isDirectory(),x.getSize()))continue;int n;while((n=ar.read(buf))!=-1)w.write(buf,0,n);w.finish();}
          }
        }else{
          try(Archive ar=new Archive(source.toFile(),ArchiveOptions.builder().maxDictionarySize(128L*1024*1024).build())){
            if(ar.isEncrypted())throw new IOException("Зашифрованный RAR");
            FileHeader x;while((x=ar.nextFileHeader())!=null){
              if(x.isEncrypted()||x.isSplitBefore()||x.isSplitAfter())throw new IOException("Парольные и многотомные RAR не поддерживаются");
              if(!w.start(x.getFileName(),x.isDirectory(),x.getFullUnpackSize()))continue;
              ar.extractFile(x,w);w.finish();
            }
          }catch(Exception ex){throw new IOException("RAR: "+ex.getMessage(),ex);}
        }
      }
      try(InputStream normalized=Files.newInputStream(zip)){return job.read(normalized);}
    }finally{ModEngine.deleteTree(work);}
 }
 static void copy(InputStream in,OutputStream out,long max)throws IOException{
    byte[] b=new byte[65536];long total=0;int n;while((n=in.read(b))!=-1){if((total+=n)>max)throw new IOException("Превышен лимит размера");out.write(b,0,n);}
 }
 static class Writer extends OutputStream{
    final ZipOutputStream z;final Set<String> names=new HashSet<>();int count;long total,remaining;boolean open,discard;
    final long maximum,maxFile;final int maxEntries;
    Writer(ZipOutputStream z){this(z,ModEngine.LIMIT,ModEngine.MAX_FILES,ModEngine.LIMIT);}
    Writer(ZipOutputStream z,long max,int entries,long file){this.z=z;maximum=max;maxEntries=entries;maxFile=file;}
    boolean start(String raw,boolean dir,long size)throws IOException{
      if(++count>maxEntries)throw new IOException("Слишком много записей");
      discard=ModEngine.archiveMetadata(raw);String n=discard?null:ModEngine.safePath(raw);if(dir)return false;
      if(!discard&&!names.add(n.toLowerCase(Locale.ROOT)))throw new IOException("Повтор пути");
      if(size<0||size>maxFile||size>maximum-total)throw new IOException("Недопустимый размер");
      remaining=size;if(!discard)z.putNextEntry(new ZipEntry(n));open=true;return true;
    }
    public void write(int b)throws IOException{write(new byte[]{(byte)b},0,1);}
    public void write(byte[] b,int off,int len)throws IOException{if(!open||len>remaining||total+len>maximum)throw new IOException("Лимит распаковки");if(!discard)z.write(b,off,len);total+=len;remaining-=len;}
    void finish()throws IOException{if(remaining!=0)throw new IOException("Неверный размер записи");if(!discard)z.closeEntry();open=false;discard=false;}
 }
}
