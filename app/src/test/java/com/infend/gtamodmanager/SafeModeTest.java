package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class SafeModeTest {
 @Test public void roundTrip()throws Exception{
  Path r=Files.createTempDirectory("gmm-safe");try{Path gta=Files.createDirectories(r.resolve("GTASA/modloader/CLEO")).getParent().getParent();Files.createDirectories(r.resolve("Android/media/com.rockstargames.gtasa/monetloader"));ModEngine e=new ModEngine(gta);
   Files.createDirectory(e.mods.resolve("GMM_car"));Files.createDirectory(e.mods.resolve("external"));CleoManager c=new CleoManager(gta);c.importFile("a.csi",new ByteArrayInputStream(new byte[]{1}));LuaManager l=new LuaManager(r,gta);l.add("b.lua",new ByteArrayInputStream("print(1)".getBytes()));
   SafeMode s=new SafeMode(e,r);s.enter();assertTrue(s.pending());assertTrue(e.list(true).contains("GMM_car"));assertTrue(e.list(false).contains("external"));assertEquals(0,c.state("a.csi"));assertEquals(0,l.state("b.lua"));
   s.enter();s.restore();assertFalse(s.pending());assertTrue(e.list(false).contains("GMM_car"));assertEquals(1,c.state("a.csi"));assertEquals(1,l.state("b.lua"));
  }finally{ModEngine.deleteTree(r);}
 }
 @Test public void configRecovery()throws Exception{Path r=Files.createTempDirectory("gmm-config");try{Files.createDirectories(r.resolve("modloader/GMM_test"));ModEngine e=new ModEngine(r);String original="[Folder.Config]\nProfile = Default\n[Profiles.Default.Priority]\nGMM_test = 20\n";Files.write(e.mods.resolve("modloader.ini"),original.getBytes(java.nio.charset.StandardCharsets.UTF_8));ModPriority m=new ModPriority(e);m.set("GMM_test",90);assertTrue(new String(Files.readAllBytes(e.mods.resolve("modloader.ini")),java.nio.charset.StandardCharsets.UTF_8).contains("90"));m.restore(m.backups().get(0));assertEquals(original,new String(Files.readAllBytes(e.mods.resolve("modloader.ini")),java.nio.charset.StandardCharsets.UTF_8));}finally{ModEngine.deleteTree(r);}}
}
