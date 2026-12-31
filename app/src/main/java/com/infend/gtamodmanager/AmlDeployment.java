package com.infend.gtamodmanager;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Reversible last-enabled-wins overlays for AML. No fake modloader directories in game paths. */
final class AmlDeployment {
 final ModEngine e;final GamePaths g;final Path state,order,baseline,journal;
 AmlDeployment(ModEngine e,GamePaths g)throws IOException{
   this.e=e;this.g=g;state=ModEngine.directory(e.root.resolve("GMM-deployment"));
   order=state.resolve("order.txt");baseline=ModEngine.directory(state.resolve("originals"));journal=state.resolve("pending");
   synchronized(AmlDeployment.class){recover();validateOrder(readOrder());}
 }
 List<String> readOrder()throws IOException{
   if(!Files.exists(order,LinkOption.NOFOLLOW_LINKS))return new ArrayList<>();
   if(!Files.isRegularFile(order,LinkOption.NOFOLLOW_LINKS)||Files.size(order)>1024*1024)throw new IOException("Журнал порядка AML повреждён");
   List<String> a=new ArrayList<>(Files.readAllLines(order,StandardCharsets.UTF_8));Set<String> seen=new HashSet<>();for(String n:a)if(!seen.add(ModBackup.id(n)))throw new IOException("Повтор пакета в журнале AML");return a;
 }
 void validateOrder(List<String> a)throws IOException{
   Set<String> actual=new HashSet<>();try(var d=Files.list(e.mods)){for(Path p:(Iterable<Path>)d::iterator){if(Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS)&&p.getFileName().toString().startsWith(ModEngine.PREFIX))actual.add(p.getFileName().toString());}}
   if(!actual.equals(new HashSet<>(a)))throw new IOException("Состояние пакетов AML и журнал не совпадают. Не изменяй GMM-active вручную.");
 }
 static String key(String rel){return rel.toLowerCase(Locale.ROOT);}
 static Path file(Path folder,String rel){return folder.resolve(rel);}
 static final class Member {final String id,rel;final Path src;Member(String i,String r,Path p){id=i;rel=r;src=p;}}
 Map<String,Member> members(String id,Path folder,boolean check)throws IOException{
   if(!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS))throw new IOException("Пакет не найден: "+id);
   Map<String,Member> result=new LinkedHashMap<>();try(var walk=Files.walk(folder)){for(Path p:(Iterable<Path>)walk::iterator){
     if(Files.isSymbolicLink(p))throw new IOException("Ссылка в пакете AML");
     if(Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))continue;
     if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||result.size()>=ModEngine.MAX_FILES)throw new IOException("Некорректный пакет AML");
     String rel=folder.relativize(p).toString().replace('\\','/');AmlRoutes.validate(rel);if(check)AmlRoutes.validateContent(rel,p);
     if(result.putIfAbsent(key(rel),new Member(id,rel,p))!=null)throw new IOException("Повтор целевого файла: "+rel);
   }}if(result.isEmpty())throw new IOException("Пустой пакет AML");return result;
 }
 Map<String,List<Member>> stacks(List<String> ids)throws IOException{
   Map<String,List<Member>> result=new HashMap<>();for(String id:ids)for(var x:members(id,e.mods.resolve(id),false).entrySet())result.computeIfAbsent(x.getKey(),k->new ArrayList<>()).add(x.getValue());return result;
 }
 static Member top(List<Member> l){return l==null||l.isEmpty()?null:l.get(l.size()-1);}
 static String digest(Path file)throws IOException{
   if(file==null||!Files.exists(file,LinkOption.NOFOLLOW_LINKS))return "-";
   if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))throw new IOException("Необычный файл: "+file);
   MessageDigest md=AutoVersions.sha();try(InputStream in=Files.newInputStream(file)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}return AutoVersions.hex(md.digest());
 }
 Path baseline(String k){return baseline.resolve(AutoVersions.hex(AutoVersions.sha().digest(k.getBytes(StandardCharsets.UTF_8)))+".bin");}
 static void write(Path dst,Path src)throws IOException{
   if(src==null){if(Files.exists(dst,LinkOption.NOFOLLOW_LINKS)){if(!Files.isRegularFile(dst,LinkOption.NOFOLLOW_LINKS))throw new IOException("Небезопасный ресурс: "+dst);Files.delete(dst);}return;}
   if(!Files.isRegularFile(src,LinkOption.NOFOLLOW_LINKS))throw new IOException("Нет исходной копии: "+src);
   Files.createDirectories(dst.getParent());if(!GamePaths.directory(dst.getParent()))throw new IOException("Небезопасный каталог: "+dst.getParent());
   Path temp=Files.createTempFile(dst.getParent(),".gmm-replace-",".tmp");
   try{Files.copy(src,temp,StandardCopyOption.REPLACE_EXISTING);Files.move(temp,dst,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(temp);}
 }
 void saveOrder(List<String> ids)throws IOException{Path t=Files.createTempFile(state,"order-",".tmp");try{Files.write(t,ids,StandardCharsets.UTF_8);Files.move(t,order,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(t);}}
 static final class Change{
   final String rel,key,before,after;final Path beforeFile,next;
   Change(String rel,String key,String before,String after,Path beforeFile,Path next){this.rel=rel;this.key=key;this.before=before;this.after=after;this.beforeFile=beforeFile;this.next=next;}
 }
 void cleanupCommitted()throws IOException{Path trash=state.resolve("committed-"+UUID.randomUUID());ModEngine.move(journal,trash);try{ModEngine.deleteTree(trash);}catch(IOException ignored){}}
 void recover()throws IOException{
   if(!Files.exists(journal,LinkOption.NOFOLLOW_LINKS))return;
   if(!GamePaths.directory(journal))throw new IOException("Небезопасный журнал AML");
   if(Files.isRegularFile(journal.resolve("committed"),LinkOption.NOFOLLOW_LINKS)){cleanupCommitted();return;}
   List<String> meta=Files.readAllLines(journal.resolve("meta"),StandardCharsets.UTF_8);
   if(meta.size()!=2||!Set.of("enable","disable").contains(meta.get(0)))throw new IOException("Повреждённый журнал AML");
   boolean enable=meta.get(0).equals("enable");String id=ModBackup.id(meta.get(1));
   List<String[]> rows=new ArrayList<>();List<String> records=Files.readAllLines(journal.resolve("changes"),StandardCharsets.UTF_8);
   if(records.size()>ModEngine.MAX_FILES)throw new IOException("Журнал слишком большой");
   for(int i=0;i<records.size();i++){
     String[] p=records.get(i).split("\t",-1);if(p.length!=3||!p[1].matches("-|[0-9a-f]{64}")||!p[2].matches("-|[0-9a-f]{64}"))throw new IOException("Повреждена запись AML");
     Path dest=AmlRoutes.destination(g,p[0]);String live=digest(dest);
     if(!live.equals(p[1])&&!live.equals(p[2]))throw new IOException("Откат AML остановлен: извне изменён "+p[0]+". Копии сохранены в "+journal);
     if(!p[1].equals("-")&&!digest(journal.resolve("before").resolve(""+i)).equals(p[1]))throw new IOException("Повреждена резервная копия AML");rows.add(p);
   }
   for(int i=rows.size()-1;i>=0;i--){String[] p=rows.get(i);Path dest=AmlRoutes.destination(g,p[0]);if(!digest(dest).equals(p[1]))write(dest,p[1].equals("-")?null:journal.resolve("before").resolve(""+i));}
   Path old=(enable?e.disabled:e.mods).resolve(id),next=(enable?e.mods:e.disabled).resolve(id);
   if(Files.isDirectory(next,LinkOption.NOFOLLOW_LINKS)&&!Files.exists(old,LinkOption.NOFOLLOW_LINKS))ModEngine.move(next,old);
   if(!Files.isDirectory(old,LinkOption.NOFOLLOW_LINKS)||Files.exists(next,LinkOption.NOFOLLOW_LINKS))throw new IOException("Не удалось восстановить папку пакета "+id);
   saveOrder(Files.readAllLines(journal.resolve("old-order"),StandardCharsets.UTF_8));ModEngine.deleteTree(journal);
 }
 void change(String id,boolean enable)throws IOException{
   synchronized(AmlDeployment.class){
     recover();ModBackup.id(id);List<String> old=readOrder();validateOrder(old);if(old.contains(id)==enable)throw new IOException("Пакет уже в выбранном состоянии");
     Path from=(enable?e.disabled:e.mods).resolve(id),to=(enable?e.mods:e.disabled).resolve(id);
     if(Files.exists(to,LinkOption.NOFOLLOW_LINKS))throw new IOException("Дубликат пакета");
     Map<String,Member> touched=members(id,from,enable);
     if(enable){AmlRoutes.requireXki(g,touched.keySet());LuaRoutes.require(g,touched.keySet());}
     Map<String,List<Member>> current=stacks(old);
     List<String> nextOrder=new ArrayList<>(old);if(enable)nextOrder.add(id);else nextOrder.remove(id);
     Path temp=Files.createTempDirectory(state,"transaction-");Path copies=Files.createDirectory(temp.resolve("before"));List<Change> changes=new ArrayList<>();
     boolean pending=false;
     try{
       int index=0;for(var entry:touched.entrySet()){
         String k=entry.getKey(),rel=entry.getValue().rel;List<Member> stack=new ArrayList<>(current.getOrDefault(k,List.of()));Member was=top(stack);
         if(was!=null)rel=was.rel;Path dest=AmlRoutes.destination(g,rel);String live=digest(dest);
         if(was!=null&&!live.equals(digest(was.src)))throw new IOException("Файл изменён извне: "+rel+". Не перезаписываю; сохрани изменения отдельно.");
         Path orig=baseline(k);if(was==null){if(!enable)throw new IOException("Нет активной записи "+rel);Files.deleteIfExists(orig);if(!live.equals("-")){Files.copy(dest,orig);if(!digest(orig).equals(live))throw new IOException("Исходный файл изменился: "+rel);}}
         if(enable)stack.add(entry.getValue());else stack.removeIf(x->x.id.equals(id));Member now=top(stack);
         Path src=now!=null?now.src:Files.isRegularFile(orig,LinkOption.NOFOLLOW_LINKS)?orig:null;
         String after=digest(src);Path saved=copies.resolve(""+index++);
         if(!live.equals("-")){Files.copy(dest,saved);if(!digest(saved).equals(live))throw new IOException("Исходный файл изменился: "+rel);}
         changes.add(new Change(rel,k,live,after,saved,src));
       }
       List<String> rows=new ArrayList<>();for(Change c:changes)rows.add(c.rel+"\t"+c.before+"\t"+c.after);
       Files.write(temp.resolve("meta"),List.of(enable?"enable":"disable",id),StandardCharsets.UTF_8);Files.write(temp.resolve("changes"),rows,StandardCharsets.UTF_8);Files.write(temp.resolve("old-order"),old,StandardCharsets.UTF_8);
       ModEngine.move(temp,journal);pending=true;
       for(Change c:changes){Path dest=AmlRoutes.destination(g,c.rel);if(!digest(dest).equals(c.before)||!digest(c.next).equals(c.after))throw new IOException("Ресурс изменился во время установки: "+c.rel);if(!c.before.equals(c.after))write(dest,c.next);}
       ModEngine.move(from,to);saveOrder(nextOrder);Files.write(journal.resolve("committed"),new byte[]{1},StandardOpenOption.CREATE_NEW);
       // Commit is durable; cleanup may be retried on the next run.
       try{cleanupCommitted();}catch(IOException ignored){}
       if(!enable)for(Change c:changes){List<Member> st=current.get(c.key);if(st!=null&&st.size()==1)try{Files.deleteIfExists(baseline(c.key));}catch(IOException ignored){}}
     }catch(IOException|RuntimeException ex){if(pending)try{recover();}catch(IOException rollback){ex.addSuppressed(rollback);throw new IOException("Неполный откат AML. "+rollback.getMessage(),ex);}throw ex;}
     finally{if(!pending)ModEngine.deleteTree(temp);}
   }
 }
 List<ConflictGuard.Hit> hits(ModEngine.Plan p,String excluded)throws IOException{
   Map<String,List<Member>> active=stacks(readOrder());List<ConflictGuard.Hit> hits=new ArrayList<>();
   for(String rel:p.files){AmlRoutes.validate(rel);Path src=p.dir.resolve(rel);String k=key(rel);List<Member> others=active.getOrDefault(k,List.of());
     for(Member m:others)if(!m.id.equals(excluded)&&!ConflictGuard.same(src,m.src))hits.add(new ConflictGuard.Hit(m.id,k,m.rel));
     if(others.isEmpty()&&(rel.startsWith("mods/")||rel.startsWith("cleo/")||LuaRoutes.managed(rel)||rel.startsWith("configs/")||FontRoutes.target(rel))){Path dst=AmlRoutes.destination(g,rel);if(Files.isRegularFile(dst,LinkOption.NOFOLLOW_LINKS)&&!ConflictGuard.same(src,dst))hits.add(new ConflictGuard.Hit("Внешний файл: "+rel,k,rel));}
     if(hits.size()>1000)throw new IOException("Слишком много конфликтов AML");
   }hits.addAll(XkiConflicts.hits(g,active,p,excluded));if(hits.size()>1000)throw new IOException("Слишком много конфликтов AML");return hits;
 }
 Map<String,List<String>> audit()throws IOException{
   Map<String,List<String>> result=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
   Map<String,List<Member>> active=stacks(readOrder());
   for(var entry:active.entrySet()){List<Member> all=entry.getValue();Map<String,String> hashes=new HashMap<>();if(all.size()>1){for(Member a:all)hashes.put(a.id,digest(a.src));for(Member a:all)for(Member b:all)if(!a.id.equals(b.id)&&!hashes.get(a.id).equals(hashes.get(b.id)))ConflictGuard.addReason(result,a.id,a.rel+" · разные данные с "+b.id+"; применяется "+top(all).id);}
     if(!all.isEmpty()){Member a=top(all);Path dst=AmlRoutes.destination(g,a.rel);Path original=baseline(entry.getKey());if((a.rel.startsWith("mods/")||a.rel.startsWith("cleo/")||LuaRoutes.managed(a.rel)||a.rel.startsWith("configs/")||FontRoutes.target(a.rel))&&Files.isRegularFile(original,LinkOption.NOFOLLOW_LINKS)&&!ConflictGuard.same(original,a.src))ConflictGuard.addReason(result,a.id,a.rel+" · заменён внешний файл, оригинал сохранён");if(!digest(dst).equals(digest(a.src)))ConflictGuard.addReason(result,a.id,a.rel+" · фактический файл изменён или отсутствует");}
   }XkiConflicts.audit(g,active,result);return result;
 }
 boolean owns(String rel)throws IOException{return stacks(readOrder()).containsKey(key(rel));}
}
