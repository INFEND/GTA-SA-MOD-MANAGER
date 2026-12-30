package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Explicitly confirmed mixed asset/script packages, never installs native code. */
final class MixedImport {
 final ModEngine engine; final Path storage;
 MixedImport(ModEngine e,Path storage){engine=e;this.storage=storage;}
 static final Set<String> DOCS=Set.of("md","pdf","jpg","jpeg","webp","gif","nfo");
 static final class Plan {
   final Path stage;final String title;
   final List<String> assets=new ArrayList<>(),cleo=new ArrayList<>(),lua=new ArrayList<>(),skipped=new ArrayList<>(),notes=new ArrayList<>();
   final List<String> conflicts=new ArrayList<>();
   long bytes;
   Plan(Path stage,String title){this.stage=stage;this.title=title;}
   boolean available(){return !assets.isEmpty()||!cleo.isEmpty()||!lua.isEmpty();}
   String report(){return "Мод: "+title+"\nРазмер содержимого: "+String.format(Locale.ROOT,"%.2f МБ",bytes/1048576.0)+"\n\n"+ModEngine.Plan.part("Модели, текстуры и игровые данные",assets)+ModEngine.Plan.part("CLEO",cleo)+ModEngine.Plan.part("Lua",lua)+ModEngine.Plan.part("Пропущенные файлы (не устанавливаются)",skipped)+ModEngine.Plan.part("Предупреждения",notes)+ModEngine.Plan.part("Совпадающие имена игровых файлов",conflicts);}
 }
 Plan analyze(InputStream in,String name)throws IOException{
   return ArchiveSupport.withZip(engine.staging,in,name,z->read(z,ModEngine.cleanName(name)));
 }
 private Plan read(InputStream in,String name)throws IOException{
   Path stage=Files.createTempDirectory(engine.staging,"mixed-");Plan p=new Plan(stage,name);Set<String> paths=new HashSet<>(),scripts=new HashSet<>();
   try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(in))){
     ZipEntry item;int count=0;
     while((item=zip.getNextEntry())!=null){
       if(++count>ModEngine.MAX_FILES)throw new IOException("Лимит записей");
       if(ModEngine.archiveMetadata(item.getName())){p.bytes+=ModEngine.drainMetadata(zip,ModEngine.LIMIT-p.bytes);zip.closeEntry();continue;}
       String rel=ModEngine.safePath(item.getName()),low=rel.toLowerCase(Locale.ROOT);
       if(!paths.add(low))throw new IOException("Повтор пути: "+rel);
       if(item.isDirectory()){if(zip.read()!=-1)throw new IOException("Некорректный каталог");zip.closeEntry();continue;}
       String leaf=rel.substring(rel.lastIndexOf('/')+1),ext=ModEngine.extension(leaf),group=null,target=rel;
       boolean system=low.startsWith("android/")||low.contains("/android/")||low.endsWith("modloader.ini")||low.endsWith("plugins.ini")||low.endsWith("main.scm");
       if(system)p.skipped.add(rel+" · системный файл");
       else if(ModEngine.docs(rel)||DOCS.contains(ext))p.skipped.add(rel+" · документация");
       else if(CleoManager.TYPES.contains(ext)){group="cleo";target=CleoManager.name(leaf);}
       else if(ext.equals("lua")){group="lua";target=LuaManager.name(leaf);}
       else if(ModEngine.SAFE.contains(ext)){group="assets";ModBackup.validateFile(rel);}
       else p.skipped.add(rel+" · неподдерживаемый формат");
       if(group!=null&&!group.equals("assets")&&!scripts.add(group+"/"+target.toLowerCase(Locale.ROOT)))throw new IOException("Повтор имени скрипта: "+target);
       Path out=group==null?null:stage.resolve(group).resolve(target).normalize();
       if(out!=null){if(!out.startsWith(stage.resolve(group)))throw new IOException("Небезопасный путь");Files.createDirectories(out.getParent());}
       long len=0,limit="lua".equals(group)?2L*1024*1024:"cleo".equals(group)?CleoManager.LIMIT:ModEngine.LIMIT;
       try(OutputStream o=out==null?OutputStream.nullOutputStream():Files.newOutputStream(out,StandardOpenOption.CREATE_NEW)){
         byte[] b=new byte[65536];int n;while((n=zip.read(b))!=-1){len+=n;p.bytes+=n;if(len>limit||p.bytes>ModEngine.LIMIT)throw new IOException("Лимит распаковки");o.write(b,0,n);}
       }
       if(group!=null){
         if(len==0)throw new IOException("Пустой файл: "+rel);
         if(group.equals("assets")){p.assets.add(target);if(Set.of("dff","txd").contains(ext)){String note=renderware(out,ext);if(note!=null)p.notes.add(rel+" · "+note);}}
         else if(group.equals("cleo"))p.cleo.add(target);else p.lua.add(target);
       }
       zip.closeEntry();
     }
     if(!p.assets.isEmpty()){ModEngine.Plan a=new ModEngine.Plan(stage.resolve("assets"),name);a.files.addAll(p.assets);engine.findConflicts(a);p.conflicts.addAll(a.conflicts);}
     if(!p.cleo.isEmpty())p.notes.add("CLEO: опкоды и версия скриптов не проверяются.");
     if(!p.lua.isEmpty())p.notes.add("Lua: требуется установленный MonetLoader. API MoonLoader не проверяется.");
     if(!p.skipped.isEmpty())p.notes.add("Пакет может зависеть от пропущенных файлов.");
     return p;
   }catch(IOException|RuntimeException ex){try{ModEngine.deleteTree(stage);}catch(IOException e){ex.addSuppressed(e);}throw ex;}
 }
 static String renderware(Path file,String ext)throws IOException{
   byte[] h;try(InputStream in=Files.newInputStream(file)){h=in.readNBytes(12);}
   if(h.length<12)return "неполный заголовок RenderWare";
   ByteBuffer b=ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);long type=Integer.toUnsignedLong(b.getInt()),size=Integer.toUnsignedLong(b.getInt());
   if(type!=(ext.equals("dff")?16:22))return "нестандартный корневой блок RenderWare; требуется ручная проверка";
   if(size>Files.size(file)-12)return "размер блока больше файла; возможное повреждение";
   return null;
 }
 void discard(Plan p)throws IOException{if(p.stage.getParent().equals(engine.staging))ModEngine.deleteTree(p.stage);}
 String install(Plan p,boolean assets,boolean cleo,boolean lua)throws IOException{
   if(!p.stage.getParent().equals(engine.staging)||!Files.isDirectory(p.stage,LinkOption.NOFOLLOW_LINKS))throw new IOException("План недоступен");
   assets=assets&&!p.assets.isEmpty();cleo=cleo&&!p.cleo.isEmpty();lua=lua&&!p.lua.isEmpty();
   if(!assets&&!cleo&&!lua)throw new IOException("Выбери компоненты");
   CleoManager c=cleo?new CleoManager(engine.root):null;LuaManager l=lua?new LuaManager(storage,engine.root):null;
   if(c!=null)for(String n:p.cleo)if(CleoManager.existing(c.active,n)!=null||CleoManager.existing(c.saved,n)!=null)throw new IOException("Конфликт CLEO: "+n);
   if(l!=null)for(String n:p.lua)if(CleoManager.existing(l.active,n)!=null||CleoManager.existing(l.saved,n)!=null)throw new IOException("Конфликт Lua: "+n);
   List<String> doneC=new ArrayList<>(),doneL=new ArrayList<>();Path installed=null;
   try{
     // Assets start disabled; the user can activate after checking the report.
     if(assets){String n=ModEngine.PREFIX+p.title+"_mixed_"+UUID.randomUUID().toString().substring(0,8);Path dst=engine.disabled.resolve(n);if(Files.exists(engine.mods.resolve(n),LinkOption.NOFOLLOW_LINKS))throw new IOException("Конфликт мода");ModEngine.move(p.stage.resolve("assets"),dst);installed=dst;}
     if(c!=null)for(String n:p.cleo){try(InputStream in=Files.newInputStream(p.stage.resolve("cleo").resolve(n))){c.importFile(n,in);}doneC.add(n);c.disable(n);}
     if(l!=null)for(String n:p.lua){try(InputStream in=Files.newInputStream(p.stage.resolve("lua").resolve(n))){l.add(n,in);}doneL.add(n);l.disable(n);}
     return "Импортировано в отключённые:\nИгровой мод: "+(installed==null?"нет":installed.getFileName())+"\nCLEO: "+doneC.size()+"\nLua: "+doneL.size()+"\nПропущено: "+p.skipped.size()+"\nВключи нужные компоненты после проверки. Пакеты не объединены в один профиль.";
   }catch(IOException|RuntimeException ex){
     for(String n:doneL)try{l.remove(n);}catch(IOException x){ex.addSuppressed(x);}
     for(String n:doneC)try{c.remove(n);}catch(IOException x){ex.addSuppressed(x);}
     if(installed!=null)try{ModEngine.deleteTree(installed);}catch(IOException x){ex.addSuppressed(x);}
     if(ex.getSuppressed().length>0)throw new IOException("Импорт не завершён, откат мог быть неполным: "+ex.getMessage(),ex);
     throw ex;
   }
 }
}
