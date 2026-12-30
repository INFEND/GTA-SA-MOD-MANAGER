package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Local category hints. These are inferred from files, not a claim of game compatibility. */
final class ModVisuals {
 static final String[] CATEGORIES={"Все категории","Персонажи","Транспорт","Модели и текстуры","Графика","Анимации","Карты и объекты","Звук","Скрипты","Плагины","Данные и прочее"};
 static int classify(String name,Set<String> ext){
   String n=name.toLowerCase(Locale.ROOT).replace('_',' ').replace('-',' ');
   if(ext.contains("so"))return 9;
   if(ext.contains("lua")||ext.contains("csi")||ext.contains("csa")||ext.contains("cs"))return 8;
   if(ext.contains("ifp"))return 5;
   if(ext.contains("wav")||ext.contains("mp3"))return 7;
   if(ext.contains("ipl")||ext.contains("ide")||ext.contains("col")&&!ext.contains("dff")&&!ext.contains("txd"))return 6;
   if(n.matches(".*(timecyc|graphics|effects|график|погод).*")||ext.contains("fxp"))return 4;
   if(ext.contains("dff")||ext.contains("txd")||ext.contains("png")||ext.contains("img")){
     if(n.matches(".*(peds|skin|character|player|pedestrian|персонаж|скин|одежд).*"))return 1;
     if(n.matches(".*(vehicle|cars|trucks|car pack|transport|транспорт|машин|авто).*"))return 2;
     return 3;
   }return 10;
 }
 static final class Info {
   final int category;final long bytes;final boolean complete;
   Info(int category,long bytes,boolean complete){this.category=category;this.bytes=bytes;this.complete=complete;}
 }
 static Info inspect(Path folder,String name)throws IOException{
   Set<String> types=new HashSet<>();int count=0;long bytes=0;boolean complete=true;
   try(var paths=Files.walk(folder)){for(Path p:(Iterable<Path>)paths::iterator){
     if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))continue;
     if(++count>100000){complete=false;break;}String ext=ModEngine.extension(p.getFileName().toString());types.add(ext);
     if(ext.equals("img"))try(RandomAccessFile r=new RandomAccessFile(p.toFile(),"r")){for(ImgImport.Item item:ImgImport.table(r))types.add(ModEngine.extension(item.name));}catch(IOException invalid){complete=false;}
     bytes+=Files.size(p);
   }}return new Info(classify(name,types),bytes,complete);
 }
 static int category(Path folder,String name)throws IOException{return inspect(folder,name).category;}
 static String icon(int category){switch(category){case 1:return "layers";case 2:return "layers";case 3:return "layers";case 4:return "palette";case 5:return "play";case 6:return "layers";case 7:return "file";case 8:return "code";case 9:return "code";default:return "archive";}}
}

