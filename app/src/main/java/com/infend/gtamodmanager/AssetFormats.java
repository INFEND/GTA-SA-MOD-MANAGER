package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.CRC32;

/** Format decisions based on signatures and the actual mobile asset layout. */
final class AssetFormats {
 static final Pattern DB=Pattern.compile("([a-z0-9_]+)\\.(pvr|etc|dxt)\\.(dat|toc|tmb)");
 static final Pattern NODE=Pattern.compile("nodes[0-9]+\\.dat");
 static boolean binaryIpl(File f)throws IOException{try(InputStream in=new FileInputStream(f)){return Arrays.equals(in.readNBytes(4),new byte[]{'b','n','r','y'});}}
 static boolean stream(String leaf,File f,String hint)throws IOException{
   String ext=ModEngine.extension(leaf),low=leaf.toLowerCase(Locale.ROOT);
   if(Set.of("dff","txd","col","rrr").contains(ext))return true;
   if(ext.equals("ipl"))return binaryIpl(f);
   if(ext.equals("dat"))return NODE.matcher(low).matches()||hint!=null&&!AmlRoutes.XKI_DATA.contains(low)&&!DB.matcher(low).matches();
   return ext.equals("ifp")&&hint!=null&&!low.equals("ped.ifp");
 }
 static boolean dbPart(String name){return DB.matcher(name.toLowerCase(Locale.ROOT)).matches();}
 static String dbKey(String name){Matcher m=DB.matcher(name.toLowerCase(Locale.ROOT));return m.matches()?m.group(1)+"."+m.group(2):null;}
 // Protect paired texture database files from mismatched offsets. Keep individual
 // metadata/tmb replacements if the actual database pair exists, but never create
 // a half database; data and toc must be supplied together.
 static List<RecursiveArchives.Item> completeDbs(List<RecursiveArchives.Item> input,GamePaths g,AutoRouter.Result result)throws IOException{
   Map<String,Set<String>> parts=new HashMap<>();Map<String,Path> unique=new HashMap<>();Set<String> blocked=new HashSet<>();
   for(var i:input)if(dbPart(i.leaf())&&AmlRoutes.allowedSource(i.path)&&!LuaRoutes.context(i.path)){
     String name=i.leaf().toLowerCase(Locale.ROOT),key=dbKey(name);parts.computeIfAbsent(key,k->new HashSet<>()).add(ModEngine.extension(name));
     Path old=unique.putIfAbsent(name,i.file.toPath());if(old!=null&&!ConflictGuard.same(old,i.file.toPath()))blocked.add(key);
     try{AmlRoutes.validateContent("files/texdb/"+key.substring(0,key.lastIndexOf('.'))+"/"+name,i.file.toPath());}catch(IOException ex){blocked.add(key);}
   }
   for(var x:parts.entrySet()){
     Set<String> types=x.getValue();String key=x.getKey(),bank=key.substring(0,key.lastIndexOf('.'));
     boolean dat=types.contains("dat"),toc=types.contains("toc");
     if(dat!=toc||!dat&&(!Files.isRegularFile(AmlRoutes.destination(g,"files/texdb/"+bank+"/"+key+".dat"),LinkOption.NOFOLLOW_LINKS)||!Files.isRegularFile(AmlRoutes.destination(g,"files/texdb/"+bank+"/"+key+".toc"),LinkOption.NOFOLLOW_LINKS)))blocked.add(key);
   }
   Set<String> badBanks=new HashSet<>();for(String key:blocked)badBanks.add(key.substring(0,key.lastIndexOf('.')));
   for(String key:parts.keySet())if(badBanks.contains(key.substring(0,key.lastIndexOf('.'))))blocked.add(key);
   if(blocked.isEmpty())return input;
   List<RecursiveArchives.Item> out=new ArrayList<>();
   for(var i:input){
     String key=dbKey(i.leaf());String leaf=i.leaf().toLowerCase(Locale.ROOT);
     if(!LuaRoutes.context(i.path)&&(key!=null&&blocked.contains(key)||leaf.endsWith(".txt")&&badBanks.contains(leaf.substring(0,leaf.length()-4)))){
       result.skip(i.path+" · неполная/конфликтующая текстурная база: DAT и TOC должны устанавливаться согласованной парой");
     }else out.add(i);
   }return out;
 }
 // Verify entire PNG chunk stream and CRCs without decoding large textures into RAM.
 static void png(Path file,String label)throws IOException{
   long size=Files.size(file);
   try(DataInputStream in=new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))){
     byte[] sig=new byte[8];in.readFully(sig);if(!Arrays.equals(sig,new byte[]{(byte)137,80,78,71,13,10,26,10}))throw new IOException("PNG: неверная сигнатура");
     long left=size-8;boolean header=false,idat=false,end=false;int count=0;byte[] buffer=new byte[65536];
     while(left>=12&&!end){
       long len=Integer.toUnsignedLong(in.readInt());byte[] type=new byte[4];in.readFully(type);left-=12;
       if(len>left||++count>100000)throw new IOException("PNG: неверный размер чанка");
       String name=new String(type,java.nio.charset.StandardCharsets.US_ASCII);CRC32 crc=new CRC32();crc.update(type);
       if(!header&&!name.equals("IHDR"))throw new IOException("PNG: отсутствует IHDR");
       if(name.equals("IHDR")){
         if(header||len!=13)throw new IOException("PNG: неверный IHDR");byte[] h=new byte[13];in.readFully(h);crc.update(h);
         java.nio.ByteBuffer b=java.nio.ByteBuffer.wrap(h);int w=b.getInt(),ht=b.getInt(),depth=b.get()&255,color=b.get()&255;
         boolean valid=color==0&&Set.of(1,2,4,8,16).contains(depth)||color==3&&Set.of(1,2,4,8).contains(depth)||Set.of(2,4,6).contains(color)&&Set.of(8,16).contains(depth);
         if(w<=0||ht<=0||w>16384||ht>16384||(long)w*ht>67108864L||!valid||h[10]!=0||h[11]!=0||(h[12]&255)>1)throw new IOException("PNG: неподдерживаемые параметры");
         header=true;
       }else{
         if(name.equals("IDAT"))idat|=len>0;
         if(name.equals("IEND")){if(len!=0||!idat)throw new IOException("PNG: отсутствует IDAT или повреждён IEND");end=true;}
         long todo=len;while(todo>0){int n=(int)Math.min(todo,buffer.length);in.readFully(buffer,0,n);crc.update(buffer,0,n);todo-=n;}
       }
       if(crc.getValue()!=Integer.toUnsignedLong(in.readInt()))throw new IOException("PNG: ошибка CRC "+name);
       left-=len;
     }
     if(!end||left!=0)throw new IOException("PNG: усечённый или лишний хвост");
   }catch(EOFException e){throw new IOException("PNG: усечённый файл: "+label,e);}
 }
}
