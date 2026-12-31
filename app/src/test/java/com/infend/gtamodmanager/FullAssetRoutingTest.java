package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class FullAssetRoutingTest {
 static byte[] text(String s){return s.getBytes(StandardCharsets.UTF_8);}
 static void loader(GamePaths g)throws IOException{
   XkiAutoInstallTest.loader(g);
   Files.write(g.mods.resolve("libXkiLoader64.so"),text("RegisterFxFile\0BuildAndMountEffectsFxp\0RegisterTextFile\0RegisterAudioFile\0"),StandardOpenOption.APPEND);
 }
 @Test public void mixedTypesAndLuaResourcesAreOneReversiblePackage()throws Exception{
   Path root=Files.createTempDirectory("full-mixed");try{
     GamePaths g=IfpRoutingTest.setup(root);loader(g);Path lua=Files.createDirectories(g.files.resolve("monetloader"));
     Path old=lua.resolve("main.lua");Files.write(old,text("print('old')"));
     Map<String,byte[]> files=new LinkedHashMap<>();
     files.put("pack/car.dff",XkiAutoInstallTest.rw(16,1));files.put("pack/car.txd",XkiAutoInstallTest.rw(22,1));files.put("box.col",XkiAutoInstallTest.col());files.put("ped.ifp",IfpRoutingTest.ifp(3));
     files.put("paths/nodes23.dat",new byte[]{1,2,3});files.put("map/stream.ipl",new byte[]{'b','n','r','y',0,0,0,0});files.put("record.rrr",new byte[]{1,2});
     files.put("data/maps/new/map.ipl",text("inst\nend\n"));files.put("data/maps/new/map.ide",text("objs\nend\n"));
     files.put("effects.fxp",text("FX_SYSTEM_DATA"));files.put("xkiloader/text/custom.fxt",text("TEST hello"));files.put("audio/sfx/bank_001/sound_001.wav",text("RIFFfixture"));
     files.put("xkiloader/menu/icons/icon_about.png",XkiAutoInstallTest.png());files.put("fonts.png",XkiAutoInstallTest.png());
     files.put("configs/plugin.ini",text("[Mod]\nEnabled=1"));files.put("cleo/script.csi",new byte[]{1,2});
     files.put("monetloader/main.lua",text("require('lib.helper')"));files.put("monetloader/lib/helper.lua",text("return {}"));files.put("monetloader/resource/image.png",XkiAutoInstallTest.png());
     String title="all.zip";ModEngine e=g.engine("2.10");AutoRouter.Result r=IfpRoutingTest.install(g,e,title,files,hits->{assertTrue(hits.stream().anyMatch(h->h.text().contains("main.lua")));return ConflictGuard.Choice.MERGE;});
     assertEquals(r.report(),0,r.skipped);assertEquals(1,r.active);assertEquals(19,r.resources);
     Path x=g.root.resolve("xkiloader"),group=x.resolve(AmlRoutes.xkiFolder(title));
     Map<String,byte[]> img=XkiAutoInstallTest.entries(group.resolve("gmm-stream.img"));assertEquals(Set.of("car.dff","car.txd","box.col","nodes23.dat","stream.ipl","record.rrr"),img.keySet());
     assertTrue(Files.exists(group.resolve("data/maps/new/map.ipl")));assertTrue(Files.exists(group.resolve("models/effects.fxp")));assertTrue(Files.exists(group.resolve("text/custom.fxt")));
     assertTrue(Files.exists(group.resolve("audio/sfx/bank_001/sound_001.wav")));assertTrue(Files.exists(x.resolve("menu/icons/icon_about.png")));assertFalse(Files.exists(x.resolve("textures/icon_about.png")));
     assertArrayEquals(text("require('lib.helper')"),Files.readAllBytes(old));assertTrue(Files.exists(lua.resolve("lib/helper.lua")));assertTrue(Files.exists(lua.resolve("resource/image.png")));assertFalse(Files.exists(x.resolve("textures/image.png")));
     String id=e.list(false).get(0);e.toggle(id,false);assertFalse(Files.exists(group.resolve("gmm-stream.img")));assertFalse(Files.exists(lua.resolve("lib/helper.lua")));assertArrayEquals(text("print('old')"),Files.readAllBytes(old));assertFalse(Files.exists(g.cleo.resolve("script.csi")));
     e.toggle(id,true);assertTrue(Files.exists(lua.resolve("lib/helper.lua")));
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void invalidPngAndIncompleteTextureBankDontBlockIndependentModels()throws Exception{
   Path root=Files.createTempDirectory("full-corrupt");try{
     GamePaths g=IfpRoutingTest.setup(root);loader(g);ModEngine e=g.engine("2.10");
     byte[] bad=XkiAutoInstallTest.png();bad[bad.length-1]^=1;
     Map<String,byte[]> pack=Map.of("gta3.pvr.dat",new byte[]{1},"gta3.txt",new byte[]{2},"shadow.png",bad,"car.dff",XkiAutoInstallTest.rw(16,1));
     AutoRouter.Result r=IfpRoutingTest.install(g,e,"bad.zip",pack,null);assertEquals(r.report(),3,r.skipped);assertEquals(1,r.resources);
     assertFalse(Files.exists(g.files.resolve("texdb/gta3/gta3.pvr.dat")));assertFalse(Files.exists(g.root.resolve("xkiloader/textures/shadow.png")));
     AutoRouter.Result good=IfpRoutingTest.install(g,e,"good.zip",Map.of("gta3.etc.dat",new byte[]{1},"gta3.etc.toc",new byte[]{2},"gta3.txt",new byte[]{3}),null);
     assertEquals(good.report(),0,good.skipped);assertEquals(3,good.resources);
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void missingLoaderNeverInstallsLuaOrOrphanedPcMaps()throws Exception{
   Path root=Files.createTempDirectory("full-noloader");try{
     GamePaths g=IfpRoutingTest.setup(root);
     AutoRouter.Result r=IfpRoutingTest.install(g,g.engine("2.10"),"pc.zip",Map.of("map/data/maps/test.ipl",text("inst\nend"),"script.lua",text("print(1)"),"handling.cfg",text("fragment"),"textures/missing.png",XkiAutoInstallTest.png()),null);
     assertEquals(r.report(),4,r.skipped);assertEquals(0,r.active);assertFalse(Files.exists(g.files.resolve("data/maps/test.ipl")));
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void bankDuplicateVersionsNotMixed()throws Exception{
   Path root=Files.createTempDirectory("bank-conflict");try{
     GamePaths g=IfpRoutingTest.setup(root);Map<String,byte[]> pack=Map.of("a/gta3.pvr.dat",new byte[]{1},"b/gta3.pvr.dat",new byte[]{2},"a/gta3.pvr.toc",new byte[]{3});
     AutoRouter.Result r=IfpRoutingTest.install(g,g.engine("2.10"),"versions.zip",pack,null);assertEquals(r.report(),3,r.skipped);assertEquals(0,r.active);
   }finally{ModEngine.deleteTree(root);}
 }
}
