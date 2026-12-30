package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Paths verified for the user's 2.10 AML build. Legacy layout is never used for 2.10. */
final class GamePaths {
 static final String PKG="com.rockstargames.gtasa";
 final Path storage,root,files,mods,configs,cleo,obb,legacy;
 GamePaths(Path storage){
   this.storage=storage.toAbsolutePath().normalize();
   root=this.storage.resolve("Android_unprotected/data/"+PKG);files=root.resolve("files");mods=root.resolve("mods");configs=root.resolve("configs");
   cleo=this.storage.resolve("cleo/sa");obb=this.storage.resolve("Android_unprotected/obb/"+PKG);legacy=this.storage.resolve("GTASA");
 }
 static boolean directory(Path p){try{return Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS)&&p.toRealPath().equals(p.toAbsolutePath().normalize());}catch(IOException e){return false;}}
 boolean ready(){return directory(root)&&directory(files);}
 boolean aml(String version){return version==null||!version.matches("(?s)^2\\.11(?:[^0-9].*|$)");}
 boolean ready(String version){return aml(version)?ready():directory(legacy.resolve("modloader"));}
 ModEngine engine(String version)throws IOException{
   if(aml(version)){if(!ready())throw new IOException("Запусти GTA 2.10 AML: не найден "+files);return new ModEngine(this);}
   return new ModEngine(legacy);
 }
 static GamePaths fromRoot(Path root)throws IOException{
   Path p=root.toAbsolutePath().normalize();
   if(!p.endsWith("Android_unprotected/data/"+PKG))return null;
   Path storage=p.getParent().getParent().getParent();return new GamePaths(storage);
 }
 Path lua()throws IOException{
   // Only detected folders in the actual 2.10 layout, not old Android/media.
   List<Path> candidates=new ArrayList<>();
   for(Path p:new Path[]{files.resolve("monetloader"),root.resolve("monetloader"),files.resolve("moonloader")})if(directory(p))candidates.add(p);
   if(candidates.size()!=1)throw new IOException(candidates.isEmpty()?"MonetLoader не найден в каталоге GTA 2.10. Проверь его фактический путь.":"Обнаружено несколько папок Lua; путь неоднозначен.");
   return candidates.get(0);
 }
 Map<String,Path> snapshotRoots() {
   Map<String,Path> roots=new LinkedHashMap<>();roots.put("AML210-data",root);if(directory(cleo))roots.put("AML210-cleo",cleo);return roots;
 }
}
