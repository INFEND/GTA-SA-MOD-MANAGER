package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
final class LoaderDiagnostics {
 static String tail(Path path,int max)throws IOException{
   if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))return "";
   try(RandomAccessFile f=new RandomAccessFile(path.toFile(),"r")){int n=(int)Math.min(f.length(),max);byte[] b=new byte[n];f.seek(f.length()-n);f.readFully(b);return new String(b,StandardCharsets.UTF_8);}
 }
 static String report(ModEngine e,Path storage,String nativeDir,String version,String abi)throws IOException{
   if(e.aml!=null){
     GamePaths g=e.aml.g;StringBuilder out=new StringBuilder("GTA: "+version+"\nABI: "+abi+"\nРежим: AML 2.10\n");
     for(Path p:new Path[]{g.files,g.mods,g.configs,g.cleo,g.obb,g.files.resolve("models"),g.files.resolve("texdb"),g.files.resolve("data"),g.files.resolve("PanMods"),g.files.resolve("f92plugins")})out.append(GamePaths.directory(p)?"✓ ":"○ ").append(p).append('\n');
     out.append("Управляемых активных: ").append(e.list(false).size()).append("\nОтключённых: ").append(e.list(true).size()).append("\nВнешних AML/CLEO: ").append(new AmlExternal(e).list().size());
     for(Path p:new Path[]{g.files.resolve("fastman92limitAdjuster.log"),g.root.resolve("aml.log"),g.configs.resolve("ModLoaderCore.ini")}){String data=tail(p,8192);if(!data.isEmpty())out.append("\n\n").append(p.getFileName()).append("\n").append(data);}
     return out.append("\n\nНаличие каталога не гарантирует загрузку мода.").toString();
   }
   StringBuilder b=new StringBuilder("GTA: "+version+"\nABI устройства: "+abi+"\nКаталог: "+e.mods+"\n");
   b.append("Mod Loader: каталог найден\nINI: ").append(Files.isRegularFile(e.mods.resolve("modloader.ini"),LinkOption.NOFOLLOW_LINKS)?"найден":"нет").append('\n');
   b.append("CLEO: ").append(Files.isDirectory(e.mods.resolve("CLEO"),LinkOption.NOFOLLOW_LINKS)?"каталог найден":"нет").append('\n');
   b.append("MonetLoader: ").append(Files.isDirectory(storage.resolve("Android/media/com.rockstargames.gtasa/monetloader"),LinkOption.NOFOLLOW_LINKS)?"каталог найден":"нет").append('\n');
   if(nativeDir!=null){
     Path lib=Paths.get(nativeDir);
     for(String n:new String[]{"libGame.so","libmodloader.so","libstd.asi.so","libstd.stream.so","libCLEO.so","libmonetloader.so"}){
       b.append(n).append(": ").append(Files.isRegularFile(lib.resolve(n),LinkOption.NOFOLLOW_LINKS)?"виден":"не виден").append('\n');
     }
     b.append("Android может скрывать библиотеки других приложений; отсутствие в списке не доказывает отсутствие плагина.\n");
   }
   int active=0,external=0;for(String n:e.list(false)){if(n.startsWith(ModEngine.PREFIX))active++;else external++;}
   b.append("Активные GMM: ").append(active).append("\nВнешние каталоги: ").append(external).append("\nОтключённые: ").append(e.list(true).size()).append("\nБезопасный режим: ").append(new SafeMode(e,storage).pending()?"журнал есть":"нет").append('\n');
   String log=tail(e.mods.resolve("modloader.log"),128*1024);
   if(log.isEmpty())b.append("\nЛог отсутствует или пуст.");
   else{
     String low=log.toLowerCase(Locale.ROOT);
     for(String plugin:new String[]{"std.asi","std.stream","cleo","monetloader"})b.append("\n").append(plugin).append(": ").append(low.contains(plugin)?"упоминается в логе":"нет в последних 128 КиБ");
     int errors=0;List<String> lines=new ArrayList<>();for(String l:log.split("\n")){String s=l.toLowerCase(Locale.ROOT);if(s.contains("error")||s.contains("failed")||s.contains("no handler")||s.contains("crash")||s.contains("undefined symbol")){errors++;if(lines.size()==30)lines.remove(0);lines.add(l.length()>500?l.substring(0,500):l);}}
     b.append("\nПодозрительные строки: ").append(errors).append("\n").append(String.join("\n",lines));
     b.append("\n\nПодсказки по ошибкам:\n").append(CrashHints.analyze(log));
   }
   return b.append("\n\nЭто диагностика файлов и логов, а не подтверждение запуска плагинов.").toString();
 }
}
