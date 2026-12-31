package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Managed Lua paths retain modules/resources and the original loader root for rollback. */
final class LuaRoutes {
 static final Set<String> ROOTS=Set.of("lua-files-monet","lua-root-monet","lua-files-moon");
 static final Set<String> RES=Set.of("lua","ini","cfg","json","xml","txt","png","jpg","jpeg","webp","ttf","otf","wav","ogg","mp3","dat","bin");
 static Path root(GamePaths g,String key){if(key.equals("lua-root-monet"))return g.root.resolve("monetloader");if(key.equals("lua-files-moon"))return g.files.resolve("moonloader");return g.files.resolve("monetloader");}
 static boolean managed(String rel){int i=rel.indexOf('/');return i>0&&ROOTS.contains(rel.substring(0,i));}
 static int anchor(String[] parts){for(int i=0;i<parts.length-1;i++)if(parts[i].equalsIgnoreCase("monetloader")||parts[i].equalsIgnoreCase("moonloader"))return i;return -1;}
 static boolean context(String raw){return anchor(raw.split("/"))>=0;}
 static String prefix(GamePaths g)throws IOException{Path p=g.lua();for(String k:ROOTS)if(root(g,k).equals(p))return k;throw new IOException("Неизвестный путь Lua");}
 static String route(String raw,GamePaths g)throws IOException{
   String[] parts=ModEngine.safePath(raw).split("/");int a=anchor(parts);String ext=ModEngine.extension(raw);
   if(a<0&&!ext.equals("lua"))return null;
   if(!RES.contains(ext)||!AmlRoutes.allowedSource(raw))return null;
   String key=prefix(g);
   if(a>=0&&parts[a].equalsIgnoreCase("moonloader")!=key.equals("lua-files-moon"))throw new IOException("Мод для другого Lua-загрузчика: "+parts[a]);
   String tail=a>=0?String.join("/",Arrays.copyOfRange(parts,a+1,parts.length)):parts[parts.length-1];
   if(a<0)for(int i=0;i<parts.length-1;i++)if(Set.of("lib","modules").contains(parts[i].toLowerCase(Locale.ROOT))){tail=String.join("/",Arrays.copyOfRange(parts,i,parts.length));break;}
   // Flat .lua is a script; explicit loader trees retain their structure.
   return key+"/"+tail;
 }
 static void validate(String rel,Path file)throws IOException{
   String ext=ModEngine.extension(rel);
   if(ext.equals("lua")){
     if(Files.size(file)>2L*1024*1024)throw new IOException("Lua: лимит 2 МиБ");
     byte[] b=Files.readAllBytes(file);for(byte x:b)if(x==0||x==27)throw new IOException("Бинарный Lua не поддерживается");
     StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b));
   }
 }
 static void require(GamePaths g,Collection<String> paths)throws IOException{
   if(paths.stream().noneMatch(LuaRoutes::managed))return;
   String prefix=prefix(g);for(String rel:paths)if(managed(rel)&&!rel.startsWith(prefix+"/"))throw new IOException("Путь Lua-загрузчика изменён: "+rel);
 }
}
