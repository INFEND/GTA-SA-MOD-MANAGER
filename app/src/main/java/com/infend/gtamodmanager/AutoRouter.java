package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
/** Conservative, deterministic path routing. Unknown or ambiguous resources are reported, not guessed. */
final class AutoRouter {
 static final Set<String> ROOTS=Set.of("models","data","anim","audio","text","texdb","textures","movies","scripts");
 static final Set<String> FLAT=Set.of("dff","txd","col","ifp","ipl","ide","gxt","fxp","rrr");
 static final Set<String> DOCS=Set.of("md","pdf","jpg","jpeg","webp","gif","nfo","url");
 static boolean docs(RecursiveArchives.Item x){
   String n=x.path.toLowerCase(Locale.ROOT),leaf=x.leaf().toLowerCase(Locale.ROOT);
   if(LuaRoutes.context(n))return false;
   if(ModEngine.docs(n)||DOCS.contains(ModEngine.extension(leaf)))return true;
   if(("/"+n+"/").contains("/licenses/")||("/"+n+"/").contains("/documentation/"))return true;
   String full="/"+n;return !full.contains("/configs/")&&!full.contains("/files/")&&!full.contains("/xkiloader/")&&!full.contains("/texdb/")&&Set.of("checks.json","preview.png","screenshot.png","cover.png","thumbnail.png","thumb.png").contains(leaf);
 }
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
 static void withoutLoader(List<RecursiveArchives.Item> items,Result result){for(var x:items)if(!docs(x))result.skip(x.path+" · каталог игры или загрузчик недоступен");}
 static final class Result{
   final List<String> lines=new ArrayList<>();
   final List<InstallHistory.Item> installed=new ArrayList<>();
   int active,skipped,resources,ignored,externalFonts;
   void ok(String s){active++;line("✓ "+s);}
   void skip(String s){skipped++;line("✕ "+s);}
   void ignore(String s){ignored++;line("• Служебный файл, не устанавливается: "+s);}
   void line(String s){if(lines.size()<3000)lines.add(s);}
   String report(){return "Установлено компонентов: "+active+"\nПропущено/ошибок: "+skipped+(resources>0?"\nФайлов и записей IMG: "+resources:"")+(ignored>0?"\nСлужебных файлов: "+ignored:"")+(externalFonts>0?"\nВнешних ресурсов шрифтов (загрузка требует проверки): "+externalFonts:"")+"\n\n"+String.join("\n",lines);}
 }
 static void installLoader(ModEngine engine,Path storage,String title,List<RecursiveArchives.Item> items,Result result)throws IOException{
   installLoader(engine,storage,title,items,result,null);
 }
 static void installLoader(ModEngine engine,Path storage,String title,List<RecursiveArchives.Item> items,Result result,ConflictGuard.Resolver resolver)throws IOException{
   if(engine.aml!=null){installAml(engine,storage,title,items,result,resolver);return;}
   List<RecursiveArchives.Item> scripts=new ArrayList<>();
   Path stage=Files.createTempDirectory(engine.staging,"auto-");ModEngine.Plan plan=new ModEngine.Plan(stage,ModEngine.cleanName(title));
   Set<String> seen=new HashSet<>();
   try{
     for(RecursiveArchives.Item x:items){
       String name=x.leaf(),ext=ModEngine.extension(name);
       if(docs(x)){result.ignore(x.path);continue;}
       if(forbidden(x.path)){result.skip(x.path+" · исполняемый или системный файл, только ручная установка");continue;}
       if(CleoManager.TYPES.contains(ext)||ext.equals("lua")){scripts.add(x);continue;}
       if(isImg(name)){result.skip(x.path+" · открой отдельный IMG-редактор или извлеки DFF/TXD из IMG");continue;}
       String path=loaderPath(x.path);if(path==null){result.skip(x.path+" · нет поддерживаемого пути Mod Loader");continue;}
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
 static void installAml(ModEngine e,Path storage,String title,List<RecursiveArchives.Item> items,Result result,ConflictGuard.Resolver resolver)throws IOException{
   Path stage=Files.createTempDirectory(e.staging,"aml-auto-");ModEngine.Plan p=new ModEngine.Plan(stage,ModEngine.cleanName(title));
   List<RecursiveArchives.Item> flatModels=new ArrayList<>();Set<String> seen=new HashSet<>();
   try{
     AmlRoutes.Xki xki=AmlRoutes.Xki.none();
     try{xki=AmlRoutes.xki(e.aml.g);}catch(IOException ex){result.line("! XkiLoader: "+ex.getMessage());}
     result.line("• XkiLoader: "+xki.diagnostic);
     String folder=AmlRoutes.xkiFolder(title);boolean loaderImg=xki.img&&xki.group(folder);
     if(loaderImg)result.line("• XkiLoader: готовые IMG и потоковые ресурсы → "+xki.prefix+"/"+folder);
     else if(items.stream().anyMatch(x->ImgEditor.supported(x.leaf())||isImg(x.leaf())))result.line("• IMG-загрузчик недоступен/выключен; замены только в подтверждённых внешних IMG");
     items=AssetFormats.completeDbs(items,e.aml.g,result);
     items=FontRoutes.checkPairs(items,result);
     Map<String,ImgGroup> groups=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
     if(loaderImg&&xki.textures&&xki.group("textures"))items=ScopedTextures.prepare(items,stage.resolve(".texture-work"),title,result);
     List<RecursiveArchives.Item> unknown=new ArrayList<>();Set<String> textureDbs=new HashSet<>();
     java.util.regex.Pattern dbPattern=java.util.regex.Pattern.compile("([a-z0-9_]+)\\.(pvr|etc|dxt)\\.(dat|toc|tmb)");
     for(var item:items){var m=dbPattern.matcher(item.leaf().toLowerCase(Locale.ROOT));if(m.matches())textureDbs.add(m.group(1));}
     for(RecursiveArchives.Item x:items){
       String leaf=x.leaf(),ext=ModEngine.extension(leaf),low=leaf.toLowerCase(Locale.ROOT);
       if(ext.equals("dff"))low=ScopedTextures.modelName(x.path,low);
       if(docs(x)){result.ignore(x.path);continue;}
       try{
         if(!AmlRoutes.allowedSource(x.path)){result.skip(x.path+" · системный/неподдерживаемый путь или другая игра");continue;}
         if(ext.equals("lua")||LuaRoutes.context(x.path)){
           String target=LuaRoutes.route(x.path,e.aml.g);
           if(target==null)throw new IOException("Неподдерживаемый ресурс Lua-загрузчика");
           addAml(p,seen,target,x.file.toPath());result.line("→ "+target);continue;
         }
         String hint=AmlRoutes.imgHint(x.path);
         String rel=ext.equals("ifp")&&xki.anim&&xki.group("animations")&&AmlRoutes.ifpSource(x.path)?xki.prefix+"/animations/"+low:AmlRoutes.route(x.path,e.aml.g,false);
         if(rel!=null&&FontRoutes.target(rel)){
           addAml(p,seen,rel,x.file.toPath());
           result.line("→ "+rel+" · внешний ресурс игры (чтение зависит от оверлея сборки)");
           if(ext.equals("png")&&FontRoutes.atlas(rel)&&xki.textures&&xki.group("textures")){
             String mirror=xki.prefix+"/textures/"+low;addAml(p,seen,mirror,x.file.toPath());
             result.line("→ "+mirror+" · дополнительная подмена PNG через XkiLoader");
           }
           continue;
         }
         String extra=AmlRoutes.extraRoute(x.path,rel,xki,folder,x.file);
         if(extra!=null){addAml(p,seen,extra,x.file.toPath());result.line("→ "+extra);continue;}
         if(ext.equals("txt")&&hint==null&&textureDbs.contains(low.substring(0,low.length()-4))&&(rel==null||rel.startsWith("files/texdb/")))rel="files/texdb/"+low.substring(0,low.length()-4)+"/"+low;
         // ped.ifp is loaded specially, unlike the streaming animation blocks.
         boolean streamed=AssetFormats.stream(leaf,x.file,hint);
         boolean directSpecial=rel!=null&&(rel.startsWith("files/PanMods/")||rel.startsWith("files/f92plugins/")||rel.startsWith("configs/"));
         if(isImg(leaf)){
           // Keep complete supplied IMG byte-for-byte unless this package also
           // supplies entry replacements for it. No original game IMG needed.
           if(loaderImg){
             try{
               try(RandomAccessFile f=new RandomAccessFile(x.file,"r")){ImgEditor.loaderEntries(f);}
               String archive=imgName(leaf);ImgGroup group=groups.computeIfAbsent(archive,k->new ImgGroup());
               if(group.supplied!=null)throw new IOException("Повтор IMG внутри пакета: "+archive);
               group.supplied=x;continue;
             }catch(IOException ex){
               // An explicitly installed mobile IMG may contain non-Xki types.
               if(rel==null||!Files.isRegularFile(AmlRoutes.destination(e.aml.g,rel),LinkOption.NOFOLLOW_LINKS))throw ex;
             }
           }
           if(rel==null)rel=existingImg(e.aml.g,leaf);
           if(rel!=null&&Files.isRegularFile(AmlRoutes.destination(e.aml.g,rel),LinkOption.NOFOLLOW_LINKS)){addAml(p,seen,rel,x.file.toPath());result.line("→ "+rel);continue;}
           result.skip(x.path+" · IMG: нет активного загрузчика или существующего целевого архива");continue;
         }
         if(streamed&&!directSpecial){
           if(loaderImg){
             String archive=hint==null?"gmm-stream.img":imgName(hint);
             ImgEditor.validEntryName(low);ImgEditor.validateArchiveResource(x.file,low);
             ImgGroup group=groups.computeIfAbsent(archive,k->new ImgGroup());
             File earlier=group.changes.putIfAbsent(low,x.file);
             if(earlier!=null){if(ConflictGuard.same(earlier.toPath(),x.file.toPath())){result.line("• Повтор одинаковой записи IMG: "+x.path);continue;}throw new IOException("Разные версии записи IMG: "+low);}
             group.paths.put(low,x.path);continue;
           }
           // Never turn an IMG filename into a directory, or install loose
           // DFF/TXD/COL under models merely because the ZIP says models/.
           if(hint==null&&rel!=null&&Files.isRegularFile(AmlRoutes.destination(e.aml.g,rel),LinkOption.NOFOLLOW_LINKS)){
             addAml(p,seen,rel,x.file.toPath());result.line("→ "+rel);continue;
           }
           if(ext.equals("ifp")&&xki.anim&&xki.group("animations")&&hint!=null&&rel!=null){
             addAml(p,seen,rel,x.file.toPath());result.line("→ "+rel);continue;
           }
           flatModels.add(x);continue;
         }
         // Texture-name replacement in XkiLoader, but honor explicit mobile
         // files/texdb or plugin configuration locations.
         String sourceLower="/"+x.path.toLowerCase(Locale.ROOT);int menu=sourceLower.indexOf("/xkiloader/menu/");
         if(ext.equals("png")&&menu>=0){
           if(!xki.img&&!xki.anim&&!xki.textures&&!xki.data)throw new IOException("Установи XkiLoader и проверь AssetsPath перед заменой его меню");
           String target=xki.prefix+sourceLower.substring(menu+"/xkiloader".length());
           addAml(p,seen,target,x.file.toPath());result.line("→ "+target+" · интерфейс XkiLoader");continue;
         }
         if(ext.equals("png")&&xki.textures&&xki.group("textures")&&(rel==null||rel.startsWith("files/textures/")&&!x.path.toLowerCase(Locale.ROOT).contains("files/textures/"))){
           if(Set.of("preview.png","screenshot.png","cover.png","readme.png","thumbnail.png","thumb.png").contains(low)&&rel==null)continue;
           if(AmlRoutes.pngName(low))rel=xki.prefix+"/textures/"+low;
         }
         // PC handling/IDE/data snippets must be merged by the loader, not
         // blindly substituted for a full mobile data file. Explicit mobile
         // files/data paths are still respected.
         if(xki.data&&xki.group(folder)&&hint==null&&AmlRoutes.XKI_DATA.contains(low)&&(rel==null||rel.startsWith("files/data/"))&&!("/"+x.path.toLowerCase(Locale.ROOT)).contains("/files/data/"))rel=xki.prefix+"/"+folder+"/data/"+low;
         if(rel!=null){
           // Without a loader, PC data/map snippets are not complete mobile files.
           boolean mobile=("/"+x.path.toLowerCase(Locale.ROOT)).contains("/files/");
           if((rel.startsWith("files/data/")||rel.startsWith("files/textures/")||rel.startsWith("files/audio/"))&&!mobile&&!Files.isRegularFile(AmlRoutes.destination(e.aml.g,rel),LinkOption.NOFOLLOW_LINKS)){
             unknown.add(x);continue;
           }
           addAml(p,seen,rel,x.file.toPath());result.line("→ "+rel);continue;
         }
         if(ImgEditor.supported(leaf)){flatModels.add(x);continue;}
         if(AmlRoutes.EXT.contains(ext)){unknown.add(x);continue;}
         result.skip(x.path+" · нет подтверждённого пути для GTA 2.10 AML");
       }catch(Exception ex){result.skip(x.path+" · "+ex.getMessage());}
     }
     // Keep generated archives separate by original IMG name; independent
     // packages do not overwrite each other's physical archives.
     for(var entry:groups.entrySet()){
       ImgGroup group=entry.getValue();String target=xki.prefix+"/"+folder+"/"+entry.getKey();
       Path temp=null;try{
         File source=group.supplied==null?null:group.supplied.file;
         if(!group.changes.isEmpty()){
           temp=Files.createTempFile(e.staging,"xki-img-",".img");ImgEditor.overlay(source,temp.toFile(),group.changes);source=temp.toFile();
         }
         if(source==null)continue;
         addAml(p,seen,target,source.toPath());result.line("→ "+target+(group.changes.isEmpty()?" · готовый IMG":" · "+group.changes.size()+" записей IMG"));
         for(String raw:group.paths.values())result.line("  ↳ "+raw);
       }catch(Exception ex){
         if(group.supplied!=null)result.skip(group.supplied.path+" · "+ex.getMessage());
         for(String raw:group.paths.values())result.skip(raw+" · "+ex.getMessage());
       }finally{if(temp!=null)Files.deleteIfExists(temp);}
     }
     if(!unknown.isEmpty())routeExistingLoose(e,p,seen,unknown,result);
     // Patch existing external IMG only when a resource has a unique exact target.
     if(!flatModels.isEmpty())routeExternalImg(e,p,seen,flatModels,result);
     ModEngine.deleteTree(stage.resolve(".texture-work"));
     if(!p.files.isEmpty()){
       AutoVersions.Outcome o=new AutoVersions(e).install(title,p,resolver);
       if(o.changed){result.installed.add(new InstallHistory.Item("mod",o.id));int count=0;
         for(String rel:p.files){if(AmlRoutes.xkiImgPath(rel))try(RandomAccessFile r=new RandomAccessFile(e.mods.resolve(o.id).resolve(rel).toFile(),"r")){count+=ImgImport.table(r).size();}catch(IOException ignored){count++;}else count++;}
         result.resources+=count;result.externalFonts+=(int)p.files.stream().filter(FontRoutes::target).count();result.ok("AML / "+o.id+" ("+p.files.size()+" файлов, "+count+" ресурсов, включён)");}
       result.line("• "+o.note);
     }

   }finally{ModEngine.deleteTree(stage);}
 }
 static final class ImgGroup{
   RecursiveArchives.Item supplied;
   final Map<String,File> changes=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
   final Map<String,String> paths=new LinkedHashMap<>();
 }
 static String imgName(String name)throws IOException{
   String value=name.toLowerCase(Locale.ROOT);
   if(!value.matches("[a-z0-9_+.-]+\\.img")||AmlRoutes.rejected(value))throw new IOException("Недопустимое имя IMG: "+name);
   return value;
 }
 static String existingImg(GamePaths g,String leaf)throws IOException{
   List<String> candidates=new ArrayList<>();for(String folder:List.of("models","anim","texdb")){
     Path base=g.files.resolve(folder);if(!GamePaths.directory(base))continue;
     try(var walk=Files.walk(base)){for(Path file:(Iterable<Path>)walk::iterator){
       if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||ImgArchiveEditor.historyPath(base.relativize(file))||!file.getFileName().toString().equalsIgnoreCase(leaf))continue;
       candidates.add("files/"+folder+"/"+base.relativize(file).toString().replace('\\','/'));
     }}
   }return match(leaf,candidates);
 }
 static void routeExistingLoose(ModEngine e,ModEngine.Plan p,Set<String> seen,List<RecursiveArchives.Item> items,Result result)throws IOException{
   Set<String> want=new HashSet<>();for(var item:items)want.add(item.leaf().toLowerCase(Locale.ROOT));
   Map<String,List<String>> candidates=new HashMap<>();
   for(String folder:List.of("data","models","anim","texdb","text","textures","audio","PanMods")){
     Path base=e.aml.g.files.resolve(folder);if(!GamePaths.directory(base))continue;
     try(var walk=Files.walk(base)){for(Path file:(Iterable<Path>)walk::iterator){
       if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||ImgArchiveEditor.historyPath(base.relativize(file)))continue;
       String leaf=file.getFileName().toString().toLowerCase(Locale.ROOT);
       if(want.contains(leaf))candidates.computeIfAbsent(leaf,k->new ArrayList<>()).add("files/"+folder+"/"+base.relativize(file).toString().replace('\\','/'));
     }}
   }
   for(var item:items)try{
     String rel=match(item.path,candidates.getOrDefault(item.leaf().toLowerCase(Locale.ROOT),List.of()));
     if(rel==null)throw new IOException("нет подтверждённого внешнего пути");
     addAml(p,seen,rel,item.file.toPath());result.line("→ "+rel);
   }catch(IOException ex){result.skip(item.path+" · "+ex.getMessage());}
 }
 static void addAml(ModEngine.Plan plan,Set<String> seen,String rel,Path src)throws IOException{
   AmlRoutes.validateContent(rel,src);String key=rel.toLowerCase(Locale.ROOT);
   if(!seen.add(key)){
     Path previous=plan.dir.resolve(rel);if(Files.isRegularFile(previous)&&ConflictGuard.same(previous,src))return;
     throw new IOException("Разные файлы для одного ресурса: "+rel);
   }
   Path dst=plan.dir.resolve(rel);Files.createDirectories(dst.getParent());
   try{Files.copy(src,dst);plan.files.add(rel);}catch(IOException ex){seen.remove(key);Files.deleteIfExists(dst);throw ex;}
 }
 static void routeExternalImg(ModEngine e,ModEngine.Plan p,Set<String> seen,List<RecursiveArchives.Item> models,Result result)throws IOException{
   Map<String,Map<String,File>> changes=new LinkedHashMap<>();Map<String,Path> imgs=new LinkedHashMap<>();Map<String,List<String>> targets=new HashMap<>();
   for(String folder:List.of("models","anim","texdb")){Path root=e.aml.g.files.resolve(folder);
   if(GamePaths.directory(root))try(var walk=Files.walk(root)){for(Path file:(Iterable<Path>)walk::iterator){
     if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||ImgArchiveEditor.historyPath(root.relativize(file))||!isImg(file.toString())||imgs.size()>=64)continue;
     String rel="files/"+folder+"/"+root.relativize(file).toString().replace('\\','/');
     if(seen.contains(rel.toLowerCase(Locale.ROOT)))continue;
     try{List<String> entries=ImgEditor.list(file.toFile());imgs.put(rel,file);for(String name:entries)targets.computeIfAbsent(name.toLowerCase(Locale.ROOT),k->new ArrayList<>()).add(rel+"/"+name);}catch(IOException ignored){}
   }}}
   for(var x:models)try{
     List<String> candidates=targets.getOrDefault(ScopedTextures.modelName(x.path,x.leaf().toLowerCase(Locale.ROOT)),List.of());
     if(AmlRoutes.imgHint(x.path)!=null){
       // PC packages often label the source as "(gta3.img)"; mobile may store
       // the same named animation in anim.img. Prefer a real named match,
       // otherwise require a unique matching entry across both actual folders.
       List<String> hinted=new ArrayList<>();
       String hint=AmlRoutes.imgHint(x.path);
       for(String candidate:candidates){String img=candidate.substring(0,candidate.lastIndexOf('/'));String basename=img.substring(img.lastIndexOf('/')+1).toLowerCase(Locale.ROOT);
         if(basename.equals(hint))hinted.add(candidate);}
       if(!hinted.isEmpty())candidates=hinted;
     }
     String name=match(x.path,candidates);
     if(name==null){result.skip(x.path+" · нет совпадения в доступных внешних IMG; проверь XkiLoader/AssetsPath или фактический IMG");continue;}int slash=name.lastIndexOf('/');String img=name.substring(0,slash),inner=name.substring(slash+1);ImgEditor.validateArchiveResource(x.file,inner);
     File previous=changes.computeIfAbsent(img,k->new LinkedHashMap<>()).putIfAbsent(inner,x.file);if(previous!=null&&!ConflictGuard.same(previous.toPath(),x.file.toPath()))throw new IOException("Разные версии записи IMG: "+inner);
   }catch(IOException ex){result.skip(x.path+" · "+ex.getMessage());}
   for(var group:changes.entrySet()){
     Path temp=Files.createTempFile(e.staging,"aml-img-",".img");
     try{ImgEditor.rebuild(imgs.get(group.getKey()).toFile(),temp.toFile(),group.getValue(),s->{});addAml(p,seen,group.getKey(),temp);result.line("→ "+group.getKey()+" · "+group.getValue().size()+" замен");}
     catch(Exception ex){result.skip(group.getKey()+" · "+ex.getMessage());}finally{Files.deleteIfExists(temp);}
   }
 }

}
