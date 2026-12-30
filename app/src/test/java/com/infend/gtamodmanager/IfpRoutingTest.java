package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class IfpRoutingTest {
 static byte[] ifp(int marker){
   byte[] raw=new byte[118];ByteBuffer b=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
   b.put("ANP3".getBytes(StandardCharsets.US_ASCII)).putInt(raw.length-8);
   b.put("test".getBytes(StandardCharsets.US_ASCII));b.position(32);b.putInt(1);
   b.put("clip".getBytes(StandardCharsets.US_ASCII));b.position(60);b.putInt(1).putInt(10).putInt(1);
   b.put("Root".getBytes(StandardCharsets.US_ASCII));b.position(96);b.putInt(3).putInt(1).putInt(0);
   b.putShort((short)marker).putShort((short)0).putShort((short)0).putShort((short)4096).putShort((short)0);return raw;
 }
 static GamePaths setup(Path root)throws IOException{
   GamePaths g=new GamePaths(root);Files.createDirectories(g.files.resolve("anim"));Files.createDirectories(g.files.resolve("models"));Files.createDirectories(g.configs);Files.createDirectories(g.mods);return g;
 }
 static void loader(GamePaths g,String enabled,String assets)throws IOException{
   byte[] h=new byte[208];ByteBuffer b=ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
   b.put(new byte[]{127,69,76,70,2,1,1});b.putShort(16,(short)3);b.putShort(18,(short)183);b.putInt(20,1);b.putLong(32,64);b.putShort(52,(short)64);b.putShort(54,(short)56);b.putShort(56,(short)2);b.putInt(64,1);b.putInt(120,2);b.position(176);b.put("[anim] Registered IFP".getBytes(StandardCharsets.US_ASCII));
   Files.write(g.mods.resolve("libXkiLoader64.so"),h);Files.createDirectories(g.root.resolve("xkiloader"));
   Files.write(g.configs.resolve("XkiiGnss.xkiloader.ini"),("[General]\nAssetsPath="+assets+"\nEnable = "+enabled+"\n").getBytes(StandardCharsets.UTF_8));
 }
 static AutoRouter.Result install(GamePaths g,ModEngine e,String name,Map<String,byte[]> entries,ConflictGuard.Resolver resolver)throws Exception{
   Path work=Files.createTempDirectory(g.storage,"ifp-fixture");
   try{List<RecursiveArchives.Item> items=RecursiveArchives.unpack(work,new ByteArrayInputStream(AutoRouterTest.archive(entries)),name);AutoRouter.Result r=new AutoRouter.Result();AutoRouter.installLoader(e,g.storage,name,items,r,resolver);return r;}
   finally{ModEngine.deleteTree(work);}
 }
 @Test public void reportedSeventeenIfpFilesAndReversibleConflict()throws Exception{
   Path root=Files.createTempDirectory("xki-ifp");try{
     GamePaths g=setup(root);loader(g,"1",g.root.resolve("xkiloader").toString());assertTrue(AmlRoutes.xkiAnimations(g));
     String[] names={"ped","baseball","buddy","flame","knife","muscular","on_lookers","parachute","police","python","rifle","rocket","shotgun","silenced","swim","sword","uzi"};
     Map<String,byte[]> pack=new LinkedHashMap<>();for(String n:names)pack.put((n.equals("ped")?"":"replace dff (gta3.img)/")+n+".ifp",ifp(7));
     Path dir=Files.createDirectories(g.root.resolve("xkiloader/animations"));Path ped=dir.resolve("ped.ifp");Files.write(ped,ifp(1));
     ModEngine e=g.engine("2.10");AutoRouter.Result result=install(g,e,"definitive-animations.zip",pack,null);
     assertEquals(result.report(),0,result.skipped);assertEquals(1,result.active);assertTrue(result.report().contains("17 файлов"));
     for(String n:names)assertArrayEquals(ifp(7),Files.readAllBytes(dir.resolve(n+".ifp")));
     assertEquals(1,e.list(false).size());String first=e.list(false).get(0);
     AutoRouter.Result second=install(g,e,"another.zip",Map.of("PED.IFP",ifp(9)),h->ConflictGuard.Choice.MERGE);assertEquals(1,second.active);assertEquals(2,ConflictGuard.audit(e).size());
     assertArrayEquals(ifp(9),Files.readAllBytes(ped));e.toggle(second.installed.get(0).name,false);assertArrayEquals(ifp(7),Files.readAllBytes(ped));
     e.toggle(first,false);assertArrayEquals(ifp(1),Files.readAllBytes(ped));assertFalse(Files.exists(dir.resolve("baseball.ifp")));
     assertFalse(Files.exists(g.files.resolve("anim/ped.ifp")));assertFalse(Files.exists(g.legacy));
     e.toggle(first,true);assertArrayEquals(ifp(7),Files.readAllBytes(dir.resolve("baseball.ifp")));
   }finally{ModEngine.deleteTree(root);}
 }
 static byte[] img(String name,byte[] data){
   byte[] raw=new byte[4096];ByteBuffer b=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
   b.put("VER2".getBytes(StandardCharsets.US_ASCII)).putInt(1).putInt(1).putShort((short)1).putShort((short)0).put(name.getBytes(StandardCharsets.US_ASCII));System.arraycopy(data,0,raw,2048,data.length);return raw;
 }
 @Test public void disabledOrWrongLoaderUsesRealExternalImgAndRollsBack()throws Exception{
   Path root=Files.createTempDirectory("external-ifp");try{
     GamePaths g=setup(root);loader(g,"0",g.root.resolve("xkiloader").toString());assertFalse(AmlRoutes.xkiAnimations(g));
     loader(g,"1",g.storage.resolve("other").toString());assertFalse(AmlRoutes.xkiAnimations(g));
     Path anim=g.files.resolve("anim/anim.img");byte[] original=img("baseball.ifp",ifp(1));Files.write(anim,original);
     Path ped=g.files.resolve("anim/ped.ifp");Files.write(ped,ifp(1));
     ModEngine e=g.engine("2.10");AutoRouter.Result r=install(g,e,"pc.zip",Map.of("ped.ifp",ifp(2),"replace dff (gta3.img)/baseball.ifp",ifp(3),"missing.ifp",ifp(4)),null);
     assertEquals(r.report(),1,r.skipped);assertEquals(1,r.active);assertArrayEquals(ifp(2),Files.readAllBytes(ped));
     assertArrayEquals(ifp(3),Arrays.copyOfRange(Files.readAllBytes(anim),2048,2048+118));
     assertFalse(Files.exists(g.root.resolve(AmlRoutes.XKI_ANIM+"baseball.ifp")));
     e.toggle(e.list(false).get(0),false);assertArrayEquals(original,Files.readAllBytes(anim));assertArrayEquals(ifp(1),Files.readAllBytes(ped));
     Path other=g.files.resolve("models/other.img");Files.write(other,original);
     AutoRouter.Result ambiguous=install(g,e,"ambiguous.zip",Map.of("baseball.ifp",ifp(5)),null);
     assertEquals(0,ambiguous.active);assertEquals(1,ambiguous.skipped);
     assertArrayEquals(original,Files.readAllBytes(anim));assertArrayEquals(original,Files.readAllBytes(other));
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void invalidIfpAndStandaloneEditor()throws Exception{
   Path root=Files.createTempDirectory("ifp-img-edit");try{
     GamePaths g=setup(root);loader(g,"1",g.root.resolve("xkiloader").toString());ModEngine e=g.engine("2.10");
     byte[] truncated=Arrays.copyOf(ifp(3),109);
     AutoRouter.Result bad=install(g,e,"bad.zip",Map.of("ped.ifp",truncated,"com.rockstargames.gta3/knife.ifp",ifp(4)),null);assertEquals(0,bad.active);assertEquals(2,bad.skipped);
     Path source=g.files.resolve("anim/anim.img");byte[] original=img("knife.ifp",ifp(1));Files.write(source,original);
     Path replacement=root.resolve("knife.ifp");Files.write(replacement,ifp(5));
     ImgArchiveEditor.Plan plan=ImgArchiveEditor.plan(ImgArchiveEditor.inspect(source.toFile()),List.of(new RecursiveArchives.Item("knife.ifp",replacement.toFile())));
     assertEquals(Set.of("knife.ifp"),plan.replacements.keySet());ImgArchiveEditor.Backup backup=ImgArchiveEditor.apply(plan,plan.replacements.keySet(),()->{},s->{});
     assertEquals(List.of("knife.ifp"),ImgArchiveEditor.differences(ImgArchiveEditor.inspect(source.toFile()),backup,s->{}));
     ImgArchiveEditor.rollback(ImgArchiveEditor.inspect(source.toFile()),backup,null,()->{},s->{});assertArrayEquals(original,Files.readAllBytes(source));
   }finally{ModEngine.deleteTree(root);}
 }
}
