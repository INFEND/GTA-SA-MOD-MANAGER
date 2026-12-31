package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class XkiAutoInstallTest {
 static void loader(GamePaths g)throws IOException{
   String root=g.root.resolve("xkiloader").toString();
   IfpRoutingTest.loader(g,"1",root);
   Path lib=g.mods.resolve("libXkiLoader64.so");
   Files.write(lib,("RegisterImgArchive\0RegisterPngFile\0RegisterDataFile\0BuildAndMountMergedFiles\0").getBytes(StandardCharsets.US_ASCII),StandardOpenOption.APPEND);
   Files.write(g.configs.resolve("XkiiGnss.xkiloader.ini"),("TexturePath="+root+"\n").getBytes(StandardCharsets.UTF_8),StandardOpenOption.APPEND);
 }
 static byte[] rw(int type,int marker){
   byte[] b=new byte[32];ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).putInt(type).putInt(20).putInt(0).putInt(marker);return b;
 }
 static byte[] col(){
   byte[] b=new byte[32];ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).put("COL3".getBytes(StandardCharsets.US_ASCII)).putInt(24);return b;
 }
 static void pngChunk(DataOutputStream out,String type,byte[] data)throws IOException{
   byte[] name=type.getBytes(StandardCharsets.US_ASCII);java.util.zip.CRC32 crc=new java.util.zip.CRC32();crc.update(name);crc.update(data);
   out.writeInt(data.length);out.write(name);out.write(data);out.writeInt((int)crc.getValue());
 }
 static byte[] png(){return png(64);}
 static byte[] png(int width){
   try{
     ByteArrayOutputStream raw=new ByteArrayOutputStream(),pixels=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(raw);
     out.write(new byte[]{(byte)137,80,78,71,13,10,26,10});byte[] h=ByteBuffer.allocate(13).putInt(width).putInt(64).put((byte)8).put((byte)6).array();
     pngChunk(out,"IHDR",h);try(java.util.zip.DeflaterOutputStream zip=new java.util.zip.DeflaterOutputStream(pixels)){for(int i=0;i<64;i++)zip.write(new byte[width*4+1]);}
     pngChunk(out,"IDAT",pixels.toByteArray());pngChunk(out,"IEND",new byte[0]);return raw.toByteArray();
   }catch(IOException x){throw new AssertionError(x);}
 }

 static Path archive(GamePaths g,String title,String file){return g.root.resolve("xkiloader/"+AmlRoutes.xkiFolder(title)+"/"+file);}
 static Map<String,byte[]> entries(Path file)throws IOException{
   Map<String,byte[]> result=new LinkedHashMap<>();
   try(RandomAccessFile r=new RandomAccessFile(file.toFile(),"r")){for(ImgImport.Item x:ImgImport.table(r)){r.seek(x.offset);byte[] b=new byte[(int)x.size];r.readFully(b);result.put(x.name,b);}}
   return result;
 }
 static void bytes(byte[] expected,byte[] padded){assertNotNull(padded);assertArrayEquals(expected,Arrays.copyOf(padded,expected.length));}
 @Test public void mixedPackCreatesActualImgAndRoutesOtherMods()throws Exception{
   Path root=Files.createTempDirectory("xki-mixed");try{
     GamePaths g=IfpRoutingTest.setup(root);loader(g);
     AmlRoutes.Xki x=AmlRoutes.xki(g);assertTrue(x.img&&x.anim&&x.textures&&x.data);
     assertEquals("gta3.img",AmlRoutes.imgHint("PC/replace dff (gta3.img)/car.dff"));
     assertNull(AmlRoutes.route("models/gta3.img/car.dff"));
     byte[] original=ImgAndVisualTest.img((byte)1,(byte)2);
     Path originalImg=g.files.resolve("models/gta3.img");Files.write(originalImg,original);
     byte[] ready=IfpRoutingTest.img("old.dff",rw(16,8));
     Map<String,byte[]> pack=new LinkedHashMap<>();
     pack.put("models/gta3.img/car.dff",rw(16,2));
     pack.put("replace dff (gta3.img)/car.txd",rw(22,3));
     pack.put("replace dff (gta3.img)/box.col",col());
     pack.put("replace dff (gta3.img)/baseball.ifp",IfpRoutingTest.ifp(3));
     pack.put("player.img",ready);
     pack.put("replace (player.img)/new.dff",rw(16,9));
     pack.put("extra.img",IfpRoutingTest.img("extra.dff",rw(16,10)));
     pack.put("flat.dff",rw(16,5));pack.put("ped.ifp",IfpRoutingTest.ifp(7));
     pack.put("handling.cfg",new byte[]{1});pack.put("american.gxt",new byte[]{2});
     pack.put("plugin/configs/radar.ini",new byte[]{3});pack.put("cleo/sa/test.csi",new byte[]{4});
     pack.put("tex/gta3.pvr.dat",new byte[]{5});pack.put("gta3.pvr.toc",new byte[]{6});pack.put("gta3.txt",new byte[]{7});
     pack.put("hudwheel.png",png());
     ModEngine e=g.engine("2.10");String title="mixed.zip";AutoRouter.Result r=IfpRoutingTest.install(g,e,title,pack,null);
     assertEquals(r.report(),0,r.skipped);assertEquals(1,r.active);assertEquals(17,r.resources);
     Path gta3=archive(g,title,"gta3.img");Map<String,byte[]> stream=entries(gta3);
     assertEquals(Set.of("car.dff","car.txd","box.col","baseball.ifp"),stream.keySet());
     bytes(rw(16,2),stream.get("car.dff"));bytes(rw(22,3),stream.get("car.txd"));bytes(col(),stream.get("box.col"));bytes(IfpRoutingTest.ifp(3),stream.get("baseball.ifp"));
     Map<String,byte[]> player=entries(archive(g,title,"player.img"));assertEquals(Set.of("old.dff","new.dff"),player.keySet());bytes(rw(16,8),player.get("old.dff"));bytes(rw(16,9),player.get("new.dff"));
     assertArrayEquals(pack.get("extra.img"),Files.readAllBytes(archive(g,title,"extra.img")));
     bytes(rw(16,5),entries(archive(g,title,"gmm-stream.img")).get("flat.dff"));
     assertArrayEquals(original,Files.readAllBytes(originalImg));
     assertArrayEquals(IfpRoutingTest.ifp(7),Files.readAllBytes(g.root.resolve(AmlRoutes.XKI_ANIM+"ped.ifp")));
     assertArrayEquals(png(),Files.readAllBytes(g.root.resolve(AmlRoutes.XKI_TEXTURES+"hudwheel.png")));
     assertTrue(Files.isRegularFile(g.root.resolve("xkiloader/"+AmlRoutes.xkiFolder(title)+"/data/handling.cfg")));assertFalse(Files.exists(g.files.resolve("data/handling.cfg")));assertTrue(Files.isRegularFile(g.files.resolve("text/american.gxt")));
     assertTrue(Files.isRegularFile(g.configs.resolve("radar.ini")));assertTrue(Files.isRegularFile(g.cleo.resolve("test.csi")));
     assertTrue(Files.isRegularFile(g.files.resolve("texdb/gta3/gta3.pvr.dat")));assertTrue(Files.isRegularFile(g.files.resolve("texdb/gta3/gta3.pvr.toc")));assertTrue(Files.isRegularFile(g.files.resolve("texdb/gta3/gta3.txt")));
     String id=e.list(false).get(0);e.toggle(id,false);assertFalse(Files.exists(gta3));assertFalse(Files.exists(g.root.resolve(AmlRoutes.XKI_TEXTURES+"hudwheel.png")));assertArrayEquals(original,Files.readAllBytes(originalImg));
     e.toggle(id,true);assertEquals(4,entries(gta3).size());assertArrayEquals(original,Files.readAllBytes(originalImg));
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void detectsConflictsInsideIndependentImgAndDisablesOtherPackage()throws Exception{
   Path root=Files.createTempDirectory("xki-conflicts");try{
     GamePaths g=IfpRoutingTest.setup(root);loader(g);ModEngine e=g.engine("2.10");
     String a="a.zip",b="b.zip";AutoRouter.Result first=IfpRoutingTest.install(g,e,a,Map.of("gta3.img/car.dff",rw(16,1),"gta3.img/other.dff",rw(16,2)),null);
     assertEquals(1,first.active);Path one=archive(g,a,"gta3.img");Path two=archive(g,b,"gmm-stream.img");
     int[] dialogs={0};AutoRouter.Result second=IfpRoutingTest.install(g,e,b,Map.of("car.dff",rw(16,3)),hits->{dialogs[0]++;assertEquals(1,hits.size());assertTrue(hits.get(0).text().contains("car.dff"));return ConflictGuard.Choice.MERGE;});
     assertEquals(1,dialogs[0]);assertEquals(1,second.active);assertTrue(Files.exists(one)&&Files.exists(two));assertEquals(2,ConflictGuard.audit(e).size());
     e.toggle(second.installed.get(0).name,false);assertFalse(Files.exists(two));bytes(rw(16,2),entries(one).get("other.dff"));
     AutoRouter.Result third=IfpRoutingTest.install(g,e,"c.zip",Map.of("car.dff",rw(16,4)),hits->ConflictGuard.Choice.DISABLE);
     assertEquals(1,third.active);assertFalse(Files.exists(one));assertTrue(e.list(true).contains(first.installed.get(0).name));
     assertTrue(Files.exists(archive(g,"c.zip","gmm-stream.img")));
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void actualExternalImgHintAndMissingTargetWhenNoLoader()throws Exception{
   Path root=Files.createTempDirectory("xki-fallback");try{
     GamePaths g=IfpRoutingTest.setup(root);Path texdb=Files.createDirectories(g.files.resolve("texdb"));
     Path gta3=texdb.resolve("gta3.img"),other=g.files.resolve("models/other.img");byte[] original=IfpRoutingTest.img("car.dff",rw(16,1));Files.write(gta3,original);Files.write(other,original);
     ModEngine e=g.engine("2.10");AutoRouter.Result r=IfpRoutingTest.install(g,e,"pc.zip",Map.of("models/gta3.img/car.dff",rw(16,7),"models/gta3.img/absent.dff",rw(16,8)),null);
     assertEquals(r.report(),1,r.skipped);assertEquals(1,r.active);bytes(rw(16,7),entries(gta3).get("car.dff"));assertArrayEquals(original,Files.readAllBytes(other));
     e.toggle(r.installed.get(0).name,false);assertArrayEquals(original,Files.readAllBytes(gta3));
     AutoRouter.Result invalid=IfpRoutingTest.install(g,e,"wrong.zip",Map.of("foo.dff",rw(16,1),"com.rockstargames.gta3/models/here.dff",rw(16,2)),null);
     assertEquals(0,invalid.active);assertEquals(2,invalid.skipped);assertFalse(Files.exists(g.files.resolve("models/foo.dff")));
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void originalAnimationReportKeepsStreamingIfpInsideImg()throws Exception{
   Path root=Files.createTempDirectory("xki-ifp-in-img");try{
     GamePaths g=IfpRoutingTest.setup(root);loader(g);ModEngine e=g.engine("2.10");
     String[] names={"baseball","buddy","flame","knife","muscular","on_lookers","parachute","police","python","rifle","rocket","shotgun","silenced","swim","sword","uzi"};
     Map<String,byte[]> pack=new LinkedHashMap<>();pack.put("ped.ifp",IfpRoutingTest.ifp(2));
     for(String n:names)pack.put("replace dff (gta3.img)/"+n+".ifp",IfpRoutingTest.ifp(3));
     String title="definitive-animations.zip";AutoRouter.Result r=IfpRoutingTest.install(g,e,title,pack,null);
     assertEquals(r.report(),0,r.skipped);assertEquals(17,r.resources);Map<String,byte[]> img=entries(archive(g,title,"gta3.img"));assertEquals(16,img.size());
     for(String n:names){bytes(IfpRoutingTest.ifp(3),img.get(n+".ifp"));assertFalse(Files.exists(g.root.resolve(AmlRoutes.XKI_ANIM+n+".ifp")));}
     assertArrayEquals(IfpRoutingTest.ifp(2),Files.readAllBytes(g.root.resolve(AmlRoutes.XKI_ANIM+"ped.ifp")));
     e.toggle(r.installed.get(0).name,false);assertFalse(Files.exists(archive(g,title,"gta3.img")));assertFalse(Files.exists(g.root.resolve(AmlRoutes.XKI_ANIM+"ped.ifp")));
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void externalXkiResourceIsDetectedButNeverDeleted()throws Exception{
   Path root=Files.createTempDirectory("xki-external");try{
     GamePaths g=IfpRoutingTest.setup(root);loader(g);Path ext=Files.createDirectories(g.root.resolve("xkiloader/oldmod")).resolve("old.img");byte[] old=IfpRoutingTest.img("car.dff",rw(16,1));Files.write(ext,old);
     ModEngine e=g.engine("2.10");AutoRouter.Result r=IfpRoutingTest.install(g,e,"new.zip",Map.of("car.dff",rw(16,2)),hits->{assertEquals(1,hits.size());assertFalse(ConflictGuard.switchable(hits.get(0).mod));return ConflictGuard.Choice.MERGE;});
     assertEquals(1,r.active);assertArrayEquals(old,Files.readAllBytes(ext));assertEquals(1,ConflictGuard.audit(e).size());
   }finally{ModEngine.deleteTree(root);}
 }
}
