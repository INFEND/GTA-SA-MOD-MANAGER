package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Transactions for standalone local GTA SA VER2 IMG files. */
final class ImgArchiveEditor {
 static final String HISTORY=".gmm-img-history-";
 static boolean historyPath(Path path){for(Path part:path)if(part.toString().startsWith(HISTORY))return true;return false;}
 static final class Snapshot {
   final File file; final String hash; final List<String> names; final int count;
   Snapshot(File f,String h,List<String> n,int c){file=f;hash=h;names=n;count=c;}
 }
 static final class Backup {
   final File file; final String hash;
   Backup(File f,String h){file=f;hash=h;}
 }
 static final class Plan {
   final Snapshot source; final Map<String,File> replacements=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
   final List<String> skipped=new ArrayList<>();
   Plan(Snapshot s){source=s;}
 }
 static String sha(File f)throws IOException {
   try {
     MessageDigest md=MessageDigest.getInstance("SHA-256");
     try(InputStream in=new BufferedInputStream(new FileInputStream(f))){byte[] b=new byte[131072];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}
     StringBuilder out=new StringBuilder();for(byte b:md.digest())out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();
   }catch(NoSuchAlgorithmException ex){throw new IOException(ex);}
 }
 static File checked(File file)throws IOException{
   File f=file.getCanonicalFile();
   if(!f.equals(file.getAbsoluteFile())||!Files.isRegularFile(f.toPath(),LinkOption.NOFOLLOW_LINKS)||!ModEngine.extension(f.getName()).equals("img")||f.length()>FileOperation.MAX_FILE)throw new IOException("Нужен обычный IMG до 3900 МиБ");
   for(Path p:f.toPath())if(p.toString().startsWith(HISTORY)||p.toString().startsWith("GMM-")||p.toString().startsWith("GMM_"))throw new IOException("Нельзя изменять служебные копии менеджера");
   return f;
 }
 static Snapshot inspect(File file)throws IOException{
   File f=checked(file);String hash=sha(f);List<String> names=new ArrayList<>();int count;
   try(RandomAccessFile r=new RandomAccessFile(f,"r")){
     List<ImgImport.Item> entries=ImgImport.table(r);count=entries.size();
     for(ImgImport.Item x:entries)if(ImgEditor.archiveSupported(x.name)&&!AmlRoutes.rejected(x.name))names.add(x.name);
   }
   names.sort(String.CASE_INSENSITIVE_ORDER);requireHash(f,hash);return new Snapshot(f,hash,Collections.unmodifiableList(names),count);
 }
 static Plan plan(Snapshot source,List<RecursiveArchives.Item> items)throws IOException{
   Plan p=new Plan(source);Map<String,String> names=new HashMap<>();for(String n:source.names)names.put(key(n),n);
   Map<String,List<RecursiveArchives.Item>> grouped=new TreeMap<>();
   for(RecursiveArchives.Item item:items){
     String n=item.leaf();
     if(!ImgEditor.archiveSupported(n)||AmlRoutes.rejected(n))continue;
     String entry=names.get(key(n));
     if(entry==null){p.skipped.add(item.path+" — не найдено в IMG");continue;}
     grouped.computeIfAbsent(entry,k->new ArrayList<>()).add(item);
   }
   for(var x:grouped.entrySet()){
     List<RecursiveArchives.Item> candidates=x.getValue();
     if(candidates.size()>1){p.skipped.add(x.getKey()+" — "+candidates.size()+" источника, выбери один и повтори импорт");continue;}
     RecursiveArchives.Item item=candidates.get(0);
     try{ImgEditor.validateArchiveResource(item.file,x.getKey());p.replacements.put(x.getKey(),item.file);}
     catch(IOException ex){p.skipped.add(item.path+" — "+ex.getMessage());}
   }
   return p;
 }
 static String key(String n){return n.toLowerCase(Locale.ROOT);}
 static void requireHash(File f,String expected)throws IOException{
   if(!expected.equals(sha(f)))throw new IOException("Файл изменился после проверки: "+f.getName()+". Открой заново.");
 }
 static File history(File source,boolean create)throws IOException{
   File dir=new File(source.getParentFile(),HISTORY+UUID.nameUUIDFromBytes(source.getName().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
   if(create)Files.createDirectories(dir.toPath());
   if(Files.exists(dir.toPath(),LinkOption.NOFOLLOW_LINKS)&&(!Files.isDirectory(dir.toPath(),LinkOption.NOFOLLOW_LINKS)||!dir.getCanonicalFile().equals(dir)))throw new IOException("Небезопасная папка истории IMG");
   return dir;
 }
 static List<Backup> backups(File source)throws IOException{
   File dir=history(checked(source),false);List<Backup> result=new ArrayList<>();if(!dir.exists())return result;
   File[] files=dir.listFiles();if(files==null)throw new IOException("История недоступна");
   for(File f:files){String n=f.getName();if(n.matches("[0-9]{13}-[0-9a-f-]{36}-[0-9a-f]{64}\\.bak")&&Files.isRegularFile(f.toPath(),LinkOption.NOFOLLOW_LINKS)&&f.getCanonicalFile().equals(f))result.add(new Backup(f,n.substring(n.length()-68,n.length()-4)));}
   result.sort(Comparator.comparing((Backup b)->b.file.getName()).reversed());return result;
 }
 static void checkBackup(Snapshot s,Backup backup)throws IOException{
   boolean valid=false;for(Backup b:backups(s.file))if(b.file.equals(backup.file)&&b.hash.equals(backup.hash)){valid=true;break;}
   if(!valid)throw new IOException("Копия не принадлежит этому IMG");
   requireHash(backup.file,backup.hash);try(RandomAccessFile r=new RandomAccessFile(backup.file,"r")){ImgImport.table(r);}
 }
 static List<String> differences(Snapshot s,Backup b,FileOperation.Progress progress)throws IOException{
   requireHash(checked(s.file),s.hash);checkBackup(s,b);
   List<String> result=ImgResourceRecovery.different(s.file,b.file,progress);
   requireHash(s.file,s.hash);requireHash(b.file,b.hash);return result;
 }
 interface Build {void run(File output)throws IOException;}
 interface Guard {void check()throws IOException;}
 static synchronized Backup apply(Plan p,Set<String> selected,Guard guard,FileOperation.Progress progress)throws IOException{
   Map<String,File> changes=new LinkedHashMap<>();for(String n:selected){File f=p.replacements.get(n);if(f==null)throw new IOException("Неверный выбор: "+n);changes.put(n,f);}
   if(changes.isEmpty())throw new IOException("Нет выбранных ресурсов");
   return transact(p.source,guard,output->{ImgEditor.rebuild(p.source.file,output,changes,progress);verify(p.source.file,null,output,changes,Collections.emptySet(),progress);},progress);
 }
 static synchronized Backup rollback(Snapshot s,Backup b,List<String> selected,Guard guard,FileOperation.Progress progress)throws IOException{
   checkBackup(s,b);
   return transact(s,guard,output->{
     if(selected==null){copy(b.file,output);requireHash(output,b.hash);}
     else{ImgResourceRecovery.restore(s.file,b.file,output,selected,progress);Set<String> keys=new HashSet<>();for(String n:selected)keys.add(key(n));verify(s.file,b.file,output,Collections.emptyMap(),keys,progress);}
     requireHash(b.file,b.hash);
   },progress);
 }
 static Backup transact(Snapshot s,Guard guard,Build build,FileOperation.Progress progress)throws IOException{
   File source=checked(s.file);guard.check();progress.step("Проверка исходного IMG");requireHash(source,s.hash);
   File dir=history(source,true);File temp=File.createTempFile(".candidate-",".tmp",dir),pending=null;
   try {
     if(dir.getUsableSpace()<source.length())throw new IOException("Недостаточно места для резервной копии");
     progress.step("Подготовка и проверка нового IMG");build.run(temp);
     try(RandomAccessFile r=new RandomAccessFile(temp,"r")){ImgImport.table(r);}
     if(dir.getUsableSpace()<source.length())throw new IOException("Недостаточно места для резервной копии");
     progress.step("Сохранение исходного IMG");pending=File.createTempFile(".backup-",".tmp",dir);copy(source,pending);requireHash(pending,s.hash);
     File saved=new File(dir,System.currentTimeMillis()+"-"+UUID.randomUUID()+"-"+s.hash+".bak");
     Files.move(pending.toPath(),saved.toPath(),StandardCopyOption.ATOMIC_MOVE);pending=null;
     guard.check();requireHash(source,s.hash);
     progress.step("Атомарная замена IMG");
     Files.move(temp.toPath(),source.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
     return new Backup(saved,s.hash);
   }finally{try{Files.deleteIfExists(temp.toPath());}catch(IOException ignored){}if(pending!=null)try{Files.deleteIfExists(pending.toPath());}catch(IOException ignored){}}
 }
 static void copy(File from,File to)throws IOException{
   try(InputStream in=new BufferedInputStream(new FileInputStream(from));FileOutputStream out=new FileOutputStream(to)){byte[] b=new byte[131072];int n;long total=0;while((n=in.read(b))!=-1){total+=n;if(total>FileOperation.MAX_FILE)throw new IOException("IMG превышает лимит");out.write(b,0,n);}out.getFD().sync();}
 }
 static void verify(File source,File backup,File output,Map<String,File> changes,Set<String> restored,FileOperation.Progress progress)throws IOException{
   try(RandomAccessFile a=new RandomAccessFile(source,"r");RandomAccessFile b=backup==null?null:new RandomAccessFile(backup,"r");RandomAccessFile z=new RandomAccessFile(output,"r")){
     Map<String,ImgResourceRecovery.Record> before=ImgResourceRecovery.records(a),after=ImgResourceRecovery.records(z),old=b==null?Collections.emptyMap():ImgResourceRecovery.records(b);
     if(!new ArrayList<>(before.keySet()).equals(new ArrayList<>(after.keySet())))throw new IOException("Каталог IMG изменился");
     byte[] u=new byte[65536],v=new byte[65536];int i=0;
     for(var x:after.entrySet()){
       String k=x.getKey();ImgResourceRecovery.Record r=x.getValue(),prev=before.get(k);
       File replacement=changes.get(prev.item.name);
       boolean ok;
       if(!r.item.name.equals(prev.item.name))throw new IOException("Имя записи IMG изменилось");
       if(replacement!=null){
         ok=r.item.size==ImgEditor.sectors(replacement.length())*2048;z.seek(r.item.offset);long remaining=replacement.length();
         try(InputStream in=new FileInputStream(replacement)){while(ok&&remaining>0){int n=(int)Math.min(remaining,u.length);if(in.readNBytes(u,0,n)!=n)throw new IOException("Замена усечена");z.readFully(v,0,n);ok=Arrays.equals(u,0,n,v,0,n);remaining-=n;}if(in.read()!=-1)ok=false;}
         for(long pad=r.item.size-replacement.length();ok&&pad>0;pad--)if(z.read()!=0)ok=false;
       }else if(restored.contains(k)){ok=old.containsKey(k)&&ImgResourceRecovery.same(b,old.get(k),z,r,u,v);}
       else ok=ImgResourceRecovery.same(a,prev,z,r,u,v);
       if(!ok)throw new IOException("Проверка записи IMG не пройдена: "+r.item.name);
       if(++i%128==0)progress.step("Проверка данных · "+i+"/"+after.size());
     }
   }
 }
}
