package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
final class ImgImport {
 static final long SECTOR=2048,MAX=4L*1024*1024*1024;
 static final class Item{final String name;final long offset,size;Item(String name,long offset,long size){this.name=name;this.offset=offset;this.size=size;}}
 static List<Item> table(RandomAccessFile r)throws IOException{
   byte[] h=new byte[8];r.readFully(h);if(!"VER2".equals(new String(h,0,4,StandardCharsets.US_ASCII)))throw new IOException("Поддерживается только GTA SA IMG VER2");
   long count=Integer.toUnsignedLong(ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN).getInt(4)),length=r.length(),directory=8+count*32;
   if(count==0||count>100000||directory>length)throw new IOException("Некорректный каталог IMG");
   List<Item> all=new ArrayList<>();Set<String> names=new HashSet<>();
   for(int i=0;i<count;i++){
     byte[] row=new byte[32];r.readFully(row);ByteBuffer b=ByteBuffer.wrap(row).order(ByteOrder.LITTLE_ENDIAN);
     long off=Integer.toUnsignedLong(b.getInt())*SECTOR;int stream=b.getShort()&65535,archive=b.getShort()&65535;long size=(archive==0?stream:archive)*SECTOR;
     int end=8;while(end<32&&row[end]!=0)end++;String n=new String(row,8,end-8,StandardCharsets.US_ASCII);
     if(!ModEngine.safePath(n).equals(n)||n.contains("/")||!names.add(n.toLowerCase(Locale.ROOT))||size<=0||off<directory||off>length||size>length-off)throw new IOException("Некорректная запись IMG: "+n);
     all.add(new Item(n,off,size));
   }
   List<Item> sorted=new ArrayList<>(all);sorted.sort(Comparator.comparingLong(i->i.offset));long last=directory;for(Item i:sorted){if(i.offset<last)throw new IOException("Пересечение записей IMG");last=i.offset+i.size;}
   return all;
 }
 static String importAssets(ModEngine e,InputStream in,String name)throws IOException{
   Path temp=Files.createTempDirectory(e.staging,"img-");Path source=temp.resolve("source.img"),out=temp.resolve("assets");Files.createDirectory(out);
   long total=0;int good=0,skipped=0;
   try{
     try(OutputStream f=Files.newOutputStream(source)){ArchiveSupport.copy(in,f,MAX);}
     try(RandomAccessFile r=new RandomAccessFile(source.toFile(),"r")){
       List<Item> entries=table(r);byte[] buf=new byte[65536];
       for(Item item:entries){
         String ext=ModEngine.extension(item.name);
         if(!Set.of("dff","txd").contains(ext)){skipped++;continue;}
         r.seek(item.offset);byte[] header=new byte[12];r.readFully(header);ByteBuffer b=ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);long type=Integer.toUnsignedLong(b.getInt()),size=12+Integer.toUnsignedLong(b.getInt());
         if(type!=(ext.equals("dff")?16:22)||size>item.size||size<=12){skipped++;continue;}
         if(size>ModEngine.LIMIT-total||good>=ModEngine.MAX_FILES)throw new IOException("Лимит извлечения 1 ГиБ / 10000 файлов");
         try(OutputStream o=Files.newOutputStream(out.resolve(item.name),StandardOpenOption.CREATE_NEW)){o.write(header);long left=size-12;while(left>0){int k=r.read(buf,0,(int)Math.min(buf.length,left));if(k<0)throw new IOException("Повреждённый IMG");o.write(buf,0,k);left-=k;}}
         total+=size;good++;
       }
     }
     if(good==0)throw new IOException("Подходящих DFF/TXD в IMG нет");
     String id=ModEngine.PREFIX+ModEngine.cleanName(name)+"_img_"+UUID.randomUUID().toString().substring(0,8);ModEngine.move(out,e.disabled.resolve(id));
     return "Извлечено DFF/TXD: "+good+"\nПропущено: "+skipped+"\nМод отключён: "+id+"\nTXD преобразует std.stream при запуске игры. IMG не изменялся; проверка фактического отображения необходима.";
   }finally{ModEngine.deleteTree(temp);}
 }
}
