package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Conservative, deterministic path routing. Unknown or ambiguous resources are reported, not guessed. */
final class AutoRouter {
 static final Set<String> ROOTS=Set.of("models","data","anim","audio","text","texdb","textures","movies","scripts");
 static final Set<String> FLAT=Set.of("dff","txd","col","ifp","ipl","ide","gxt","fxp","rrr");
 static final Set<String> DOCS=Set.of("md","pdf","jpg","jpeg","webp","gif","nfo","url");
 static boolean docs(RecursiveArchives.Item x){return ModEngine.docs(x.path)||DOCS.contains(ModEngine.extension(x.leaf()));}
 static boolean forbidden(String n){String low=n.toLowerCase(Locale.ROOT),leaf=low.substring(low.lastIndexOf('/')+1),ext=ModEngine.extension(low);return low.contains("/android/data/")||low.startsWith("android/data/")||low.contains("/android/obb/")||low.startsWith("android/obb/")||leaf.equals("androidmanifest.xml")||leaf.equals("resources.arsc")||leaf.equals("modloader.ini")||leaf.equals("plugins.ini")||leaf.equals("main.scm")||Set.of("dex","so","dll","asi","exe","apk","jar","sh","bat","cmd","py","js","pem","pk8","p12","jks","bks","obb","scm").contains(ext);}
 static String loaderPath(String path)throws IOException{
   String n=ModEngine.safePath(path),leaf=n.substring(n.lastIndexOf('/')+1),ext=ModEngine.extension(leaf);
   if(forbidden(n)||!ModEngine.SAFE.contains(ext)||CleoManager.TYPES.contains(ext))return null;
   String[] parts=n.split("/");
   if(FLAT.contains(ext))return leaf;
   for(int i=0;i<parts.length-1;i++)if(ROOTS.contains(parts[i].toLowerCase(Locale.ROOT))){
     String[] tail=Arrays.copyOfRange(parts,i,parts.length);tail[0]=tail[0].toLowerCase(Locale.ROOT);return String.join("/",tail);
   }
   if(Set.of("dat","cfg").contains(ext))return leaf;
   return null;
 }
 static String match(String input,List<String> targets)throws IOException{
   String path=input.toLowerCase(Locale.ROOT),leaf=path.substring(path.lastIndexOf('/')+1);
   List<String> exact=new ArrayList<>(),suffix=new ArrayList<>(),base=new ArrayList<>();int best=0;
   for(String t:targets){String lo=t.toLowerCase(Locale.ROOT),l=lo.substring(lo.lastIndexOf('/')+1);if(!l.equals(leaf))continue;base.add(t);
     if(path.equals(lo)){exact.add(t);continue;}
     String[] a=path.split("/"),b=lo.split("/");int score=0;while(score<a.length&&score<b.length&&a[a.length-1-score].equals(b[b.length-1-score]))score++;
     if(score>best){best=score;suffix.clear();suffix.add(t);}else if(score==best)suffix.add(t);
   }
   if(exact.size()==1)return exact.get(0);if(exact.size()>1)throw new IOException("Неоднозначный путь: "+input);
   if(best>1&&suffix.size()==1)return suffix.get(0);if(base.size()==1)return base.get(0);
   if(base.size()>1)throw new IOException("Несколько ресурсов с именем "+leaf);return null;
 }
 static boolean isImg(String n){return ModEngine.extension(n).equals("img");}
 static boolean requiresApk(String name,boolean direct){return direct||isImg(name);}
 static void withoutLoader(List<RecursiveArchives.Item> items,boolean direct,Result result){for(var x:items){if(docs(x))continue;if(forbidden(x.path)||CleoManager.TYPES.contains(ModEngine.extension(x.leaf()))||ModEngine.extension(x.leaf()).equals("lua"))result.skip(x.path+" · нужен соответствующий загрузчик или ручная установка");else if(requiresApk(x.leaf(),direct))result.apk.add(x);else result.skip(x.path+" · Mod Loader недоступен");}}
 static final class Result{
   final List<String> lines=new ArrayList<>();final List<RecursiveArchives.Item> apk=new ArrayList<>();
   final List<InstallHistory.Item> installed=new ArrayList<>();
   int active,skipped;
   void ok(String s){active++;line("✓ "+s);}
   void skip(String s){skipped++;line("✕ "+s);}
   void line(String s){if(lines.size()<3000)lines.add(s);}
   String report(){return "Установлено компонентов: "+active+"\nПропущено/ошибок: "+skipped+"\n\n"+String.join("\n",lines);}
 }
 static void installLoader(ModEngine engine,Path storage,String title,List<RecursiveArchives.Item> items,boolean direct,Result result)throws IOException{
   installLoader(engine,storage,title,items,direct,result,null);
 }
 static void installLoader(ModEngine engine,Path storage,String title,List<RecursiveArchives.Item> items,boolean direct,Result result,ConflictGuard.Resolver resolver)throws IOException{
   if(engine.aml!=null){installAml(engine,storage,title,items,direct,result,resolver);return;}
   List<RecursiveArchives.Item> scripts=new ArrayList<>(),apkPending=new ArrayList<>();
   Path stage=Files.createTempDirectory(engine.staging,"auto-");ModEngine.Plan plan=new ModEngine.Plan(stage,ModEngine.cleanName(title));
   Set<String> seen=new HashSet<>();
   try{
     for(RecursiveArchives.Item x:items){
       String name=x.leaf(),ext=ModEngine.extension(name);
       if(docs(x)){continue;}
       if(forbidden(x.path)){result.skip(x.path+" · исполняемый или системный файл, только ручная установка");continue;}
       if(CleoManager.TYPES.contains(ext)||ext.equals("lua")){scripts.add(x);continue;}
       if(requiresApk(name,direct)){apkPending.add(x);continue;}
       String path=loaderPath(x.path);if(path==null){result.skip(x.path+" · нет поддерживаемого пути Mod Loader; APK не затрагивается");continue;}
       if(!seen.add(path.toLowerCase(Locale.ROOT))){result.skip(x.path+" · конфликт внутри пакета: "+path);continue;}
       try{if(x.file.length()==0)throw new IOException("пустой файл");ModBackup.validateFile(path);
         if(ImgEditor.supported(name))ImgEditor.validate(x.file,name);
         Path target=stage.resolve(path);Files.createDirectories(target.getParent());Files.copy(x.file.toPath(),target);plan.files.add(path);
       }catch(Exception e){result.skip(x.path+" · "+e.getMessage());}
     }
     if(!plan.files.isEmpty()){
       engine.findConflicts(plan);for(String conflict:plan.conflicts)result.line("! Совпадение в Mod Loader: "+conflict);
       AutoVersions.Outcome outcome=new AutoVersions(engine).install(title,plan,resolver);
       if(outcome.changed){result.installed.add(new InstallHistory.Item("mod",outcome.id));result.ok("Mod Loader / "+outcome.id+" ("+plan.files.size()+" файлов, включён)");}
       result.line("• "+outcome.note);
     }
     result.apk.addAll(apkPending);
     for(RecursiveArchives.Item x:scripts){String name=x.leaf(),ext=ModEngine.extension(name);
       if(CleoManager.TYPES.contains(ext)){
         try{CleoManager c=new CleoManager(engine.root);Path copy=CleoManager.existing(c.saved,name);
           if(copy!=null&&copy.getFileName().toString().equals(name)&&Arrays.equals(CleoManager.digest(copy),CleoManager.digest(x.file.toPath()))){int state=c.state(name);if(state==1){result.line("• CLEO уже установлен: "+name);continue;}if(state==0)c.enable(name);else throw new IOException("Скрипт изменён извне");}
           else try(InputStream in=new FileInputStream(x.file)){c.importFile(name,in);}result.installed.add(new InstallHistory.Item("cleo",name));result.ok("CLEO / "+name);}catch(Exception e){result.skip(name+" · "+e.getMessage());}continue;
       }
       if(ext.equals("lua")){
         try{LuaManager l=new LuaManager(storage,engine.root);Path copy=CleoManager.existing(l.saved,name);
           if(copy!=null&&copy.getFileName().toString().equals(name)&&Arrays.equals(CleoManager.digest(copy),CleoManager.digest(x.file.toPath()))){int state=l.state(name);if(state==1){result.line("• Lua уже установлен: "+name);continue;}if(state==0)l.enable(name);else throw new IOException("Скрипт изменён извне");}
           else try(InputStream in=new FileInputStream(x.file)){l.add(name,in);}result.installed.add(new InstallHistory.Item("lua",name));result.ok("Lua / "+name);}catch(Exception e){result.skip(name+" · "+e.getMessage());}continue;
       }
     }
   }finally{ModEngine.deleteTree(stage);}
 }
 static void installAml(ModEngine e,Path storage,String title,List<RecursiveArchives.Item> items,boolean direct,Result result,ConflictGuard.Resolver resolver)throws IOException{
   Path stage=Files.createTempDirectory(e.staging,"aml-auto-");ModEngine.Plan p=new ModEngine.Plan(stage,ModEngine.cleanName(title));
   List<RecursiveArchives.Item> apkPending=new ArrayList<>(),lua=new ArrayList<>(),flatModels=new ArrayList<>();Set<String> seen=new HashSet<>();
   try{
     for(RecursiveArchives.Item x:items){
       String leaf=x.leaf(),ext=ModEngine.extension(leaf);
       if(ModEngine.docs(x.path)||DOCS.contains(ext))continue;
       if(ext.equals("lua")){lua.add(x);continue;}
       if(AmlRoutes.rejected(leaf)){result.skip(x.path+" · системный/неподдерживаемый файл");continue;}
       try{
         String rel=AmlRoutes.route(x.path);
         if(rel!=null&&(!direct||rel.startsWith("cleo/")||rel.startsWith("configs/")||ext.equals("so"))){
           addAml(p,seen,rel,x.file.toPath());result.line("→ "+rel);continue;
         }
         if(!direct&&ImgEditor.supported(leaf)){flatModels.add(x);continue;}
         if(!direct&&isImg(leaf)){
           String img="files/models/"+leaf;
           if(Files.isRegularFile(AmlRoutes.destination(e.aml.g,img),LinkOption.NOFOLLOW_LINKS)){addAml(p,seen,img,x.file.toPath());result.line("→ "+img);continue;}
         }
         if(!forbidden(x.path)&&(isImg(leaf)||ImgEditor.supported(leaf)||direct&&ModEngine.SAFE.contains(ext))){apkPending.add(x);continue;}
         result.skip(x.path+" · нет подтверждённого пути для GTA 2.10 AML");
       }catch(Exception ex){result.skip(x.path+" · "+ex.getMessage());}
     }
     // Patch existing external IMG only when a resource has a unique exact target.
     if(!flatModels.isEmpty())routeExternalImg(e,p,seen,flatModels,apkPending,result);
     if(!p.files.isEmpty()){
       AutoVersions.Outcome o=new AutoVersions(e).install(title,p,resolver);
       if(o.changed){result.installed.add(new InstallHistory.Item("mod",o.id));result.ok("AML / "+o.id+" ("+p.files.size()+" файлов, включён)");}
       result.line("• "+o.note);
     }
     result.apk.addAll(apkPending);
     for(RecursiveArchives.Item x:lua)try{
       LuaManager l=new LuaManager(storage,e.root);String n=x.leaf();Path copy=CleoManager.existing(l.saved,n);
       if(copy!=null&&Arrays.equals(CleoManager.digest(copy),CleoManager.digest(x.file.toPath()))){int st=l.state(n);if(st==1){result.line("• Lua уже установлен: "+n);continue;}if(st==0)l.enable(n);else throw new IOException("Изменён извне");}
       else try(InputStream in=new FileInputStream(x.file)){l.add(n,in);}
       result.installed.add(new InstallHistory.Item("lua",n));result.ok("Lua / "+n);
     }catch(Exception ex){result.skip(x.path+" · "+ex.getMessage());}
   }finally{ModEngine.deleteTree(stage);}
 }
 static void addAml(ModEngine.Plan plan,Set<String> seen,String rel,Path src)throws IOException{
   AmlRoutes.validateContent(rel,src);String key=rel.toLowerCase(Locale.ROOT);
   if(!seen.add(key))throw new IOException("Повтор целевого пути: "+rel);
   Path dst=plan.dir.resolve(rel);Files.createDirectories(dst.getParent());
   try{Files.copy(src,dst);plan.files.add(rel);}catch(IOException ex){seen.remove(key);Files.deleteIfExists(dst);throw ex;}
 }
 static void routeExternalImg(ModEngine e,ModEngine.Plan p,Set<String> seen,List<RecursiveArchives.Item> models,List<RecursiveArchives.Item> fallback,Result result)throws IOException{
   Path root=e.aml.g.files.resolve("models");Map<String,Map<String,File>> changes=new LinkedHashMap<>();Map<String,Path> imgs=new LinkedHashMap<>();Map<String,List<String>> targets=new HashMap<>();
   if(GamePaths.directory(root))try(var walk=Files.walk(root)){for(Path file:(Iterable<Path>)walk::iterator){
     if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||ImgArchiveEditor.historyPath(root.relativize(file))||!isImg(file.toString())||imgs.size()>=64)continue;
     String rel="files/models/"+root.relativize(file).toString().replace('\\','/');
     if(seen.contains(rel.toLowerCase(Locale.ROOT)))continue;
     try{List<String> entries=ImgEditor.list(file.toFile());imgs.put(rel,file);for(String name:entries)targets.computeIfAbsent(name.toLowerCase(Locale.ROOT),k->new ArrayList<>()).add(rel+"/"+name);}catch(IOException ignored){}
   }}
   for(var x:models)try{
     String name=match(x.path,targets.getOrDefault(x.leaf().toLowerCase(Locale.ROOT),List.of()));
     if(name==null){fallback.add(x);continue;}int slash=name.lastIndexOf('/');String img=name.substring(0,slash),inner=name.substring(slash+1);ImgEditor.validate(x.file,inner);
     if(changes.computeIfAbsent(img,k->new LinkedHashMap<>()).putIfAbsent(inner,x.file)!=null)throw new IOException("Повтор модели");
   }catch(IOException ex){result.skip(x.path+" · "+ex.getMessage());}
   for(var group:changes.entrySet()){
     Path temp=Files.createTempFile(e.staging,"aml-img-",".img");
     try{ImgEditor.rebuild(imgs.get(group.getKey()).toFile(),temp.toFile(),group.getValue(),s->{});addAml(p,seen,group.getKey(),temp);result.line("→ "+group.getKey()+" · "+group.getValue().size()+" замен");}
     catch(Exception ex){result.skip(group.getKey()+" · "+ex.getMessage());}finally{Files.deleteIfExists(temp);}
   }
 }

}
