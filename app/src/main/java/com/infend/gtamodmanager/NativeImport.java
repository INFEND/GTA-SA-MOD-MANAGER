package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
final class NativeImport {
 static void validate(Path file)throws IOException{
   long len=Files.size(file);if(len<64||len>64L*1024*1024)throw new IOException("Некорректный размер .so");
   byte[] h;try(InputStream in=Files.newInputStream(file)){h=in.readNBytes(64);}
   ByteBuffer b=ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
   if(h[0]!=127||h[1]!='E'||h[2]!='L'||h[3]!='F'||h[4]!=2||h[5]!=1||h[6]!=1||(b.getShort(16)&65535)!=3||(b.getShort(18)&65535)!=183||b.getInt(20)!=1||(b.getShort(52)&65535)!=64)throw new IOException("Нужен ELF64 AArch64 ET_DYN");
   long off=b.getLong(32);int size=b.getShort(54)&65535,count=b.getShort(56)&65535;
   if(off<64||size!=56||count==0||count>4096||off>len||size*(long)count>len-off)throw new IOException("Некорректная таблица сегментов ELF");
   boolean load=false,dynamic=false;try(RandomAccessFile r=new RandomAccessFile(file.toFile(),"r")){
     r.seek(off);for(int i=0;i<count;i++){byte[] ph=new byte[56];r.readFully(ph);ByteBuffer p=ByteBuffer.wrap(ph).order(ByteOrder.LITTLE_ENDIAN);int type=p.getInt();long start=p.getLong(8),bytes=p.getLong(32),memory=p.getLong(40);if(start<0||bytes<0||start>len||bytes>len-start||(type==1&&memory<bytes))throw new IOException("Некорректный сегмент ELF");load|=type==1;dynamic|=type==2;}
   }
   if(!load||!dynamic)throw new IOException("Нет PT_LOAD/PT_DYNAMIC");
 }
 static void checkActivation(ModEngine e,Path folder)throws IOException{
   if(e.aml!=null){e.aml.members(folder.getFileName().toString(),folder,true);return;}
   Set<String> libs=new HashSet<>();
   try(var files=Files.walk(folder)){for(Path p:(Iterable<Path>)files::iterator){
     if(Files.isSymbolicLink(p))throw new IOException("Символическая ссылка в моде");
     if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))continue;
     String name=p.getFileName().toString().toLowerCase(Locale.ROOT);
     if(!name.endsWith(".so"))continue;
     if(!ModBackup.nativeFile(name)||!libs.add(name))throw new IOException("Недопустимая или повторяющаяся библиотека: "+name);
     validate(p);
   }}
   if(libs.isEmpty())return;
   try(var paths=Files.walk(e.mods)){for(Path p:(Iterable<Path>)paths::iterator)if(Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)&&libs.contains(p.getFileName().toString().toLowerCase(Locale.ROOT)))throw new IOException("Конфликт активного плагина: "+p.getFileName());}
 }
 static String installDisabled(ModEngine e,String raw,InputStream in)throws IOException{
   if(raw==null||!ModEngine.safePath(raw).equals(raw)||raw.contains("/")||!raw.toLowerCase(Locale.ROOT).endsWith(".so")||raw.toLowerCase(Locale.ROOT).startsWith("libstd.")||Set.of("libgame.so","libmodloader.so","libaml.so","libcleo.so","libshadowhook.so").contains(raw.toLowerCase(Locale.ROOT)))throw new IOException("Допустим отдельный сторонний .so, не системная библиотека загрузчика");
   try(var paths=Files.walk(e.mods)){for(Path p:(Iterable<Path>)paths::iterator)if(Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)&&p.getFileName().toString().equalsIgnoreCase(raw))throw new IOException("Конфликт активного плагина: "+raw);}
   Path stage=Files.createTempDirectory(e.staging,"native-");boolean moved=false;
   try{
     Path file=stage.resolve(e.aml!=null?"mods/"+raw:raw);Files.createDirectories(file.getParent());try(OutputStream out=Files.newOutputStream(file)){ArchiveSupport.copy(in,out,64L*1024*1024);}validate(file);
     String id=ModEngine.PREFIX+ModEngine.cleanName(raw)+"_native_"+UUID.randomUUID().toString().substring(0,8);
     ModEngine.move(stage,e.disabled.resolve(id));moved=true;
     return "Плагин подготовлен, но отключён: "+id+"\nАктивируй только если автор подтвердил "+(e.aml!=null?"GTA 2.10 ARM64 AML":"GTA 2.11 ARM64 и std.asi")+". ELF-проверка не гарантирует совместимость ABI и символов. При вылете отключи мод.";
   }finally{if(!moved)ModEngine.deleteTree(stage);}
 }
}
