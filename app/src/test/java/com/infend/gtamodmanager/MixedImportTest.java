package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class MixedImportTest {
 static InputStream zip(String... paths)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(b)){for(String p:paths){z.putNextEntry(new ZipEntry(p));z.write("print(1)".getBytes());z.closeEntry();}}return new ByteArrayInputStream(b.toByteArray());}
 @Test public void mixedDisabled()throws Exception{Path root=Files.createTempDirectory("mixed-test");try{Path gta=Files.createDirectories(root.resolve("GTASA/modloader/CLEO")).getParent().getParent();Files.createDirectories(root.resolve("Android/media/com.rockstargames.gtasa/monetloader"));ModEngine e=new ModEngine(gta);MixedImport m=new MixedImport(e,root);MixedImport.Plan p=m.analyze(zip("models/car.dff","CLEO/test.csi","scripts/test.lua","bad.dll","readme.txt"),"sample.zip");assertEquals(1,p.assets.size());assertEquals(1,p.cleo.size());assertEquals(1,p.lua.size());assertEquals(2,p.skipped.size());m.install(p,true,true,true);assertEquals(1,e.list(true).size());assertEquals(0,new CleoManager(gta).state("test.csi"));assertEquals(0,new LuaManager(root,gta).state("test.lua"));m.discard(p);}finally{ModEngine.deleteTree(root);}}
 @Test public void duplicateAndTraversal()throws Exception{Path root=Files.createTempDirectory("mixed-bad");try{Files.createDirectory(root.resolve("modloader"));MixedImport m=new MixedImport(new ModEngine(root),root);for(String[] paths:new String[][]{{"x/test.csi","y/TEST.CSI"},{"../bad.dff"}})try{m.analyze(zip(paths),"a.zip");fail();}catch(IOException expected){} }finally{ModEngine.deleteTree(root);}}
 @Test public void conflictPreflight()throws Exception{Path root=Files.createTempDirectory("mixed-conflict");try{Files.createDirectories(root.resolve("modloader/CLEO"));Files.write(root.resolve("modloader/CLEO/test.csi"),new byte[]{7});ModEngine e=new ModEngine(root);MixedImport m=new MixedImport(e,root);MixedImport.Plan p=m.analyze(zip("car.dff","test.csi"),"a.zip");try{m.install(p,true,true,false);fail();}catch(IOException expected){}assertTrue(e.list(true).isEmpty());assertArrayEquals(new byte[]{7},Files.readAllBytes(root.resolve("modloader/CLEO/test.csi")));m.discard(p);}finally{ModEngine.deleteTree(root);}}
}
