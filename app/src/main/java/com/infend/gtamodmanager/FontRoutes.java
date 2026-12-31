package com.infend.gtamodmanager;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Exact asset names observed in the user's GTA SA 2.10 ARM64 APK.
 * XkiLoader 1.5 does not dispatch TTF/OTF/MET; stage these in the external
 * game asset overlay, never edit the APK or claim the loader mounts them. */
final class FontRoutes {
 static final Map<String,String> NAMES;
 static {
   Map<String,String> names=new HashMap<>();
   for(String name:List.of("BRADLEYHANDITCTTBOLD.TTF","ChaletComprime-CologneSixty.otf","GTALICENSE-REGULAR.TTF",
     "HELVETICANEUELT-LIGHTCOND.TTF","HELVETICANEUELT-MEDIUMCOND.TTF","HELVETICANEUELTCOM-MD.TTF",
     "HELVETICANEUELTCOM-MDCN.TTF","HELVETICANEUELTCYR-LIGHTCN.TTF","HELVETICANEUELTCYR-MDCOND.TTF",
     "HELVETICANEUELTW1G-ROMAN.OTF","PRICEDOWNGTAVINT.TTF"))names.put(name.toLowerCase(Locale.ROOT),"files/Fonts/"+name);
   for(String lang:List.of("RussianFont","JapaneseFont"))for(String ext:List.of("met","png")){
     String name=lang+"."+ext;names.put(name.toLowerCase(Locale.ROOT),"files/Textures/Fonts/"+name);
   }
   NAMES=Collections.unmodifiableMap(names);
 }
 static String leaf(String n){return n.substring(n.lastIndexOf('/')+1);}
 static boolean atlas(String rel){String name=leaf(rel).toLowerCase(Locale.ROOT);return Set.of("russianfont.png","japanesefont.png","russianfont.met","japanesefont.met").contains(name);}
 static String route(String raw){
   if(LuaRoutes.context(raw))return null;
   String n=raw.toLowerCase(Locale.ROOT),name=leaf(n);
   if(n.contains("/configs/")||n.startsWith("configs/")||n.contains("/xkiloader/menu/"))return null;
   return NAMES.get(name);
 }
 static boolean target(String rel){return rel.equals(NAMES.get(leaf(rel).toLowerCase(Locale.ROOT)));}
 static boolean fontExt(String ext){return Set.of("ttf","otf","met").contains(ext);}
 static void sfnt(Path file)throws IOException{
   long len=Files.size(file);if(len<28||len>32L*1024*1024)throw new IOException("TTF/OTF: недопустимый размер");
   try(RandomAccessFile f=new RandomAccessFile(file.toFile(),"r")){
     int signature=f.readInt();if(signature!=0x00010000&&signature!=0x4f54544f&&signature!=0x74727565)throw new IOException("TTF/OTF: неверная сигнатура SFNT");
     int count=f.readUnsignedShort();f.skipBytes(6);if(count<1||count>256||12L+16L*count>len)throw new IOException("TTF/OTF: повреждена таблица SFNT");
     Set<String> tags=new HashSet<>();
     for(int i=0;i<count;i++){byte[] tag=new byte[4];f.readFully(tag);String name=new String(tag,StandardCharsets.US_ASCII);f.readInt();
       long offset=Integer.toUnsignedLong(f.readInt()),size=Integer.toUnsignedLong(f.readInt());
       if(!tags.add(name)||offset>len||size>len-offset||size>0&&offset<12L+16L*count)throw new IOException("TTF/OTF: повреждённая таблица "+name);
     }
     if(!tags.containsAll(Set.of("cmap","head","maxp","name"))||!tags.contains("glyf")&&!tags.contains("CFF ")&&!tags.contains("CFF2"))throw new IOException("TTF/OTF: отсутствуют обязательные таблицы шрифта");
   }
 }
 static void metrics(Path file,String rel,int width,int height)throws IOException{
   if(Files.size(file)>1024*1024)throw new IOException("MET: превышен размер");
   List<String> lines=Files.readAllLines(file,StandardCharsets.UTF_8);String stem=leaf(rel).replaceFirst("(?i)\\.met$","");
   if(lines.size()<4||!lines.get(0).trim().equals("METRICS1")||!lines.get(1).trim().equalsIgnoreCase(stem))throw new IOException("MET: неверный заголовок "+stem);
   Set<Integer> codes=new HashSet<>();try{
     int mode=Integer.parseInt(lines.get(2).trim());if(mode<0||mode>10000)throw new IOException("MET: неверный формат метрик");
     for(int i=3;i<lines.size();i++){
       String line=lines.get(i).trim();if(line.isEmpty())continue;String[] v=line.split("\\s+");if(v.length!=5)throw new IOException("MET: неверная строка метрик "+(i+1));
       int code=Integer.parseInt(v[0]),x=Integer.parseInt(v[1]),y=Integer.parseInt(v[2]),right=Integer.parseInt(v[3]),bottom=Integer.parseInt(v[4]);
       if(!Character.isValidCodePoint(code)||!codes.add(code)||x<0||y<0||right<x||bottom<y||right>width||bottom>height)throw new IOException("MET: неверные координаты/повтор символа "+code);
     }
   }catch(NumberFormatException e){throw new IOException("MET: неверное число",e);}
   if(codes.isEmpty())throw new IOException("MET: нет символов");
 }
 static void validate(String rel,Path file)throws IOException{
   String ext=ModEngine.extension(rel);if(ext.equals("ttf")||ext.equals("otf"))sfnt(file);else if(ext.equals("met"))metrics(file,rel,16384,16384);
 }
 // Check atlas and metric pair before either is copied; dimensions must agree.
 static List<RecursiveArchives.Item> checkPairs(List<RecursiveArchives.Item> all,AutoRouter.Result report)throws IOException{
   Map<String,List<RecursiveArchives.Item>> byName=new HashMap<>();
   for(var item:all){String target=route(item.path);if(target!=null&&atlas(target)&&AmlRoutes.allowedSource(item.path))byName.computeIfAbsent(leaf(target).toLowerCase(Locale.ROOT),k->new ArrayList<>()).add(item);}
   Set<RecursiveArchives.Item> blocked=Collections.newSetFromMap(new IdentityHashMap<>());
   for(String lang:List.of("russianfont","japanesefont")){
     List<RecursiveArchives.Item> png=byName.getOrDefault(lang+".png",List.of()),met=byName.getOrDefault(lang+".met",List.of());
     if(png.isEmpty()||met.isEmpty())continue;
     try{
       for(var list:List.of(png,met))for(int i=1;i<list.size();i++)if(!ConflictGuard.same(list.get(0).file.toPath(),list.get(i).file.toPath()))throw new IOException("разные версии атласа/метрик");
       Path image=png.get(0).file.toPath();AssetFormats.png(image,lang+".png");
       int width,height;try(DataInputStream in=new DataInputStream(Files.newInputStream(image))){in.skipBytes(16);width=in.readInt();height=in.readInt();}
       for(var m:met)metrics(m.file.toPath(),lang+".met",width,height);
     }catch(IOException ex){for(var list:List.of(png,met))for(var item:list){blocked.add(item);report.skip(item.path+" · несовместимая пара PNG/MET: "+ex.getMessage());}}
   }
   if(blocked.isEmpty())return all;List<RecursiveArchives.Item> result=new ArrayList<>();for(var x:all)if(!blocked.contains(x))result.add(x);return result;
 }
}
