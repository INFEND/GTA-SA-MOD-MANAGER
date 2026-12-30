package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
/** Rebuild an existing VER2 archive, preserving entry order and untouched sector data. */
final class ImgEditor {
 static boolean supported(String n){return Set.of("dff","txd").contains(ModEngine.extension(n));}
 static long sectors(long n){return (n+2047)/2048;}
 static void validate(File file,String name)throws IOException{
   if(!supported(name)||file.length()<12||file.length()>65535L*2048)throw new IOException("Неверный размер DFF/TXD: "+name);
   byte[] header;try(InputStream in=new FileInputStream(file)){header=in.readNBytes(12);}
   ByteBuffer b=ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
   long type=Integer.toUnsignedLong(b.getInt()),size=Integer.toUnsignedLong(b.getInt());
   if(type!=(ModEngine.extension(name).equals("dff")?16:22)||size==0||size>file.length()-12)throw new IOException("Неверный заголовок RenderWare: "+name);
 }
 static List<String> list(File source)throws IOException{
   List<String> names=new ArrayList<>();try(RandomAccessFile r=new RandomAccessFile(source,"r")){for(ImgImport.Item x:ImgImport.table(r))if(supported(x.name))names.add(x.name);}
   names.sort(String.CASE_INSENSITIVE_ORDER);return names;
 }
 static void rebuild(File source,File target,Map<String,File> changes,FileOperation.Progress progress)throws IOException{
   if(changes.isEmpty()||changes.size()>100000||source.getCanonicalFile().equals(target.getCanonicalFile()))throw new IOException("Неверный план IMG");
   try(RandomAccessFile in=new RandomAccessFile(source,"r");RandomAccessFile out=new RandomAccessFile(target,"rw")){
     List<ImgImport.Item> entries=ImgImport.table(in);Set<String> all=new HashSet<>();for(ImgImport.Item item:entries)all.add(item.name);
     if(!all.containsAll(changes.keySet()))throw new IOException("Файл замены не найден в IMG");
     for(var x:changes.entrySet())validate(x.getValue(),x.getKey());
     out.setLength(0);long offset=sectors(8+32L*entries.size())*2048;out.setLength(offset);
     byte[] buf=new byte[65536],zero=new byte[2048];int index=0;
     in.seek(0);byte[] head=new byte[8];in.readFully(head);out.seek(0);out.write(head);
     for(ImgImport.Item item:entries){
       byte[] row=new byte[32];in.seek(8+index*32L);in.readFully(row);ByteBuffer b=ByteBuffer.wrap(row).order(ByteOrder.LITTLE_ENDIAN);
       File replacement=changes.get(item.name);long size=replacement==null?item.size:replacement.length(),padded=sectors(size)*2048;
       if(padded<=0||padded>65535L*2048||offset>FileOperation.MAX_FILE-padded)throw new IOException("IMG превышает допустимый размер");
       b.putInt(0,(int)(offset/2048));
       if(replacement!=null){b.putShort(4,(short)(padded/2048));b.putShort(6,(short)0);}
       out.seek(8+index*32L);out.write(row);out.seek(offset);
       long left=size;
       if(replacement==null){in.seek(item.offset);while(left>0){int n=in.read(buf,0,(int)Math.min(left,buf.length));if(n<0)throw new IOException("IMG повреждён");out.write(buf,0,n);left-=n;}}
       else{try(InputStream r=new FileInputStream(replacement)){while(left>0){int n=r.read(buf,0,(int)Math.min(left,buf.length));if(n<0)throw new IOException("Замена усечена");out.write(buf,0,n);left-=n;}if(r.read()!=-1)throw new IOException("Замена изменилась");}}
       if(padded>size)out.write(zero,0,(int)(padded-size));
       offset+=padded;index++;
       if(index%128==0)progress.step("Пересборка IMG · "+index+"/"+entries.size());
     }
     out.setLength(offset);out.getFD().sync();
   }
   try(RandomAccessFile verify=new RandomAccessFile(target,"r")){List<ImgImport.Item> rebuilt=ImgImport.table(verify);if(rebuilt.isEmpty())throw new IOException("Не удалось проверить IMG");}
 }
}
