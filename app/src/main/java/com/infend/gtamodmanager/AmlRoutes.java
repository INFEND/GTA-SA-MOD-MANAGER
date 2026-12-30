package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Package paths are explicit relative targets, never the old modloader layout. */
final class AmlRoutes {
 static final Set<String> FOLDERS=Set.of("models","data","anim","audio","text","texdb","textures","movies","scripts","panmods","f92plugins");
 static final Set<String> EXT=Set.of("dff","txd","png","col","ifp","ipl","ide","cfg","dat","gxt","fxp","rrr","ini","txt","wav","mp3","toc","tmb","bin","img","xml","json","dds","ogg","fxt","pak","db","idx");
 static final Set<String> BLOCK=Set.of("androidmanifest.xml","resources.arsc","main.scm","script.img","modloader.ini","modloadercore.ini","plugins.ini","libgame.so","libgtasa.so","libaml.so","libmodloader.so","libcleo.so","libcleo64.so","libshadowhook.so","libfastman92limitadjuster.so","libmonetloader.so","gamesave.mls","gta_sa.set","gtasatelem.set","cinfo.bin");
 static String canonFolder(String n){return n.equalsIgnoreCase("panmods")?"PanMods":n.toLowerCase(Locale.ROOT);}
 static boolean nativeName(String leaf){return !leaf.contains("/")&&leaf.toLowerCase(Locale.ROOT).matches("lib[a-z0-9_.+-]+\\.so")&&ModBackup.nativeFile(leaf)&&!BLOCK.contains(leaf.toLowerCase(Locale.ROOT))&&!leaf.toLowerCase(Locale.ROOT).contains("limitadjuster");}
 static boolean rejected(String leaf){String n=leaf.toLowerCase(Locale.ROOT);return BLOCK.contains(n)||n.matches("gtasasf[0-9]+\\.b")||Set.of("obb","apk","dex","dll","asi","exe","sh","bat","cmd","jar","scm","jks","p12","pem","luac","py","js").contains(ModEngine.extension(n));}
 // XkiLoader 1.5 scans IFP files below General/AssetsPath and registers by name.
 // Only the user's verified AML-local root is supported; never silently guess another root.
 static final String XKI_ANIM="xkiloader/animations/";
 static boolean ifpSource(String raw)throws IOException{
   String n=ModEngine.safePath(raw).toLowerCase(Locale.ROOT);
   if(!ModEngine.extension(n).equals("ifp")||n.contains("android_unprotected/obb/")||n.contains("android/obb/")||n.startsWith("obb/"))return false;
   String[] parts=n.split("/");
   for(int i=0;i<parts.length-1;i++)if(parts[i].startsWith("com.rockstargames.")&&!parts[i].equals(GamePaths.PKG))return false;
   return parts[parts.length-1].matches("[a-z0-9_+.-]+\\.ifp");
 }
 static final String XKI_TEXTURES="xkiloader/textures/";
 static final class Xki {
   final boolean anim,img,textures,data;
   final Map<String,String> groups;
   Xki(boolean a,boolean i,boolean t,boolean d,Map<String,String> g){anim=a;img=i;textures=t;data=d;groups=g;}
   static Xki none(){return new Xki(false,false,false,false,Map.of());}
   boolean group(String name){String value=groups.get(name.toLowerCase(Locale.ROOT));return value==null||Set.of("1","true","yes","on").contains(value.toLowerCase(Locale.ROOT));}
 }
 static boolean enabled(String value){return value==null||Set.of("1","true","yes","on").contains(value.toLowerCase(Locale.ROOT));}
 static String normalizedAssets(String value){
   if(value==null)return "";
   while(value.endsWith("/"))value=value.substring(0,value.length()-1);
   if(value.startsWith("/sdcard/"))value="/storage/emulated/0/"+value.substring(8);
   return value;
 }
 static Xki xki(GamePaths g)throws IOException{
   Path plugin=destination(g,"mods/libXkiLoader64.so");
   if(!Files.isRegularFile(plugin,LinkOption.NOFOLLOW_LINKS)){
     plugin=destination(g,"mods/libXkiLoader.so");
     if(!Files.isRegularFile(plugin,LinkOption.NOFOLLOW_LINKS))return Xki.none();
   }
   NativeImport.validate(plugin);
   Path config=destination(g,"configs/XkiiGnss.xkiloader.ini");
   if(!Files.isRegularFile(config,LinkOption.NOFOLLOW_LINKS)||Files.size(config)>256*1024)return Xki.none();
   String section="",assets=null,textures=null,on=null;Map<String,String> groups=new HashMap<>();
   for(String line:Files.readAllLines(config,java.nio.charset.StandardCharsets.UTF_8)){
     line=line.replace("\uFEFF","").trim();
     if(line.isEmpty()||line.startsWith(";")||line.startsWith("#"))continue;
     if(line.startsWith("[")&&line.endsWith("]")){section=line.substring(1,line.length()-1).trim();continue;}
     int split=line.indexOf('=');if(split<0)continue;
     String key=line.substring(0,split).trim(),value=line.substring(split+1).trim();
     if(section.equalsIgnoreCase("Mods"))groups.put(key.toLowerCase(Locale.ROOT),value);
     if(!section.equalsIgnoreCase("General"))continue;
     if(key.equalsIgnoreCase("AssetsPath"))assets=value;
     else if(key.equalsIgnoreCase("TexturePath"))textures=value;
     else if(key.equalsIgnoreCase("Enable"))on=value;
   }
   String expected=g.root.resolve("xkiloader").toString();
   if(!enabled(on)||!normalizedAssets(assets).equals(expected)||!GamePaths.directory(destination(g,XKI_ANIM+"ped.ifp").getParent().getParent()))return Xki.none();
   // Detect real exported support in the supplied ARM64 build, not merely its filename.
   boolean anim=hasMarker(plugin,"[anim] Registered IFP"),img=hasMarker(plugin,"RegisterImgArchive"),
      png=hasMarker(plugin,"RegisterPngFile")&&normalizedAssets(textures).equals(expected);
   return new Xki(anim,img,png,hasMarker(plugin,"RegisterDataFile")&&hasMarker(plugin,"BuildAndMountMergedFiles"),groups);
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
 static boolean xkiImgPath(String rel){return rel.matches("xkiloader/gmm_[0-9a-f]{24}/[a-z0-9_+.-]+\\.img");}
 static final Set<String> XKI_DATA=Set.of("handling.cfg","vehicles.ide","peds.ide","weapon.dat","carcols.dat","carmods.dat","object.dat","default.ide","default.dat","pedgrp.dat","cargrp.dat","melee.dat","clothes.dat","shopping.dat","timecyc.dat","timecycp.dat","pedstats.dat","surfinfo.dat","surface.dat","fonts.dat","water.dat","water1.dat","popcycle.dat","plants.dat","procobj.dat","furnitur.dat","colorcycle.dat","statdisp.dat","ar_stats.dat","gtasa_weapon_config.dat");
 static boolean xkiDataPath(String rel){String[] p=rel.split("/");return p.length==4&&p[0].equals("xkiloader")&&p[1].matches("gmm_[0-9a-f]{24}")&&p[2].equals("data")&&XKI_DATA.contains(p[3]);}
 static boolean xkiPath(String rel){return rel.startsWith("xkiloader/");}
 static String xkiFolder(String title){return "gmm_"+AutoVersions.hex(AutoVersions.sha().digest(title.toLowerCase(Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8))).substring(0,24);}
 static void requireXki(GamePaths g,Collection<String> paths)throws IOException{
   if(paths.stream().noneMatch(AmlRoutes::xkiPath))return;
   Xki x=xki(g);for(String rel:paths)if(xkiPath(rel)){
     String group=rel.split("/")[1];
     boolean good=xkiImgPath(rel)?x.img:xkiDataPath(rel)?x.data:rel.startsWith(XKI_ANIM)?x.anim:rel.startsWith(XKI_TEXTURES)&&x.textures;
     if(!good||!x.group(group))throw new IOException("XkiLoader: поддержка/папка отключена или путь изменён: "+rel);
   }
 }
 static String route(String raw,GamePaths g,boolean xki)throws IOException{
   if(!ModEngine.extension(raw).equals("ifp"))return route(raw);
   if(!ifpSource(raw))return null;
   String n=ModEngine.safePath(raw),leaf=n.substring(n.lastIndexOf('/')+1).toLowerCase(Locale.ROOT);
   if(xki)return XKI_ANIM+leaf;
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
   if(ext.equals("lua"))return null;
   if(leaf.equalsIgnoreCase("fastman92limitAdjuster_GTASA.ini")||leaf.equalsIgnoreCase("Adjustable.cfg"))return "files/"+leaf;
   for(int i=0;i<p.length-1;i++){
     String k=p[i].toLowerCase(Locale.ROOT);
     if(k.equals("configs")){if(!Set.of("ini","cfg","txt","json","xml","dat","bin","png").contains(ext))return null;return "configs/"+String.join("/",Arrays.copyOfRange(p,i+1,p.length));}
     if(FOLDERS.contains(k)&&EXT.contains(ext))return "files/"+canonFolder(p[i])+"/"+String.join("/",Arrays.copyOfRange(p,i+1,p.length));
   }
   String low=leaf.toLowerCase(Locale.ROOT);
   java.util.regex.Matcher db=java.util.regex.Pattern.compile("([a-z0-9_]+)\\.(pvr|etc|dxt)\\.(dat|toc|tmb)").matcher(low);
   if(db.matches())return "files/texdb/"+db.group(1)+"/"+low;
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
   else if(p[0].equals("xkiloader"))ok=xkiImgPath(rel)||xkiDataPath(rel)||p.length==3&&((p[1].equals("animations")&&leaf.matches("[a-z0-9_+.-]+\\.ifp"))||(p[1].equals("textures")&&leaf.matches("[a-z0-9_+.-]+\\.png")));
   else if(p[0].equals("files")){
     if(p.length==2)ok=leaf.equalsIgnoreCase("fastman92limitAdjuster_GTASA.ini")||leaf.equalsIgnoreCase("Adjustable.cfg");
     else if(FOLDERS.contains(p[1].toLowerCase(Locale.ROOT)))ok=EXT.contains(ext)||p[1].equals("f92plugins")&&p.length==3&&nativeName(leaf);
   }
   if(!ok)throw new IOException("Неподдерживаемый путь AML: "+rel);return n;
 }
 static void validateContent(String rel,Path file)throws IOException{
   validate(rel);if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)<=0||Files.size(file)>(ModEngine.extension(rel).equals("img")?FileOperation.MAX_FILE:ModEngine.LIMIT))throw new IOException("Недопустимый размер: "+rel);
   String ext=ModEngine.extension(rel);
   if(ext.equals("so"))NativeImport.validate(file);
   if(CleoManager.TYPES.contains(ext)&&rel.startsWith("cleo/")&&Files.size(file)>CleoManager.LIMIT)throw new IOException("Лимит CLEO 16 МБ");
   if(ext.equals("img")){try(RandomAccessFile f=new RandomAccessFile(file.toFile(),"r")){if(xkiImgPath(rel))ImgEditor.loaderEntries(f);else ImgImport.table(f);}}
   if(ImgEditor.supported(rel))ImgEditor.validate(file.toFile(),rel);
   if(rel.startsWith(XKI_TEXTURES)){byte[] h;try(InputStream in=Files.newInputStream(file)){h=in.readNBytes(24);}
     if(h.length<24||!Arrays.equals(Arrays.copyOf(h,8),new byte[]{(byte)137,80,78,71,13,10,26,10})||!new String(h,12,4,java.nio.charset.StandardCharsets.US_ASCII).equals("IHDR"))throw new IOException("Некорректный PNG: "+rel);
     java.nio.ByteBuffer b=java.nio.ByteBuffer.wrap(h);if(b.getInt(16)<=0||b.getInt(20)<=0||b.getInt(16)>16384||b.getInt(20)>16384)throw new IOException("Недопустимые размеры PNG: "+rel);
   }
 }
 static Path destination(GamePaths g,String rel)throws IOException{
   validate(rel);String[] p=rel.split("/",2);Path base=p[0].equals("cleo")?g.cleo:g.root.resolve(p[0]);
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
