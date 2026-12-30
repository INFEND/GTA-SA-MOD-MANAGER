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
   List<RecursiveArchives.Item> files=RecursiveArchives.unpack(work,new ByteArrayInputStream(outer),"mod.zip");assertEquals(3,files.size());AutoRouter.Result result=new AutoRouter.Result();AutoRouter.installLoader(e,root,"mod.zip",files,false,result);assertEquals(1,e.list(false).size());assertTrue(e.list(true).isEmpty());Path installed=e.mods.resolve(e.list(false).get(0));assertTrue(Files.exists(installed.resolve("car.dff")));assertTrue(Files.exists(installed.resolve("data/handling.cfg")));assertEquals("gta3.img",result.apk.get(0).leaf());
 }finally{ModEngine.deleteTree(root);}}
 @Test public void loaderOnlyNeverNeedsApk()throws Exception{
  Path root=Files.createTempDirectory("loader-only");try{
   Path gta=Files.createDirectories(root.resolve("GTASA/modloader")).getParent();ModEngine e=new ModEngine(gta);Path work=Files.createDirectory(root.resolve("stage"));
   byte[] model=new byte[16];ByteBuffer.wrap(model).order(ByteOrder.LITTLE_ENDIAN).putInt(16).putInt(4).putInt(0);
   AutoRouter.Result report=new AutoRouter.Result();
   for(String name:List.of("first.zip","second.zip","third.zip")){
     String car=name.replace(".zip",".dff");List<RecursiveArchives.Item> items=RecursiveArchives.unpack(work,new ByteArrayInputStream(archive(Map.of("models/"+car,model,"unknown.bin",new byte[]{1}))),name);
     AutoRouter.installLoader(e,root,name,items,false,report);
   }
   assertTrue(report.apk.isEmpty());assertEquals(3,e.list(false).size());assertEquals(3,report.active);assertEquals(3,report.skipped);
   assertFalse(AutoRouter.requiresApk("unknown.bin",false));assertTrue(AutoRouter.requiresApk("gta3.img",false));assertTrue(AutoRouter.requiresApk("asset.dat",true));
  }finally{ModEngine.deleteTree(root);}
 }
 @Test public void ambiguousNeverGuessed()throws Exception{assertEquals("assets/models/gta3.img",AutoRouter.match("wrapper/models/gta3.img",List.of("assets/models/gta3.img","assets/other/gta3.img")));try{AutoRouter.match("gta3.img",List.of("assets/models/gta3.img","assets/other/gta3.img"));fail();}catch(IOException expected){}assertNull(AutoRouter.loaderPath("foo/gta3.img"));assertTrue(AutoRouter.forbidden("lib/libGame.so"));}
 @Test public void nestedTraversal()throws Exception{Path root=Files.createTempDirectory("nested-test");try{byte[] data=archive(Map.of("nested.zip",archive(Map.of("../bad.dff",new byte[]{1}))));try{RecursiveArchives.unpack(root,new ByteArrayInputStream(data),"outer.zip");fail();}catch(IOException expected){}}finally{ModEngine.deleteTree(root);}}
}
