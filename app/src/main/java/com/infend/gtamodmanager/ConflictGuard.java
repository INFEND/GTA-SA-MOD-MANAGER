package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Protect active resources; never silently disable unrelated packs. */
final class ConflictGuard {
 static String key(String path)throws IOException{
   String normalized=AutoRouter.loaderPath(path);
   if(normalized==null)return null;
   return normalized.toLowerCase(Locale.ROOT);
 }
 static boolean same(Path a,Path b)throws IOException{
   if(Files.size(a)!=Files.size(b))return false;
   try(InputStream x=Files.newInputStream(a);InputStream y=Files.newInputStream(b)){
     byte[] u=new byte[65536],v=new byte[65536];
     for(;;){int n=x.readNBytes(u,0,u.length),m=y.readNBytes(v,0,v.length);if(n!=m||!Arrays.equals(u,0,n,v,0,m))return false;if(n==0)return true;}
   }
 }
 enum Choice{CANCEL,MERGE,DISABLE}
 interface Resolver{Choice choose(List<Hit> hits)throws IOException;}
 static final class Hit{
   final String mod,key,path;
   Hit(String mod,String key,String path){this.mod=mod;this.key=key;this.path=path;}
   String text(){return key+" ← "+mod+"/"+path;}
 }
 static boolean switchable(String n){
   try{return n!=null&&ModEngine.safePath(n).equals(n)&&!n.contains("/")&&!Set.of("cleo","moonloader","monetloader","plugins","scripts","aml").contains(n.toLowerCase(Locale.ROOT));}
   catch(IOException ex){return false;}
 }
 static void moveState(ModEngine e,String name,boolean enable)throws IOException{
   if(e.aml!=null){e.toggle(name,enable);return;}
   if(!switchable(name))throw new IOException("Служебный каталог нельзя перемещать: "+name);
   Path from=(enable?e.disabled:e.mods).resolve(name),to=(enable?e.mods:e.disabled).resolve(name);
   if(!Files.isDirectory(from,LinkOption.NOFOLLOW_LINKS)||Files.exists(to,LinkOption.NOFOLLOW_LINKS))throw new IOException("Папка отсутствует или конфликтует с другой копией: "+name);
   ModEngine.move(from,to);
 }
 static List<Hit> hits(ModEngine e,ModEngine.Plan incoming,String excluded)throws IOException{
   if(e.aml!=null)return e.aml.hits(incoming,excluded);
   Map<String,Path> proposed=new HashMap<>();
   for(String file:incoming.files){
     String k=key(file);if(k==null)continue;
     if(proposed.putIfAbsent(k,incoming.dir.resolve(file))!=null)throw new IOException("Повтор целевого ресурса: "+file);
   }
   List<Hit> conflicts=new ArrayList<>();int count=0;
   for(String mod:e.list(false)){
     if(mod.equals(excluded)||mod.equalsIgnoreCase("CLEO"))continue;
     Path root=e.mods.resolve(mod);
     try(var paths=Files.walk(root)){
       for(Path p:(Iterable<Path>)paths::iterator){
         if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))continue;
         if(++count>200000)throw new IOException("Лимит аудита активных модов");
         String rel=root.relativize(p).toString().replace('\\','/'),k;
         try{k=key(rel);}catch(IOException invalid){continue;}
         Path replacement=proposed.get(k);if(replacement==null)continue;
         if(!same(p,replacement)){
           if(conflicts.size()>=1000)throw new IOException("Слишком много конфликтов");
           conflicts.add(new Hit(mod,k,rel));
         }
       }
     }
   }
   return conflicts;
 }
 static List<String> conflicts(ModEngine e,ModEngine.Plan incoming,String excluded)throws IOException{
   List<String> result=new ArrayList<>();for(Hit hit:hits(e,incoming,excluded))result.add(hit.text());return result;
 }
 static final class Decision implements AutoCloseable{
   final ModEngine e;final List<String> disabled=new ArrayList<>();final Choice choice;boolean committed;
   Decision(ModEngine e,Choice choice){this.e=e;this.choice=choice;}
   void commit(){committed=true;}
   @Override public void close()throws IOException{
     if(committed)return;IOException failure=null;
     List<String> reverse=new ArrayList<>(disabled);Collections.reverse(reverse);
     for(String n:reverse)try{moveState(e,n,true);}catch(IOException ex){if(failure==null)failure=new IOException("Не удалось восстановить отключённые моды");failure.addSuppressed(ex);}
     if(failure!=null)throw failure;
   }
 }
 static Decision decide(ModEngine e,ModEngine.Plan incoming,String excluded,Resolver resolver)throws IOException{
   List<Hit> hits=hits(e,incoming,excluded);
   if(hits.isEmpty())return new Decision(e,Choice.MERGE);
   if(resolver==null){check(e,incoming,excluded);throw new IOException("Конфликт");}
   Choice choice=resolver.choose(Collections.unmodifiableList(hits));
   if(choice==null||choice==Choice.CANCEL)throw new IOException("Пользователь отменил конфликтующий пакет");
   Decision d=new Decision(e,choice);
   if(choice==Choice.DISABLE){
     Set<String> mods=new LinkedHashSet<>();for(Hit h:hits)mods.add(h.mod);
     for(String mod:mods)if(!switchable(mod)||Files.exists(e.disabled.resolve(mod),LinkOption.NOFOLLOW_LINKS)||!Files.isDirectory(e.mods.resolve(mod),LinkOption.NOFOLLOW_LINKS))throw new IOException("Нельзя безопасно отключить: "+mod);
     try{for(String mod:mods){moveState(e,mod,false);d.disabled.add(mod);}}
     catch(IOException|RuntimeException ex){try{d.close();}catch(IOException rollback){ex.addSuppressed(rollback);}throw ex;}
   }
   return d;
 }
 static final class Resource{
   final String mod,rel;final Path path;String digest;
   Resource(String m,String r,Path p){mod=m;rel=r;path=p;}
   String digest()throws IOException{
     if(digest!=null)return digest;
     java.security.MessageDigest d=AutoVersions.sha();try(InputStream in=Files.newInputStream(path)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}
     return digest=AutoVersions.hex(d.digest());
   }
 }
 static void addReason(Map<String,List<String>> result,String mod,String reason){
   List<String> rows=result.computeIfAbsent(mod,k->new ArrayList<>());
   if(rows.size()<200)rows.add(reason);
   else if(rows.size()==200)rows.add("… дополнительные совпадения не показаны");
 }
 static Map<String,List<String>> audit(ModEngine e)throws IOException{
   if(e.aml!=null)return e.aml.audit();
   Map<String,List<Resource>> byKey=new HashMap<>();int count=0;
   for(String mod:e.list(false)){
     if(mod.equalsIgnoreCase("CLEO"))continue;Path root=e.mods.resolve(mod);
     try(var paths=Files.walk(root)){for(Path p:(Iterable<Path>)paths::iterator){
       if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))continue;
       if(++count>200000)throw new IOException("Лимит аудита активных модов");
       String rel=root.relativize(p).toString().replace('\\','/'),k;
       try{k=key(rel);}catch(IOException bad){continue;}
       if(k!=null)byKey.computeIfAbsent(k,x->new ArrayList<>()).add(new Resource(mod,rel,p));
     }}
   }
   Map<String,List<String>> result=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
   for(var entry:byKey.entrySet()){
     List<Resource> resources=entry.getValue();if(resources.size()<2)continue;
     Map<String,List<Resource>> versions=new LinkedHashMap<>();for(Resource item:resources)versions.computeIfAbsent(item.digest(),x->new ArrayList<>()).add(item);
     if(versions.size()<2)continue;
     for(var variant:versions.entrySet()){
       Set<String> otherMods=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
       for(var other:versions.entrySet())if(!other.getKey().equals(variant.getKey()))for(Resource x:other.getValue())otherMods.add(x.mod);
       for(Resource item:variant.getValue()){
         List<String> others=new ArrayList<>();for(String mod:otherMods)if(!mod.equals(item.mod)){if(others.size()<20)others.add(mod);}
         if(!others.isEmpty())addReason(result,item.mod,entry.getKey()+" · разные данные с: "+String.join(", ",others));
       }
     }
   }
   return result;
 }
 static void check(ModEngine e,ModEngine.Plan incoming,String excluded)throws IOException{
   List<String> conflicts=conflicts(e,incoming,excluded);
   if(!conflicts.isEmpty())throw new IOException("Активный ресурс с другим содержимым. Пакет игровых ресурсов не установлен; отключи конфликтующий мод и повтори импорт.\n"+String.join("\n",conflicts.subList(0,Math.min(30,conflicts.size()))));
 }
}
