package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.util.*;
/** Restore existing entries from a verified older VER2 archive, preserving original sector payloads. */
final class ImgResourceRecovery {
 static final class Record{
   final ImgImport.Item item;final byte[] row;
   Record(ImgImport.Item item,byte[] row){this.item=item;this.row=row;}
 }
 static Map<String,Record> records(RandomAccessFile f)throws IOException{
   List<ImgImport.Item> table=ImgImport.table(f);Map<String,Record> result=new LinkedHashMap<>();
   int index=0;for(ImgImport.Item item:table){byte[] row=new byte[32];f.seek(8+32L*index++);f.readFully(row);result.put(item.name.toLowerCase(Locale.ROOT),new Record(item,row));}
   return result;
 }
 static boolean same(RandomAccessFile a,Record x,RandomAccessFile b,Record y,byte[] u,byte[] v)throws IOException{
   if(x.item.size!=y.item.size||!Arrays.equals(x.row,4,8,y.row,4,8))return false;
   a.seek(x.item.offset);b.seek(y.item.offset);long left=x.item.size;
   while(left>0){int n=(int)Math.min(left,u.length);a.readFully(u,0,n);b.readFully(v,0,n);if(!Arrays.equals(u,0,n,v,0,n))return false;left-=n;}
   return true;
 }
 static List<String> different(File current,File backup,FileOperation.Progress progress)throws IOException{
   List<String> names=new ArrayList<>();
   try(RandomAccessFile a=new RandomAccessFile(current,"r");RandomAccessFile b=new RandomAccessFile(backup,"r")){
     Map<String,Record> now=records(a),old=records(b);byte[] u=new byte[65536],v=new byte[65536];int count=0;
     for(var entry:now.entrySet()){Record x=entry.getValue(),y=old.get(entry.getKey());if(y!=null&&!same(a,x,b,y,u,v))names.add(x.item.name);
       if(++count%128==0)progress.step("Сравнение IMG · "+count+"/"+now.size());}
   }
   names.sort(String.CASE_INSENSITIVE_ORDER);return names;
 }
 static void restore(File current,File backup,File output,List<String> chosen,FileOperation.Progress progress)throws IOException{
   if(chosen.isEmpty()||chosen.size()>100000||output.getCanonicalFile().equals(current.getCanonicalFile())||output.getCanonicalFile().equals(backup.getCanonicalFile()))throw new IOException("Некорректный план восстановления");
   try(RandomAccessFile a=new RandomAccessFile(current,"r");RandomAccessFile b=new RandomAccessFile(backup,"r");RandomAccessFile out=new RandomAccessFile(output,"rw")){
     Map<String,Record> now=records(a),old=records(b);Set<String> selected=new HashSet<>();
     for(String name:chosen){String k=name.toLowerCase(Locale.ROOT);if(!selected.add(k)||!now.containsKey(k)||!old.containsKey(k))throw new IOException("Запись IMG не найдена: "+name);}
     long offset=ImgEditor.sectors(8+32L*now.size())*2048;out.setLength(0);out.setLength(offset);byte[] head=new byte[8];a.seek(0);a.readFully(head);out.seek(0);out.write(head);
     byte[] buf=new byte[65536];int index=0;
     for(var entry:now.entrySet()){
       Record original=entry.getValue();boolean restore=selected.contains(entry.getKey());Record data=restore?old.get(entry.getKey()):original;RandomAccessFile from=restore?b:a;
       if(data.item.size<=0||offset>FileOperation.MAX_FILE-data.item.size)throw new IOException("IMG слишком большой");
       byte[] row=original.row.clone();if(restore)System.arraycopy(data.row,4,row,4,4);ByteBuffer.wrap(row).order(ByteOrder.LITTLE_ENDIAN).putInt(0,(int)(offset/2048));
       out.seek(8+32L*index);out.write(row);out.seek(offset);from.seek(data.item.offset);long left=data.item.size;
       while(left>0){int n=(int)Math.min(left,buf.length);from.readFully(buf,0,n);out.write(buf,0,n);left-=n;}
       offset+=data.item.size;if(++index%128==0)progress.step("Восстановление IMG · "+index+"/"+now.size());
     }
     out.setLength(offset);out.getFD().sync();
   }
   try(RandomAccessFile verified=new RandomAccessFile(output,"r")){ImgImport.table(verified);}
 }
}
