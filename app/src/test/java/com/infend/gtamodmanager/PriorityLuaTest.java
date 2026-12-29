package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class PriorityLuaTest {
 @Test public void priorities()throws Exception{List<String> orig=List.of("[Folder.Config]","Profile = Default","[Profiles.Default.Priority]","Other = 17","GMM_test = 22","[Profiles.Default.IgnoreMods]","Example");List<String> changed=ModPriority.edit(orig,"GMM_test",90);assertTrue(changed.contains("GMM_test = 90"));assertTrue(changed.contains("Other = 17"));assertTrue(changed.contains("Example"));assertFalse(changed.contains("GMM_test = 22"));assertTrue(ModPriority.edit(orig,"GMM_new",100).contains("GMM_new = 100"));}
 @Test public void lua()throws Exception{Path r=Files.createTempDirectory("lua-test");try{Files.createDirectories(r.resolve("Android/media/com.rockstargames.gtasa/monetloader"));Path g=Files.createDirectory(r.resolve("GTASA"));LuaManager m=new LuaManager(r,g);m.add("sample.lua",new ByteArrayInputStream("print('sample')".getBytes()));assertEquals(1,m.state("sample.lua"));m.disable("sample.lua");assertEquals(0,m.state("sample.lua"));m.enable("sample.lua");m.remove("sample.lua");assertTrue(m.list().isEmpty());}finally{ModEngine.deleteTree(r);}}
}
