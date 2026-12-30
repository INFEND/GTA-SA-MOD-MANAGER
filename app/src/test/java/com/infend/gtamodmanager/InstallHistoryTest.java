package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class InstallHistoryTest {
 @Test public void packageRollbackAndBulk()throws Exception{
   Path root=Files.createTempDirectory("history-test");try{
     Path gta=Files.createDirectories(root.resolve("GTASA/modloader/CLEO")).getParent().getParent();ModEngine e=new ModEngine(gta);
     Files.createDirectory(e.mods.resolve("GMM_one"));Files.createDirectory(e.mods.resolve("GMM_two"));Files.createDirectory(e.mods.resolve("external"));
     CleoManager c=new CleoManager(gta);c.importFile("test.csi",new ByteArrayInputStream(new byte[]{1}));
     InstallHistory history=new InstallHistory(root.resolve("history"));history.save("mod.zip",List.of(new InstallHistory.Item("mod","GMM_one"),new InstallHistory.Item("cleo","test.csi")));
     InstallHistory.Receipt receipt=history.list().get(0);assertEquals("mod.zip",receipt.title);
     InstallHistory.change(e,root,receipt.items,false);assertTrue(e.list(true).contains("GMM_one"));assertTrue(e.list(false).contains("GMM_two"));assertTrue(e.list(false).contains("external"));assertEquals(0,c.state("test.csi"));
     InstallHistory.change(e,root,receipt.items,true);assertTrue(e.list(false).contains("GMM_one"));assertEquals(1,c.state("test.csi"));
     InstallHistory.trash(e,List.of(new InstallHistory.Item("mod","GMM_one"),new InstallHistory.Item("mod","GMM_two")));assertEquals(2,e.trashList().size());assertTrue(e.list(false).contains("external"));
   }finally{ModEngine.deleteTree(root);}
 }
}
