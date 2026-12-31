package com.infend.gtamodmanager;

import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class PedsPackRoutingTest {
 static void writeString(Path path,String value)throws IOException{Files.write(path,value.getBytes(StandardCharsets.UTF_8));}
 static byte[] concat(byte[]... all)throws IOException{ByteArrayOutputStream out=new ByteArrayOutputStream();for(byte[] a:all)out.write(a);return out.toByteArray();}
 static byte[] chunk(int id,byte[] data){return ByteBuffer.allocate(data.length+12).order(ByteOrder.LITTLE_ENDIAN).putInt(id).putInt(data.length).putInt(0x1803ffff).put(data).array();}
 static byte[] string(String val){byte[] raw=val.getBytes(StandardCharsets.US_ASCII);return chunk(2,Arrays.copyOf(raw,(raw.length+4)&~3));}
 static byte[] model(String texture)throws IOException{
   byte[] tex=chunk(6,concat(chunk(1,new byte[4]),string(texture),string(""),chunk(3,new byte[0])));
   byte[] material=chunk(7,concat(chunk(1,new byte[28]),tex,chunk(3,new byte[0])));
   byte[] materialList=chunk(8,concat(chunk(1,new byte[8]),material));
   byte[] geometry=chunk(15,concat(chunk(1,new byte[64]),materialList,chunk(3,new byte[0])));
   byte[] geometryList=chunk(0x1a,concat(chunk(1,new byte[4]),geometry));
   return chunk(16,concat(chunk(1,new byte[12]),geometryList,chunk(3,new byte[0])));
 }
 static byte[] png(int w){byte[] b=XkiAutoInstallTest.png();ByteBuffer.wrap(b).putInt(16,w);return b;}
 @Test public void nestedPedsTexturesAndDffNamesAreReversible()throws Exception{
   Path dir=Files.createTempDirectory("peds-fixture");try{
     GamePaths g=IfpRoutingTest.setup(dir);XkiAutoInstallTest.loader(g);
     writeString(g.configs.resolve("XkiiGnss.xkiloader.ini"),"[General]\nAssetsPath = \""+g.root.resolve("xkiloader")+"/\"\nEnable=1\n");
     Files.delete(g.root.resolve("xkiloader"));assertTrue(AmlRoutes.xki(g).textures);
     Map<String,byte[]> pack=new LinkedHashMap<>();
     pack.put("GTAV Peds Pack/bmycg.zip",AutoRouterTest.archive(Map.of("bmycg/bmycg..dff",model("body"),"bmycg/to gta3.txt as without alpha/body.png",png(32),"bmycg/to gta3.tzt as with alpha/hair.png",png(64),"bmycg/Without alpha/akoo jeans.png",png(128))));
     pack.put("GTAV Peds Pack/bmycr.zip",AutoRouterTest.archive(Map.of("bmycr/bmycr.dff",model("body"),"bmycr/to gta3.txt as without alpha/body.png",png(48),"bmycr/With alpha/hair.png",png(64))));
     String title="peds.zip";ModEngine e=g.engine("2.10");AutoRouter.Result r=IfpRoutingTest.install(g,e,title,pack,null);
     assertEquals(r.report(),0,r.skipped);assertEquals(1,r.active);assertEquals(6,r.resources);
     Path base=g.root.resolve("xkiloader"),img=XkiAutoInstallTest.archive(g,title,"gmm-stream.img");Map<String,byte[]> entries=XkiAutoInstallTest.entries(img);
     assertEquals(Set.of("bmycg.dff","bmycr.dff"),entries.keySet());
     String a=ScopedTextures.alias(title,"gtav peds pack/bmycg.zip","body"),b=ScopedTextures.alias(title,"gtav peds pack/bmycr.zip","body");
     assertNotEquals(a,b);assertTrue(new String(entries.get("bmycg.dff"),StandardCharsets.ISO_8859_1).contains(a));assertTrue(new String(entries.get("bmycr.dff"),StandardCharsets.ISO_8859_1).contains(b));
     assertArrayEquals(png(32),Files.readAllBytes(base.resolve("textures/"+a+".png")));assertArrayEquals(png(48),Files.readAllBytes(base.resolve("textures/"+b+".png")));
     assertArrayEquals(png(64),Files.readAllBytes(base.resolve("textures/hair.png")));assertArrayEquals(png(128),Files.readAllBytes(base.resolve("textures/akoo jeans.png")));assertFalse(Files.exists(base.resolve("textures/body.png")));
     String id=e.list(false).get(0);e.toggle(id,false);assertFalse(Files.exists(img));assertFalse(Files.exists(base.resolve("textures/"+a+".png")));e.toggle(id,true);assertTrue(Files.exists(img));
   }finally{ModEngine.deleteTree(dir);}
 }
 @Test public void fullSizeReportedShapeUsesSharedPathWithoutOriginalImg()throws Exception{
   Path dir=Files.createTempDirectory("peds-169");try{
     GamePaths g=IfpRoutingTest.setup(dir);XkiAutoInstallTest.loader(g);
     writeString(g.configs.resolve("XkiiGnss.xkiloader.ini"),"[General]\nAssetsPath=/sdcard/xkiloader/\nEnable=1\nTexturePath=/sdcard/xkiloader/textures\n");
     assertEquals("xkiloader-shared",AmlRoutes.xki(g).prefix);
     Map<String,byte[]> pack=new LinkedHashMap<>();String[] names={"andre","dwayne","emmet","janitor","lapd1","maccer","ballas1","ballas2","ballas3","bb","bbthin","bfori","bfost","bfybe","bikera","bmocd","bmochil","bmybe","bmycg","bmycon","bmycr","bmydj","bmydrug","bmypimp","fam1","fam2","fam3"};
     int texture=0;
     for(int i=0;i<names.length;i++){
       String name=names[i];Map<String,byte[]> actor=new LinkedHashMap<>();actor.put(name+"/"+name+(name.equals("bmycg")?"..dff":".dff"),model("t"+texture));
       for(int j=0;j<(i<7?6:5);j++)actor.put(name+"/to gta3.txt as "+(j%2==0?"with":"without")+" alpha/t"+(texture++)+".png",png(64));
       pack.put("GTAV Peds Pack/"+name+".zip",AutoRouterTest.archive(actor));
     }
     assertEquals(142,texture);String title="peds169.zip";ModEngine e=g.engine("2.10");
     AutoRouter.Result r=IfpRoutingTest.install(g,e,title,pack,null);assertEquals(r.report(),0,r.skipped);assertEquals(169,r.resources);
     Path img=g.storage.resolve("xkiloader/"+AmlRoutes.xkiFolder(title)+"/gmm-stream.img");assertEquals(27,XkiAutoInstallTest.entries(img).size());
     assertFalse(Files.exists(g.files.resolve("models/gta3.img")));assertFalse(Files.exists(g.root.resolve("xkiloader/textures/t0.png")));
     String id=e.list(false).get(0);writeString(g.configs.resolve("XkiiGnss.xkiloader.ini"),"[General]\nAssetsPath="+g.root.resolve("xkiloader")+"\n");
     e.toggle(id,false);assertFalse(Files.exists(img));assertFalse(Files.exists(g.storage.resolve("xkiloader/textures/t0.png")));
     try{e.toggle(id,true);fail("Changed root must not enable old mod");}catch(IOException expected){}
   }finally{ModEngine.deleteTree(dir);}
 }
 @Test public void ambiguousCollisionDoesNotSilentlyOverwrite()throws Exception{
   Path dir=Files.createTempDirectory("peds-ambiguous");try{
     GamePaths g=IfpRoutingTest.setup(dir);XkiAutoInstallTest.loader(g);
     Map<String,byte[]> pack=Map.of("a.zip",AutoRouterTest.archive(Map.of("a.dff",model("other"),"body.png",png(32))),"b.zip",AutoRouterTest.archive(Map.of("b.dff",model("other"),"body.png",png(64))));
     AutoRouter.Result r=IfpRoutingTest.install(g,g.engine("2.10"),"ambiguous.zip",pack,null);
     assertEquals(r.report(),2,r.skipped);assertEquals(2,r.resources);assertFalse(Files.exists(g.root.resolve("xkiloader/textures/body.png")));
   }finally{ModEngine.deleteTree(dir);}
 }
}
