package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class AutoRouterTest {
 static byte[] archive(Map<String,byte[]> contents)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(b)){for(var x:contents.entrySet()){z.putNextEntry(new ZipEntry(x.getKey()));z.write(x.getValue());z.closeEntry();}}return b.toByteArray();}
 @Test public void nestedAndActive()throws Exception{Path root=Files.createTempDirectory("auto-test");try{Path gta=Files.createDirectories(root.resolve("GTASA/modloader")).getParent();ModEngine e=new ModEngine(gta);Path work=Files.createDirectory(root.resolve("stage"));
   byte[] model=new byte[16];ByteBuffer.wrap(model).order(ByteOrder.LITTLE_ENDIAN).putInt(16).putInt(4).putInt(0);
   byte[] outer=archive(Map.of("wrapper/inner.zip",archive(Map.of("folder/models/car.dff",model,"foo/data/handling.cfg",new byte[]{2})),"foo/gta3.img",new byte[]{3}));
   List<RecursiveArchives.Item> files=RecursiveArchives.unpack(work,new ByteArrayInputStream(outer),"mod.zip");assertEquals(3,files.size());AutoRouter.Result result=new AutoRouter.Result();AutoRouter.installLoader(e,root,"mod.zip",files,result);assertEquals(1,e.list(false).size());assertTrue(e.list(true).isEmpty());Path installed=e.mods.resolve(e.list(false).get(0));assertTrue(Files.exists(installed.resolve("car.dff")));assertTrue(Files.exists(installed.resolve("data/handling.cfg")));assertEquals(1,result.skipped);assertTrue(result.report().contains("gta3.img"));
 }finally{ModEngine.deleteTree(root);}}
 @Test public void loaderOnlyNeverNeedsApk()throws Exception{
  Path root=Files.createTempDirectory("loader-only");try{
   Path gta=Files.createDirectories(root.resolve("GTASA/modloader")).getParent();ModEngine e=new ModEngine(gta);Path work=Files.createDirectory(root.resolve("stage"));
   byte[] model=new byte[16];ByteBuffer.wrap(model).order(ByteOrder.LITTLE_ENDIAN).putInt(16).putInt(4).putInt(0);
   AutoRouter.Result report=new AutoRouter.Result();
   for(String name:List.of("first.zip","second.zip","third.zip")){
     String car=name.replace(".zip",".dff");List<RecursiveArchives.Item> items=RecursiveArchives.unpack(work,new ByteArrayInputStream(archive(Map.of("models/"+car,model,"unknown.bin",new byte[]{1}))),name);
     AutoRouter.installLoader(e,root,name,items,report);
   }
   assertEquals(3,e.list(false).size());assertEquals(3,report.active);assertEquals(3,report.skipped);
  }finally{ModEngine.deleteTree(root);}
 }
 @Test public void amlExternalImgAndNoApkFallback()throws Exception{
  Path root=Files.createTempDirectory("aml-external-only");try{
   GamePaths g=new GamePaths(root);Files.createDirectories(g.files.resolve("models"));Files.createDirectories(g.configs);
   Path img=g.files.resolve("models/gta3.img"),game=Files.createDirectories(root.resolve("Download")).resolve("game.apk");
   byte[] original=ImgAndVisualTest.img((byte)1,(byte)2),apkBytes=archive(Map.of("assets/models/gta3.img",original));Files.write(img,original);Files.write(game,apkBytes);
   Path work=Files.createDirectory(root.resolve("work"));byte[] model=new byte[16];ByteBuffer.wrap(model).order(ByteOrder.LITTLE_ENDIAN).putInt(16).putInt(4).putInt(0).putInt(99);
   List<RecursiveArchives.Item> items=RecursiveArchives.unpack(work,new ByteArrayInputStream(archive(Map.of("car.dff",model,"missing.dff",model,"game.apk",apkBytes,"unknown.img",original))),"mod.zip");
   ModEngine e=g.engine("2.10");AutoRouter.Result result=new AutoRouter.Result();AutoRouter.installLoader(e,root,"mod.zip",items,result);
   assertEquals(1,result.active);assertEquals(3,result.skipped);assertTrue(result.report().contains("missing.dff"));assertTrue(result.report().contains("game.apk"));assertTrue(result.report().contains("unknown.img"));
   assertFalse(Arrays.equals(original,Files.readAllBytes(img)));assertArrayEquals(apkBytes,Files.readAllBytes(game));
   e.toggle(e.list(false).get(0),false);assertArrayEquals(original,Files.readAllBytes(img));assertArrayEquals(apkBytes,Files.readAllBytes(game));
   AutoRouter.Result unavailable=new AutoRouter.Result();AutoRouter.withoutLoader(items,unavailable);assertEquals(0,unavailable.active);assertEquals(4,unavailable.skipped);
  }finally{ModEngine.deleteTree(root);}
 }
 @Test public void ambiguousNeverGuessed()throws Exception{assertEquals("assets/models/gta3.img",AutoRouter.match("wrapper/models/gta3.img",List.of("assets/models/gta3.img","assets/other/gta3.img")));try{AutoRouter.match("gta3.img",List.of("assets/models/gta3.img","assets/other/gta3.img"));fail();}catch(IOException expected){}assertNull(AutoRouter.loaderPath("foo/gta3.img"));assertTrue(AutoRouter.forbidden("lib/libGame.so"));}
 @Test public void nestedTraversal()throws Exception{Path root=Files.createTempDirectory("nested-test");try{byte[] data=archive(Map.of("nested.zip",archive(Map.of("../bad.dff",new byte[]{1}))));try{RecursiveArchives.unpack(root,new ByteArrayInputStream(data),"outer.zip");fail();}catch(IOException expected){}}finally{ModEngine.deleteTree(root);}}
}
