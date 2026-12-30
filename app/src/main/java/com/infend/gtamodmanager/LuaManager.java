package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
final class LuaManager {
 final Path active,saved,temp;
 LuaManager(Path storage,Path root)throws IOException{
   Path base=storage.toRealPath();GamePaths layout=GamePaths.fromRoot(root);Path p=layout!=null?layout.lua():base.resolve("Android/media/com.rockstargames.gtasa/monetloader");
   if(!Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS)||!p.toRealPath().equals(p))throw new IOException("MonetLoader не обнаружен: "+p);
   active=p;Path r=root.toRealPath();saved=ModEngine.directory(r.resolve("GMM-lua-managed"));temp=ModEngine.directory(r.resolve("GMM-lua-staging"));
 }
 static String name(String n)throws IOException{if(n==null||!ModEngine.safePath(n).equals(n)||n.contains("/")||!ModEngine.extension(n).equals("lua"))throw new IOException("Выбери отдельный текстовый .lua");return n;}
 void add(String raw,InputStream in)throws IOException{
   String n=name(raw);if(CleoManager.existing(active,n)!=null||CleoManager.existing(saved,n)!=null)throw new IOException("Конфликт имени");
   ByteArrayOutputStream out=new ByteArrayOutputStream();ArchiveSupport.copy(in,out,2L*1024*1024);byte[] b=out.toByteArray();if(b.length==0)throw new IOException("Пустой Lua");
   for(byte x:b)if(x==0||x==27)throw new IOException("Бинарные Lua не поддерживаются");
   StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(b));
   Files.write(saved.resolve(n),b,StandardOpenOption.CREATE_NEW);try{enable(n);}catch(IOException ex){Files.deleteIfExists(saved.resolve(n));throw ex;}
 }
 List<String> list()throws IOException{List<String> a=new ArrayList<>();try(var p=Files.list(saved)){for(Path x:(Iterable<Path>)p::iterator)if(Files.isRegularFile(x,LinkOption.NOFOLLOW_LINKS)&&ModEngine.extension(x.toString()).equals("lua"))a.add(x.getFileName().toString());}a.sort(String.CASE_INSENSITIVE_ORDER);return a;}
 int state(String raw)throws IOException{String n=name(raw);Path x=CleoManager.existing(active,n),s=saved.resolve(n);if(!Files.isRegularFile(s,LinkOption.NOFOLLOW_LINKS))throw new IOException("Нет копии Lua");if(x==null)return 0;return x.getFileName().toString().equals(n)&&Arrays.equals(CleoManager.digest(s),CleoManager.digest(x))?1:2;}
 void enable(String raw)throws IOException{String n=name(raw);if(state(n)!=0)throw new IOException("Файл уже есть");Path p=Files.createTempFile(temp,"lua-",".tmp");try{Files.copy(saved.resolve(n),p,StandardCopyOption.REPLACE_EXISTING);if(CleoManager.existing(active,n)!=null)throw new IOException("Конфликт");ModEngine.move(p,active.resolve(n));}finally{Files.deleteIfExists(p);}}
 void disable(String raw)throws IOException{String n=name(raw);if(state(n)!=1)throw new IOException("Файл отсутствует или изменён извне");Files.delete(active.resolve(n));}
 void remove(String raw)throws IOException{String n=name(raw);int s=state(n);if(s==2)throw new IOException("Файл изменён извне");if(s==1)disable(n);Files.delete(saved.resolve(n));}
}
