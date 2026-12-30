package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
/** Rebuild an existing VER2 archive, preserving entry order and untouched sector data. */
final class ImgEditor {
 static boolean supported(String n){return Set.of("dff","txd","ifp","col").contains(ModEngine.extension(n));}
 static long sectors(long n){return (n+2047)/2048;}
 static void validate(File file,String name)throws IOException{
   if(!supported(name)||file.length()<12||file.length()>65535L*2048)throw new IOException("Неверный размер DFF/TXD/IFP/COL: "+name);
   if(ModEngine.extension(name).equals("ifp")){validateIfp(file,name);return;}
   if(ModEngine.extension(name).equals("col")){validateCol(file,name);return;}
   byte[] header;try(InputStream in=new FileInputStream(file)){header=in.readNBytes(12);}
   ByteBuffer b=ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
   long type=Integer.toUnsignedLong(b.getInt()),size=Integer.toUnsignedLong(b.getInt());
   if(type!=(ModEngine.extension(name).equals("dff")?16:22)||size==0||size>file.length()-12)throw new IOException("Неверный заголовок RenderWare: "+name);
 }
 // XkiLoader 1.5 RegisterImgArchive recognizes these streamed types.
 static boolean archiveSupported(String name){return supported(name)||Set.of("ipl","dat","rrr").contains(ModEngine.extension(name));}
 static void validateCol(File file,String name)throws IOException{
   try(RandomAccessFile in=new RandomAccessFile(file,"r")){
     while(in.getFilePointer()<in.length()){
       long start=in.getFilePointer(),left=in.length()-start;
       if(left<32)throw new IOException("Усечённый COL: "+name);
       byte[] type=new byte[4];in.readFully(type);
       long size=Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));
       if(!Set.of("COLL","COL2","COL3","COL4").contains(new String(type,java.nio.charset.StandardCharsets.US_ASCII))||size<24||size>left-8)throw new IOException("Неверный заголовок COL: "+name);
       in.seek(start+8+size);
     }
   }
 }
 static void validateArchiveResource(File file,String name)throws IOException{
   if(supported(name)){validate(file,name);return;}
   if(!archiveSupported(name)||AmlRoutes.rejected(name)||file.length()==0||file.length()>65535L*2048)throw new IOException("Недопустимый ресурс IMG: "+name);
   if(ModEngine.extension(name).equals("ipl")){
     byte[] h;try(InputStream in=new FileInputStream(file)){h=in.readNBytes(4);}
     if(!Arrays.equals(h,new byte[]{'b','n','r','y'}))throw new IOException("В IMG требуется бинарный IPL (bnry), текстовый IPL устанавливается через data/maps: "+name);
   }
 }
 static List<ImgImport.Item> loaderEntries(RandomAccessFile in)throws IOException{
   List<ImgImport.Item> entries=ImgImport.table(in);
   for(ImgImport.Item entry:entries)if(!archiveSupported(entry.name)||AmlRoutes.rejected(entry.name))throw new IOException("XkiLoader IMG: неподдерживаемая/системная запись "+entry.name);
   return entries;
 }
 static void validEntryName(String name)throws IOException{
   if(!name.matches("[a-zA-Z0-9_+.-]{1,24}")||!ModEngine.safePath(name).equals(name)||!archiveSupported(name)||AmlRoutes.rejected(name))throw new IOException("Недопустимое имя записи IMG (до 24 ASCII): "+name);
 }
 /** Build a real independent VER2 from supplied resources, optionally extending
  * a supplied verified IMG. Never fetch or copy original game assets. */
 static void overlay(File supplied,File target,Map<String,File> changes)throws IOException{
   if(supplied!=null&&supplied.getCanonicalFile().equals(target.getCanonicalFile()))throw new IOException("IMG источник совпадает с назначением");
   Map<String,File> normalized=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);for(var change:changes.entrySet()){
     validEntryName(change.getKey());validateArchiveResource(change.getValue(),change.getKey());
     if(normalized.putIfAbsent(change.getKey(),change.getValue())!=null)throw new IOException("Повтор записи IMG: "+change.getKey());
   }
   try(RandomAccessFile source=supplied==null?null:new RandomAccessFile(supplied,"r");RandomAccessFile out=new RandomAccessFile(target,"rw")){
     List<ImgImport.Item> entries=source==null?List.of():loaderEntries(source);
     Set<String> old=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);for(ImgImport.Item i:entries)old.add(i.name);
     List<String> additions=new ArrayList<>();for(String n:normalized.keySet())if(!old.contains(n))additions.add(n);
     int count=entries.size()+additions.size();if(count==0||count>100000)throw new IOException("Некорректное число записей IMG");
     out.setLength(0);long offset=sectors(8+32L*count)*2048;out.setLength(offset);
     out.writeBytes("VER2");out.writeInt(Integer.reverseBytes(count));
     byte[] buffer=new byte[65536],zeros=new byte[2048];int index=0;
     List<String> names=new ArrayList<>();for(ImgImport.Item i:entries)names.add(i.name);names.addAll(additions);
     for(String name:names){
       ImgImport.Item original=index<entries.size()?entries.get(index):null;File replacement=normalized.get(name);
       byte[] row=new byte[32];if(original!=null){source.seek(8+32L*index);source.readFully(row);}
       else{byte[] n=name.getBytes(java.nio.charset.StandardCharsets.US_ASCII);System.arraycopy(n,0,row,8,n.length);}
       long size=replacement==null?original.size:replacement.length(),padded=sectors(size)*2048;
       if(padded<=0||padded>65535L*2048||offset>FileOperation.MAX_FILE-padded)throw new IOException("IMG превышает допустимый размер");
       ByteBuffer b=ByteBuffer.wrap(row).order(ByteOrder.LITTLE_ENDIAN);b.putInt(0,(int)(offset/2048));
       if(replacement!=null){b.putShort(4,(short)(padded/2048));b.putShort(6,(short)0);}
       out.seek(8+32L*index);out.write(row);out.seek(offset);long left=size;
       if(replacement==null){source.seek(original.offset);while(left>0){int n=(int)Math.min(left,buffer.length);source.readFully(buffer,0,n);out.write(buffer,0,n);left-=n;}}
       else try(InputStream in=new FileInputStream(replacement)){while(left>0){int n=in.read(buffer,0,(int)Math.min(left,buffer.length));if(n<0)throw new IOException("Ресурс IMG изменился");out.write(buffer,0,n);left-=n;}if(in.read()!=-1)throw new IOException("Ресурс IMG изменился");}
       if(padded>size)out.write(zeros,0,(int)(padded-size));offset+=padded;index++;
     }
     out.setLength(offset);out.getFD().sync();
   }
   try(RandomAccessFile verify=new RandomAccessFile(target,"r")){loaderEntries(verify);}
 }
 // San Andreas uses ANP3; older uncompressed ANPK containers are also accepted
 // by SA. Header and bounds checks, not a guarantee of animation/skeleton compatibility.
 static void validateIfp(File file,String name)throws IOException{
   try(RandomAccessFile in=new RandomAccessFile(file,"r")){
     long length=in.length();byte[] h=new byte[12];in.readFully(h);
     String type=new String(h,0,4,java.nio.charset.StandardCharsets.US_ASCII);
     long size=Integer.toUnsignedLong(ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN).getInt(4));
     if(size==0||size>length)throw new IOException("Неверный размер IFP: "+name);
     if(type.equals("ANP3")){
       if(length<72)throw new IOException("Усечённый ANP3: "+name);
       in.seek(32);long count=Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));
       if(count==0||count>(length-36)/36)throw new IOException("Некорректное количество анимаций ANP3: "+name);
       // Check all animation/bone records stay within the supplied file.
       for(long i=0;i<count;i++){
         if(in.getFilePointer()>length-36)throw new IOException("Усечённая анимация ANP3: "+name);
         in.skipBytes(24);long bones=Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));in.skipBytes(8);
         if(bones>(length-in.getFilePointer())/36)throw new IOException("Некорректное количество костей ANP3: "+name);
         for(long j=0;j<bones;j++){
           if(in.getFilePointer()>length-36)throw new IOException("Усечённая кость ANP3: "+name);
           in.skipBytes(24);int frameType=Integer.reverseBytes(in.readInt());long frames=Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));in.skipBytes(4);
           // GTA SA: float rotation / rotation+translation (1/2),
           // compressed rotation / rotation+translation (3/4).
           if(frameType<1||frameType>4)throw new IOException("Неподдерживаемый тип кадров ANP3: "+frameType+" · "+name);
           long data=frames*(frameType==1?20:frameType==2?32:frameType==3?10:16);if(data>length-in.getFilePointer())throw new IOException("Усечённые кадры ANP3: "+name);
           in.seek(in.getFilePointer()+data);
         }
       }
     }else if(type.equals("ANPK")){
       if(length<32||size>length-8||!new String(h,8,4,java.nio.charset.StandardCharsets.US_ASCII).equals("INFO"))throw new IOException("Некорректный ANPK: "+name);
       long info=Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));
       if(info<4||info>length-16)throw new IOException("Некорректный INFO ANPK: "+name);
       long count=Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));
       if(count==0||count>(length-16)/8)throw new IOException("Некорректное количество анимаций ANPK: "+name);
     }else throw new IOException("Не распознан IFP (ANP3/ANPK): "+name);
   }
 }
 static List<String> list(File source)throws IOException{
   List<String> names=new ArrayList<>();try(RandomAccessFile r=new RandomAccessFile(source,"r")){for(ImgImport.Item x:ImgImport.table(r))if(archiveSupported(x.name)&&!AmlRoutes.rejected(x.name))names.add(x.name);}
   names.sort(String.CASE_INSENSITIVE_ORDER);return names;
 }
 static void rebuild(File source,File target,Map<String,File> changes,FileOperation.Progress progress)throws IOException{
   if(changes.isEmpty()||changes.size()>100000||source.getCanonicalFile().equals(target.getCanonicalFile()))throw new IOException("Неверный план IMG");
   try(RandomAccessFile in=new RandomAccessFile(source,"r");RandomAccessFile out=new RandomAccessFile(target,"rw")){
     List<ImgImport.Item> entries=ImgImport.table(in);Set<String> all=new HashSet<>();for(ImgImport.Item item:entries)all.add(item.name);
     if(!all.containsAll(changes.keySet()))throw new IOException("Файл замены не найден в IMG");
     for(var x:changes.entrySet())validateArchiveResource(x.getValue(),x.getKey());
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
