package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Package paths are explicit relative targets, never the old modloader layout. */
final class AmlRoutes {
 static final Set<String> FOLDERS=Set.of("models","data","anim","audio","text","texdb","textures","movies","scripts","panmods","f92plugins");
 static final Set<String> EXT=Set.of("dff","txd","png","col","ifp","ipl","ide","cfg","dat","gxt","fxp","rrr","ini","txt","wav","mp3","toc","tmb","bin","img","xml","json","dds","ogg","fxt","pak","db","idx","ttf","otf","met");
 static final Set<String> BLOCK=Set.of("androidmanifest.xml","resources.arsc","main.scm","script.img","modloader.ini","modloadercore.ini","plugins.ini","libgame.so","libgtasa.so","libaml.so","libmodloader.so","libcleo.so","libcleo64.so","libshadowhook.so","libfastman92limitadjuster.so","libmonetloader.so","gamesave.mls","gta_sa.set","gtasatelem.set","cinfo.bin");
 static String canonFolder(String n){return n.equalsIgnoreCase("panmods")?"PanMods":n.toLowerCase(Locale.ROOT);}
 static boolean nativeName(String leaf){return !leaf.contains("/")&&leaf.toLowerCase(Locale.ROOT).matches("lib[a-z0-9_.+-]+\\.so")&&ModBackup.nativeFile(leaf)&&!BLOCK.contains(leaf.toLowerCase(Locale.ROOT))&&!leaf.toLowerCase(Locale.ROOT).contains("limitadjuster");}
 static boolean rejected(String leaf){String n=leaf.toLowerCase(Locale.ROOT);return BLOCK.contains(n)||n.matches("gtasasf[0-9]+\\.b")||Set.of("obb","apk","dex","dll","asi","exe","sh","bat","cmd","jar","scm","jks","p12","pem","luac","py","js").contains(ModEngine.extension(n));}
 // XkiLoader 1.5 scans IFP files below General/AssetsPath and registers by name.
 // Persist the selected root in the target key; rollback must not follow a changed INI.
 static final String XKI_ANIM="xkiloader/animations/";
 static boolean ifpSource(String raw)throws IOException{
   String n=ModEngine.safePath(raw).toLowerCase(Locale.ROOT);
   if(!ModEngine.extension(n).equals("ifp")||n.contains("android_unprotected/obb/")||n.contains("android/obb/")||n.startsWith("obb/"))return false;
   String[] parts=n.split("/");
   for(int i=0;i<parts.length-1;i++)if(parts[i].startsWith("com.rockstargames.")&&!parts[i].equals(GamePaths.PKG))return false;
   return parts[parts.length-1].matches("[a-z0-9_+.-]+\\.ifp");
 }
 static final String XKI_TEXTURES="xkiloader/textures/";
 static final Set<String> XKI_ROOTS=Set.of("xkiloader","xkiloader-shared","xkiloader-files");
 static final class Xki {
   final boolean anim,img,textures,data,fx,text,audio;
   final String prefix,diagnostic;
   final Map<String,String> groups;
   Xki(boolean a,boolean i,boolean t,boolean d,boolean f,boolean tx,boolean au,Map<String,String> g,String p,String detail){anim=a;img=i;textures=t;data=d;fx=f;text=tx;audio=au;groups=g;prefix=p;diagnostic=detail;}
   static Xki none(){return none("не обнаружен");}
   static Xki none(String reason){return new Xki(false,false,false,false,false,false,false,Map.of(),"xkiloader",reason);}
   boolean group(String name){return enabled(groups.get(name.toLowerCase(Locale.ROOT)));}
 }
 static boolean enabled(String value){return value==null||Set.of("1","true","yes","on").contains(value.toLowerCase(Locale.ROOT));}
 static String iniValue(String v){v=v.trim();int i=v.indexOf(" ;");int j=v.indexOf(" #");if(i>=0)v=v.substring(0,i);if(j>=0&&j<v.length())v=v.substring(0,j);v=v.trim();if(v.length()>1&&((v.startsWith("\"")&&v.endsWith("\""))||(v.startsWith("'")&&v.endsWith("'"))))v=v.substring(1,v.length()-1).trim();return v;}
 static String normalizedAssets(String value){
   if(value==null)return "";
   value=iniValue(value);
   while(value.endsWith("/"))value=value.substring(0,value.length()-1);
   for(String alias:List.of("/sdcard/","/storage/self/primary/","/mnt/sdcard/"))if(value.startsWith(alias))return "/storage/emulated/0/"+value.substring(alias.length());
   return value;
 }
 static Path xkiRoot(GamePaths g,String prefix){
   if(prefix.equals("xkiloader-shared"))return g.storage.resolve("xkiloader");
   if(prefix.equals("xkiloader-files"))return g.files.resolve("xkiloader");
   return g.root.resolve("xkiloader");
 }
 static String xkiPrefix(GamePaths g,String assets){
   String n=normalizedAssets(assets);
   for(String prefix:XKI_ROOTS){
     Path root=xkiRoot(g,prefix);String abs=root.toString(),android="/storage/emulated/0/"+g.storage.relativize(root).toString().replace('\\','/');
     if(n.equalsIgnoreCase(abs)||n.equalsIgnoreCase(android))return prefix;
   }return null;
 }
 static Xki xki(GamePaths g)throws IOException{
   Path plugin=null;
   for(String name:List.of("libXkiLoader64.so","libXkiLoader.so")){
     Path candidate=destination(g,"mods/"+name);if(Files.isRegularFile(candidate,LinkOption.NOFOLLOW_LINKS)){plugin=candidate;break;}
   }
   if(plugin==null&&GamePaths.directory(g.mods))try(var files=Files.list(g.mods)){
     List<Path> found=files.filter(f->Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS)&&f.getFileName().toString().toLowerCase(Locale.ROOT).matches("lib[a-z0-9_.+-]*xkiloader[a-z0-9_.+-]*\\.so")).limit(3).collect(java.util.stream.Collectors.toList());
     if(found.size()==1)plugin=found.get(0);else if(found.size()>1)return Xki.none("найдено несколько библиотек XkiLoader");
   }
   if(plugin==null)return Xki.none("не найден libXkiLoader*.so в "+g.mods);
   NativeImport.validate(plugin);
   Path config=destination(g,"configs/XkiiGnss.xkiloader.ini");
   if(!Files.isRegularFile(config,LinkOption.NOFOLLOW_LINKS)&&GamePaths.directory(g.configs))try(var files=Files.list(g.configs)){
     List<Path> found=files.filter(f->Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS)&&f.getFileName().toString().toLowerCase(Locale.ROOT).matches("(?:.*\\.)?xkiloader\\.ini")).limit(3).collect(java.util.stream.Collectors.toList());
     if(found.size()==1)config=found.get(0);else if(found.size()>1)return Xki.none("найдено несколько конфигов XkiLoader");
   }
   if(!Files.isRegularFile(config,LinkOption.NOFOLLOW_LINKS)||Files.size(config)>256*1024)return Xki.none("найден "+plugin.getFileName()+", но нет читаемого XkiiGnss.xkiloader.ini");
   String section="",assets=null,textures=null,on=null;Map<String,String> groups=new HashMap<>();
   for(String line:Files.readAllLines(config,java.nio.charset.StandardCharsets.UTF_8)){
     line=line.replace("\uFEFF","").trim();
     if(line.isEmpty()||line.startsWith(";")||line.startsWith("#"))continue;
     if(line.startsWith("[")&&line.endsWith("]")){section=line.substring(1,line.length()-1).trim();continue;}
     int split=line.indexOf('=');if(split<0)continue;
     String key=line.substring(0,split).trim(),value=iniValue(line.substring(split+1));
     if(section.equalsIgnoreCase("Mods"))groups.put(key.toLowerCase(Locale.ROOT),value);
     if(!section.equalsIgnoreCase("General"))continue;
     if(key.equalsIgnoreCase("AssetsPath"))assets=value;
     else if(key.equalsIgnoreCase("TexturePath"))textures=value;
     else if(key.equalsIgnoreCase("Enable"))on=value;
   }
   if(!enabled(on))return Xki.none("загрузчик отключён: General/Enable="+on);
   if(assets==null&&hasMarker(plugin,"/sdcard/xkiloader"))assets="/sdcard/xkiloader";
   String prefix=xkiPrefix(g,assets);
   if(prefix==null)return Xki.none("неподдерживаемый AssetsPath: "+assets+"; проверь "+config.getFileName());
   // Check ancestors, but the explicit configured folder may be created during deployment.
   Path root=destination(g,prefix+"/animations/ped.ifp").getParent().getParent();
   if(Files.exists(root,LinkOption.NOFOLLOW_LINKS)&&!GamePaths.directory(root))return Xki.none("AssetsPath не является доступной папкой: "+root);
   // The verified build scans AssetsPath recursively, including PNG. TexturePath
   // is not required by its RegisterPngFile handler (some INIs omit that key).
   boolean anim=hasMarker(plugin,"[anim] Registered IFP"),img=hasMarker(plugin,"RegisterImgArchive"),
      png=hasMarker(plugin,"RegisterPngFile"),data=hasMarker(plugin,"RegisterDataFile")&&hasMarker(plugin,"BuildAndMountMergedFiles");
   boolean fx=hasMarker(plugin,"RegisterFxFile")&&hasMarker(plugin,"BuildAndMountEffectsFxp"),text=hasMarker(plugin,"RegisterTextFile"),audio=hasMarker(plugin,"RegisterAudioFile");
   String detail=plugin.getFileName()+" · "+config.getFileName()+" · AssetsPath="+root+" · TexturePath="+(textures==null?"не задан":textures)+" · IMG="+img+", PNG="+png+", IFP="+anim+", DATA="+data+", FX="+fx+", TEXT="+text+", AUDIO="+audio;
   return new Xki(anim,img,png,data,fx,text,audio,groups,prefix,detail);
 }
 static boolean xkiAnimations(GamePaths g)throws IOException{Xki x=xki(g);return x.anim&&x.group("animations");}
 static boolean hasMarker(Path library,String value)throws IOException{
   byte[] marker=value.getBytes(java.nio.charset.StandardCharsets.US_ASCII),buf=new byte[65536];int matched=0;
   try(InputStream in=Files.newInputStream(library)){int n;while((n=in.read(buf))!=-1){for(int i=0;i<n;i++){
     if(buf[i]==marker[matched]){if(++matched==marker.length)return true;}else matched=buf[i]==marker[0]?1:0;
   }}}return false;
 }
 static boolean allowedSource(String raw)throws IOException{
   String n=ModEngine.safePath(raw).toLowerCase(Locale.ROOT);
   if(n.contains("android_unprotected/obb/")||n.contains("android/obb/")||n.startsWith("obb/"))return false;
   String[] parts=n.split("/");for(int i=0;i<parts.length-1;i++)if(parts[i].startsWith("com.rockstargames.")&&!parts[i].equals(GamePaths.PKG))return false;
   return !rejected(parts[parts.length-1]);
 }
 static String imgHint(String raw)throws IOException{
   String n=ModEngine.safePath(raw).toLowerCase(Locale.ROOT);int slash=n.lastIndexOf('/');if(slash<0)return null;
   java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?<![a-z0-9_.-])([a-z0-9_+.-]+\\.img)(?![a-z0-9_.-])").matcher(n.substring(0,slash));
   String hint=null;while(m.find())hint=m.group(1);return hint;
 }
 static boolean xkiImgPath(String rel){return xkiPath(rel)&&rel.substring(rel.indexOf('/')+1).matches("gmm_[0-9a-f]{24}/[a-z0-9_+.-]+\\.img");}
 static final Set<String> XKI_DATA=Set.of("handling.cfg","vehicles.ide","peds.ide","weapon.dat","carcols.dat","carmods.dat","object.dat","default.ide","default.dat","pedgrp.dat","cargrp.dat","melee.dat","clothes.dat","shopping.dat","timecyc.dat","timecycp.dat","pedstats.dat","surfinfo.dat","surface.dat","fonts.dat","water.dat","water1.dat","popcycle.dat","plants.dat","procobj.dat","furnitur.dat","colorcycle.dat","statdisp.dat","ar_stats.dat","gtasa_weapon_config.dat");
 static boolean xkiDataPath(String rel){String[] p=rel.split("/");return p.length==4&&XKI_ROOTS.contains(p[0])&&p[1].matches("gmm_[0-9a-f]{24}")&&p[2].equals("data")&&XKI_DATA.contains(p[3]);}
 static boolean xkiMapPath(String rel){String[] p=rel.split("/");return p.length>=5&&XKI_ROOTS.contains(p[0])&&p[1].matches("gmm_[0-9a-f]{24}")&&p[2].equals("data")&&p[3].equals("maps")&&Set.of("ide","ipl").contains(ModEngine.extension(rel));}
 static boolean xkiFxPath(String rel){String[] p=rel.split("/");return p.length==4&&XKI_ROOTS.contains(p[0])&&p[1].matches("gmm_[0-9a-f]{24}")&&p[2].equals("models")&&Set.of("effects.fxp","effects_pc.fxp").contains(p[3]);}
 static boolean xkiTextPath(String rel){String[] p=rel.split("/");return p.length>=4&&XKI_ROOTS.contains(p[0])&&p[1].matches("gmm_[0-9a-f]{24}")&&p[2].equals("text")&&Set.of("fxt","gxt").contains(ModEngine.extension(rel));}
 static boolean xkiAudioPath(String rel){String[] p=rel.split("/");return p.length>=5&&XKI_ROOTS.contains(p[0])&&p[1].matches("gmm_[0-9a-f]{24}")&&p[2].equals("audio")&&Set.of("sfx","streams","earshot").contains(p[3])&&Set.of("wav","ogg","mp3").contains(ModEngine.extension(rel));}
 static boolean xkiMenuPath(String rel){String[] p=rel.split("/");return p.length>=3&&p.length<=5&&XKI_ROOTS.contains(p[0])&&p[1].equals("menu")&&ModEngine.extension(rel).equals("png");}
 static boolean extraXki(String rel){return xkiMapPath(rel)||xkiFxPath(rel)||xkiTextPath(rel)||xkiAudioPath(rel);}
 static String extraRoute(String raw,String direct,Xki x,String group,File source)throws IOException{
   if(!x.group(group))return null;
   String leaf=source==null?"":raw.substring(raw.lastIndexOf('/')+1).toLowerCase(Locale.ROOT),ext=ModEngine.extension(raw);
   String n="/"+raw.toLowerCase(Locale.ROOT),base=x.prefix+"/"+group+"/";
   // Respect explicitly supplied mobile files/configs (not PC layout guesses).
   if(n.contains("/files/")&&!n.contains("/xkiloader/"))return null;
   if(x.fx&&Set.of("effects.fxp","effects_pc.fxp").contains(leaf))return base+"models/"+leaf;
   int maps=n.indexOf("/data/maps/");
   if(x.data&&maps>=0&&Set.of("ide","ipl").contains(ext)&&!(ext.equals("ipl")&&AssetFormats.binaryIpl(source)))return base+n.substring(maps+1);
   if(x.text&&n.contains("/xkiloader/")&&Set.of("fxt","gxt").contains(ext))return base+"text/"+leaf;
   if(x.audio&&Set.of("wav","ogg","mp3").contains(ext)){
     for(String dir:List.of("audio/sfx/","audio/streams/","audio/earshot/")){
       int at=n.indexOf("/"+dir);if(at>=0)return base+n.substring(at+1);
     }
     int ear=n.indexOf("/earshot/");if(ear>=0)return base+"audio/"+n.substring(ear+1);
   }
   return null;
 }
 static boolean xkiPath(String rel){int i=rel.indexOf('/');return i>0&&XKI_ROOTS.contains(rel.substring(0,i));}
 static boolean xkiAnimPath(String rel){return xkiPath(rel)&&rel.split("/").length==3&&rel.split("/")[1].equals("animations");}
 static boolean xkiTexturePath(String rel){return xkiPath(rel)&&rel.split("/").length==3&&rel.split("/")[1].equals("textures");}
 static boolean pngName(String leaf){return leaf.matches("[a-z0-9_+ .-]+\\.png")&&!leaf.startsWith(" ")&&!leaf.startsWith(".");}
 static String xkiFolder(String title){return "gmm_"+AutoVersions.hex(AutoVersions.sha().digest(title.toLowerCase(Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8))).substring(0,24);}
 static void requireXki(GamePaths g,Collection<String> paths)throws IOException{
   if(paths.stream().noneMatch(AmlRoutes::xkiPath))return;
   Xki x=xki(g);for(String rel:paths)if(xkiPath(rel)){
     String group=rel.split("/")[1];
     boolean good=xkiMenuPath(rel)?(x.img||x.anim||x.textures||x.data):xkiImgPath(rel)?x.img:(xkiDataPath(rel)||xkiMapPath(rel))?x.data:xkiFxPath(rel)?x.fx:xkiTextPath(rel)?x.text:xkiAudioPath(rel)?x.audio:xkiAnimPath(rel)?x.anim:xkiTexturePath(rel)&&x.textures;
     if(!rel.startsWith(x.prefix+"/")||!good||!x.group(group))throw new IOException("XkiLoader: поддержка/папка отключена или путь изменён: "+rel);
   }
 }
 static String route(String raw,GamePaths g,boolean xki)throws IOException{
   if(!ModEngine.extension(raw).equals("ifp"))return route(raw);
   if(!ifpSource(raw))return null;
   String n=ModEngine.safePath(raw),leaf=n.substring(n.lastIndexOf('/')+1).toLowerCase(Locale.ROOT);
   if(xki)return xki(g).prefix+"/animations/"+leaf;
   // Never create a speculative animation path when the loader is missing.
   if(leaf.equals("ped.ifp")&&Files.isRegularFile(destination(g,"files/anim/ped.ifp"),LinkOption.NOFOLLOW_LINKS))return "files/anim/ped.ifp";
   return null; // Remaining IFP files must match an existing external IMG entry.
 }
 static String route(String raw)throws IOException{
   String n=ModEngine.safePath(raw),leaf=n.substring(n.lastIndexOf('/')+1),ext=ModEngine.extension(leaf);if(rejected(leaf)||!allowedSource(n)||imgHint(n)!=null)return null;
   String[] p=n.split("/");String lower=n.toLowerCase(Locale.ROOT);
   if(lower.contains("android_unprotected/obb/")||lower.contains("android/obb/")||lower.startsWith("obb/"))return null;
   for(int i=0;i<p.length-1;i++)if(p[i].equalsIgnoreCase("com.rockstargames.gtasa")){p=Arrays.copyOfRange(p,i+1,p.length);break;}else if(p[i].toLowerCase(Locale.ROOT).startsWith("com.rockstargames."))return null;
   if(CleoManager.TYPES.contains(ext))return "cleo/"+CleoManager.name(leaf);
   if(ext.equals("so")){
     if(!nativeName(leaf))return null;
     for(String x:p)if(x.equalsIgnoreCase("f92plugins"))return "files/f92plugins/"+leaf;
     return "mods/"+leaf;
   }
   if(ext.equals("lua")||LuaRoutes.context(n))return null;
   String font=FontRoutes.route(n);if(font!=null)return font;
   if(FontRoutes.fontExt(ext))return null;
   if(leaf.equalsIgnoreCase("fastman92limitAdjuster_GTASA.ini")||leaf.equalsIgnoreCase("Adjustable.cfg"))return "files/"+leaf;
   String low=leaf.toLowerCase(Locale.ROOT);
   java.util.regex.Matcher db=AssetFormats.DB.matcher(low);
   if(db.matches())return "files/texdb/"+db.group(1)+"/"+low;
   for(int i=0;i<p.length-1;i++){
     String k=p[i].toLowerCase(Locale.ROOT);
     if(k.equals("configs")){if(!Set.of("ini","cfg","txt","json","xml","dat","bin","png").contains(ext))return null;return "configs/"+String.join("/",Arrays.copyOfRange(p,i+1,p.length));}
     if(FOLDERS.contains(k)&&EXT.contains(ext))return "files/"+canonFolder(p[i])+"/"+String.join("/",Arrays.copyOfRange(p,i+1,p.length));
   }
   if(ext.equals("gxt"))return "files/text/"+low;
   if(low.equals("effects.fxp")||low.equals("effects_pc.fxp"))return "files/models/"+low;
   if(Set.of("handling.cfg","vehicles.ide","peds.ide","weapon.dat","timecyc.dat","timecycp.dat","pedstats.dat","carcols.dat","carmods.dat","object.dat","surfinfo.dat","surface.dat","stream.ini","gta.dat","popcycle.dat","shopping.dat","animgrp.dat","default.ide","default.dat","water.dat","water1.dat","fonts.dat","melee.dat","clothes.dat","pedgrp.dat","cargrp.dat","furnitur.dat","procobj.dat","plants.dat","colorcycle.dat","statdisp.dat","ar_stats.dat","gtasa_weapon_config.dat").contains(leaf.toLowerCase(Locale.ROOT)))return "files/data/"+leaf.toLowerCase(Locale.ROOT);
   if(ext.equals("ini"))return "configs/"+leaf;
   // Flat DFF/TXD or IMG without an explicit folder require real target matching.
   return null;
 }
 static String validate(String rel)throws IOException{
   String n=ModEngine.safePath(rel);if(!n.equals(rel))throw new IOException("Небезопасный путь: "+rel);
   String[] p=n.split("/");if(p.length<2)throw new IOException("Нет целевого каталога AML: "+rel);
   String leaf=p[p.length-1],ext=ModEngine.extension(leaf);if(rejected(leaf))throw new IOException("Системный ресурс: "+rel);
   boolean ok=false;
   if(p[0].equals("mods"))ok=p.length==2&&nativeName(leaf);
   else if(p[0].equals("cleo"))ok=p.length==2&&CleoManager.TYPES.contains(ext);
   else if(p[0].equals("configs"))ok=Set.of("ini","cfg","txt","json","xml","dat","bin","png").contains(ext);
   else if(LuaRoutes.ROOTS.contains(p[0]))ok=LuaRoutes.RES.contains(ext);
   else if(XKI_ROOTS.contains(p[0]))ok=xkiImgPath(rel)||xkiDataPath(rel)||extraXki(rel)||xkiMenuPath(rel)||p.length==3&&((p[1].equals("animations")&&leaf.matches("[a-z0-9_+.-]+\\.ifp"))||(p[1].equals("textures")&&pngName(leaf)));
   else if(p[0].equals("files")){
     if(FontRoutes.target(rel))ok=true;
     else if(FontRoutes.fontExt(ext))ok=false;
     else if(p.length==2)ok=leaf.equalsIgnoreCase("fastman92limitAdjuster_GTASA.ini")||leaf.equalsIgnoreCase("Adjustable.cfg");
     else if(FOLDERS.contains(p[1].toLowerCase(Locale.ROOT)))ok=EXT.contains(ext)||p[1].equals("f92plugins")&&p.length==3&&nativeName(leaf);
   }
   if(!ok)throw new IOException("Неподдерживаемый путь AML: "+rel);return n;
 }
 static long maxFile(String rel){return ModEngine.extension(rel).equals("img")||AssetFormats.dbPart(rel.substring(rel.lastIndexOf('/')+1))?FileOperation.MAX_FILE:ModEngine.LIMIT;}
 static void validateContent(String rel,Path file)throws IOException{
   validate(rel);if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)<=0||Files.size(file)>maxFile(rel))throw new IOException("Недопустимый размер: "+rel);
   String ext=ModEngine.extension(rel);
   if(ext.equals("so"))NativeImport.validate(file);
   if(CleoManager.TYPES.contains(ext)&&rel.startsWith("cleo/")&&Files.size(file)>CleoManager.LIMIT)throw new IOException("Лимит CLEO 16 МБ");
   if(ext.equals("img")){try(RandomAccessFile f=new RandomAccessFile(file.toFile(),"r")){if(xkiImgPath(rel))ImgEditor.loaderEntries(f);else ImgImport.table(f);}}
   if(ImgEditor.supported(rel))ImgEditor.validate(file.toFile(),rel);
   if(ext.equals("png"))AssetFormats.png(file,rel);
   if(FontRoutes.target(rel))FontRoutes.validate(rel,file);
   if(LuaRoutes.managed(rel))LuaRoutes.validate(rel,file);

 }
 static Path destination(GamePaths g,String rel)throws IOException{
   validate(rel);String[] p=rel.split("/",2);Path base=p[0].equals("cleo")?g.cleo:LuaRoutes.ROOTS.contains(p[0])?LuaRoutes.root(g,p[0]):XKI_ROOTS.contains(p[0])?xkiRoot(g,p[0]):g.root.resolve(p[0]);
   if(!GamePaths.directory(g.root)||!GamePaths.directory(g.files))throw new IOException("Каталог GTA AML недоступен");
   // Validate every existing ancestor, including storage -> Android_unprotected -> root.
   Path start=g.storage, target=base.resolve(p[1]).normalize();
   if(!target.startsWith(start))throw new IOException("Выход из хранилища");
   Path at=start;for(Path x:start.relativize(target)){at=at.resolve(x);if(Files.isSymbolicLink(at))throw new IOException("Символическая ссылка: "+at);}
   // Resolve existing path spelling. Android shared storage can be case-insensitive, reject ambiguity.
   at=start;for(Path x:start.relativize(target)){
     String name=x.toString();Path candidate=at.resolve(name);
     if(Files.isDirectory(at,LinkOption.NOFOLLOW_LINKS)){
       List<Path> matches=new ArrayList<>();try(var list=Files.list(at)){for(Path entry:(Iterable<Path>)list::iterator)if(entry.getFileName().toString().equalsIgnoreCase(name))matches.add(entry);}
       if(matches.size()>1)throw new IOException("Неоднозначный регистр: "+candidate);if(matches.size()==1)candidate=matches.get(0);
     }
     if(Files.isSymbolicLink(candidate))throw new IOException("Символическая ссылка: "+candidate);at=candidate;
   }return at;
 }
}
