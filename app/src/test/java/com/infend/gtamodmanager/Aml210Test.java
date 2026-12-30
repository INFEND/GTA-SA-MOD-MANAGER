package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class Aml210Test {
 GamePaths make(Path root)throws Exception{
   GamePaths g=new GamePaths(root);Files.createDirectories(g.files.resolve("data"));Files.createDirectories(g.mods);Files.createDirectories(g.configs);Files.createDirectories(g.cleo);Files.createDirectories(g.obb);return g;
 }
 ModEngine.Plan plan(ModEngine e,String name,String rel,byte... data)throws Exception{
   Path stage=Files.createTempDirectory(e.staging,"test-");Path dst=stage.resolve(rel);Files.createDirectories(dst.getParent());Files.write(dst,data);ModEngine.Plan p=new ModEngine.Plan(stage,name);p.files.add(rel);return p;
 }
 @Test public void exactPathsAndNoLegacyFallback()throws Exception{
   Path base=Files.createTempDirectory("gmm-aml");try{
     GamePaths g=make(base);assertEquals(base.resolve("Android_unprotected/data/com.rockstargames.gtasa/files"),g.files);
     assertEquals(base.resolve("cleo/sa"),g.cleo);assertTrue(g.aml("2.10"));assertFalse(g.aml("2.11.311"));
     assertEquals("mods/libTest64.so",AmlRoutes.route("Android_unprotected/data/com.rockstargames.gtasa/mods/libTest64.so"));
     assertEquals("configs/Mod.ini",AmlRoutes.route("folder/configs/Mod.ini"));
     assertEquals("cleo/Test.csi",AmlRoutes.route("cleo/sa/Test.csi"));
     assertEquals("files/PanMods/test.dat",AmlRoutes.route("folder/files/PanMods/test.dat"));
     assertEquals("files/data/handling.cfg",AmlRoutes.route("handling.cfg"));
     assertNull(AmlRoutes.route("foo.dff"));assertNull(AmlRoutes.route("configs/ModLoaderCore.ini"));assertNull(AmlRoutes.route("libGame.so"));
     ModEngine e=g.engine("2.10");assertNotNull(e.aml);assertFalse(Files.exists(g.legacy));assertEquals(g.root.resolve("GMM-active"),e.mods);
   }finally{ModEngine.deleteTree(base);}
 }
 @Test public void conflictMergeAndRestoreOriginal()throws Exception{
   Path base=Files.createTempDirectory("gmm-aml");try{
     GamePaths g=make(base);Path live=g.files.resolve("data/handling.cfg");Files.write(live,new byte[]{1});
     ModEngine e=g.engine("2.10");String a=e.install(plan(e,"A","files/data/handling.cfg",(byte)2));
     assertArrayEquals(new byte[]{2},Files.readAllBytes(live));
     ModEngine.Plan b=plan(e,"B","files/data/handling.cfg",(byte)3);assertEquals(1,ConflictGuard.hits(e,b,null).size());
     String id=new AutoVersions(e).install("B",b,h->ConflictGuard.Choice.MERGE).id;
     assertArrayEquals(new byte[]{3},Files.readAllBytes(live));assertEquals(2,ConflictGuard.audit(e).size());
     ModEngine reopened=g.engine("2.10");reopened.toggle(a,false);assertArrayEquals(new byte[]{3},Files.readAllBytes(live));
     reopened.toggle(id,false);assertArrayEquals(new byte[]{1},Files.readAllBytes(live));
     reopened.toggle(a,true);assertArrayEquals(new byte[]{2},Files.readAllBytes(live));
     reopened.remove(a,false);assertArrayEquals(new byte[]{1},Files.readAllBytes(live));
   }finally{ModEngine.deleteTree(base);}
 }
 @Test public void externalChangesNotOverwrittenAndNewFileRemoved()throws Exception{
   Path base=Files.createTempDirectory("gmm-aml");try{
     GamePaths g=make(base);ModEngine e=g.engine("2.10");Path target=g.configs.resolve("test.ini");
     String a=e.install(plan(e,"A","configs/test.ini",(byte)1));Files.write(target,new byte[]{9});
     try{e.toggle(a,false);fail();}catch(IOException expected){}
     assertArrayEquals(new byte[]{9},Files.readAllBytes(target));assertTrue(e.list(false).contains(a));
     Files.write(target,new byte[]{1});e.toggle(a,false);assertFalse(Files.exists(target));
   }finally{ModEngine.deleteTree(base);}
 }
 @Test public void externalCleoAndBackup()throws Exception{
   Path base=Files.createTempDirectory("gmm-aml");try{
     GamePaths g=make(base);ModEngine e=g.engine("2.10");Files.write(g.cleo.resolve("sample.csi"),new byte[]{5});
     AmlExternal ext=new AmlExternal(e);assertEquals(1,ext.list().size());ext.toggle("CLEO · sample.csi",false);assertFalse(Files.exists(g.cleo.resolve("sample.csi")));
     ext.toggle("CLEO · sample.csi",true);assertArrayEquals(new byte[]{5},Files.readAllBytes(g.cleo.resolve("sample.csi")));
     String id=e.install(plan(e,"B","configs/test.ini",(byte)7));ByteArrayOutputStream out=new ByteArrayOutputStream();ModBackup.exportMods(e,out);
     ModBackup.restore(e,new ByteArrayInputStream(out.toByteArray()));assertEquals(1,e.list(true).size());assertTrue(e.list(false).contains(id));
   }finally{ModEngine.deleteTree(base);}
 }
}
