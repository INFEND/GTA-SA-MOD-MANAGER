package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Logical resource index for independent XkiLoader IMG overlays. */
final class XkiConflicts {
 static final class Entry {
   final String mod,rel,name;final Path source;final long offset,size;final boolean packed;String hash;
   Entry(String m,String r,String n,Path s,long o,long z,boolean p){mod=m;rel=r;name=n;source=s;offset=o;size=z;packed=p;}
   String key(){return "xki-entry/"+name.toLowerCase(Locale.ROOT);}
   String location(){return packed?rel+" :: "+name:rel;}
   String digest()throws IOException{
     if(hash!=null)return hash;MessageDigest md=AutoVersions.sha();
     try(RandomAccessFile f=new RandomAccessFile(source.toFile(),"r")){
       f.seek(offset);long left=size;byte[] b=new byte[65536];while(left>0){int n=(int)Math.min(left,b.length);f.readFully(b,0,n);md.update(b,0,n);left-=n;}
       // VER2 sectors are zero-padded. Identical loose and packed content is not a conflict.
       if(!packed&&ImgEditor.archiveSupported(name)&&!AmlRoutes.XKI_DATA.contains(name.toLowerCase(Locale.ROOT))){int padding=(int)(ImgEditor.sectors(size)*2048-size);if(padding>0)md.update(new byte[padding]);}
     }return hash=AutoVersions.hex(md.digest());
   }
 }
 static void add(Map<String,List<Entry>> out,String id,String rel,Path path)throws IOException{
   if(!AmlRoutes.xkiPath(rel))return;
   if(AmlRoutes.xkiImgPath(rel)){
     try(RandomAccessFile r=new RandomAccessFile(path.toFile(),"r")){
       for(ImgImport.Item item:ImgEditor.loaderEntries(r))addEntry(out,new Entry(id,rel,item.name,path,item.offset,item.size,true));
     }
   }else if(AmlRoutes.xkiAnimPath(rel)||AmlRoutes.xkiTexturePath(rel)||AmlRoutes.xkiDataPath(rel)||AmlRoutes.extraXki(rel)){
     addEntry(out,new Entry(id,rel,path.getFileName().toString(),path,0,Files.size(path),false));
   }
 }
 static void addEntry(Map<String,List<Entry>> index,Entry entry)throws IOException{
   if(index.size()>=200000&&!index.containsKey(entry.key()))throw new IOException("Слишком много ресурсов XkiLoader");
   List<Entry> list=index.computeIfAbsent(entry.key(),k->new ArrayList<>());
   if(list.size()>=1024)throw new IOException("Слишком много копий ресурса: "+entry.name);
   list.add(entry);
 }
 static Map<String,List<Entry>> active(Map<String,List<AmlDeployment.Member>> stacks)throws IOException{
   Map<String,List<Entry>> index=new HashMap<>();
   for(List<AmlDeployment.Member> all:stacks.values())for(AmlDeployment.Member m:all)add(index,m.id,m.rel,m.src);
   return index;
 }
 // Scan existing unmanaged Xki mods as read-only conflict sources. They
 // are never disabled by the manager, but conflicting resources are reported.
 static void external(GamePaths g,Map<String,List<AmlDeployment.Member>> active,Set<String> wanted,Map<String,List<Entry>> index)throws IOException{
   if(wanted.isEmpty())return;
   AmlRoutes.Xki loader;try{loader=AmlRoutes.xki(g);}catch(IOException unavailable){return;}
   Path root=AmlRoutes.xkiRoot(g,loader.prefix);if(!GamePaths.directory(root)||!loader.img&&!loader.anim&&!loader.textures&&!loader.data&&!loader.fx&&!loader.text&&!loader.audio)return;
   int count=0;
   try(var walk=Files.walk(root)){for(Path file:(Iterable<Path>)walk::iterator){
     if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))continue;
     if(++count>20000)throw new IOException("Слишком много внешних файлов XkiLoader для проверки конфликтов");
     Path sub=root.relativize(file);String group=sub.getName(0).toString();
     if(group.equalsIgnoreCase("menu")||group.equalsIgnoreCase("imenu")||!loader.group(group)||ImgArchiveEditor.historyPath(sub))continue;
     String rel=loader.prefix+"/"+sub.toString().replace('\\','/');if(active.containsKey(rel.toLowerCase(Locale.ROOT)))continue;
     String id="Внешний XkiLoader: "+group,name=file.getFileName().toString(),ext=ModEngine.extension(name);
     if(ext.equals("img")&&loader.img){
       try(RandomAccessFile r=new RandomAccessFile(file.toFile(),"r")){for(ImgImport.Item item:ImgImport.table(r)){
         if(!ImgEditor.archiveSupported(item.name)||AmlRoutes.rejected(item.name))continue;
         Entry entry=new Entry(id,rel,item.name,file,item.offset,item.size,true);if(wanted.contains(entry.key()))addEntry(index,entry);
       }}catch(IOException invalid){/* Unreadable external archive is not modified. */}
     }else if(ImgEditor.supported(name)||ext.equals("png")||AmlRoutes.XKI_DATA.contains(name.toLowerCase(Locale.ROOT))||Set.of("ide","ipl","fxp","gxt","fxt","wav","ogg","mp3","rrr").contains(ext)){
       Entry entry=new Entry(id,rel,name,file,0,Files.size(file),false);if(wanted.contains(entry.key()))addEntry(index,entry);
     }
   }}
 }
 static Map<String,List<Entry>> plan(ModEngine.Plan p)throws IOException{
   Map<String,List<Entry>> index=new HashMap<>();for(String rel:p.files)add(index,"",rel,p.dir.resolve(rel));
   for(List<Entry> all:index.values())if(all.size()>1){Entry first=all.get(0);for(Entry other:all)if(!first.digest().equals(other.digest()))throw new IOException("Внутри пакета разные версии ресурса "+first.name+" ("+first.location()+" / "+other.location()+")");}
   return index;
 }
 static List<ConflictGuard.Hit> hits(GamePaths g,Map<String,List<AmlDeployment.Member>> active,ModEngine.Plan plan,String excluded)throws IOException{
   List<ConflictGuard.Hit> result=new ArrayList<>();Map<String,List<Entry>> incoming=plan(plan);if(incoming.isEmpty())return result;
   Map<String,List<Entry>> previous=active(active);external(g,active,incoming.keySet(),previous);
   Set<String> seen=new HashSet<>();
   for(var kv:incoming.entrySet())for(Entry n:kv.getValue())for(Entry old:previous.getOrDefault(kv.getKey(),List.of())){
     if(old.mod.equals(excluded)||old.rel.equalsIgnoreCase(n.rel))continue; // normal same-path conflict already handled
     if(!n.digest().equals(old.digest())&&seen.add(old.mod+"\t"+kv.getKey()))result.add(new ConflictGuard.Hit(old.mod,kv.getKey(),old.location()));
     if(result.size()>1000)throw new IOException("Слишком много конфликтов записей XkiLoader");
   }
   return result;
 }
 static void audit(GamePaths g,Map<String,List<AmlDeployment.Member>> active,Map<String,List<String>> result)throws IOException{
   Map<String,List<Entry>> index=active(active);if(index.isEmpty())return;external(g,active,new HashSet<>(index.keySet()),index);
   for(List<Entry> entries:index.values())if(entries.size()>1){
     Set<String> seen=new HashSet<>();for(Entry a:entries)for(Entry b:entries)if(!a.mod.startsWith("Внешний XkiLoader:")&&!a.mod.equals(b.mod)&&!a.rel.equalsIgnoreCase(b.rel)&&!a.digest().equals(b.digest())&&seen.add(a.mod+"\t"+b.mod))
       ConflictGuard.addReason(result,a.mod,a.name+" · разные версии с "+b.mod+" ("+b.location()+"); итоговый приоритет определяет XkiLoader");
   }
 }
}
