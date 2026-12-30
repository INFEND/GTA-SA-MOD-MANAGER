package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ConflictRecoveryTest {
 @Test public void protectsUnrelatedMod()throws Exception{
   Path root=Files.createTempDirectory("conflicts");try{
     Path existing=Files.createDirectories(root.resolve("modloader/External"));Files.write(existing.resolve("car.dff"),new byte[]{1});ModEngine e=new ModEngine(root);
     ModEngine.Plan same=AutoVersionsTest.plan(e,(byte)1);assertTrue(ConflictGuard.conflicts(e,same,null).isEmpty());
     ModEngine.Plan diff=AutoVersionsTest.plan(e,(byte)2);assertEquals(1,ConflictGuard.conflicts(e,diff,null).size());
     try{new AutoVersions(e).install("other.zip",diff);fail();}catch(IOException expected){}
     assertArrayEquals(new byte[]{1},Files.readAllBytes(existing.resolve("car.dff")));assertEquals(1,e.list(false).size());
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void staleWorkspaceAndLock()throws Exception{
   Path root=Files.createTempDirectory("workspace");try{
     Path stale=Files.createDirectory(root.resolve("auto-batch-123"));Files.write(stale.resolve("temp"),new byte[]{1});
     Files.createDirectory(root.resolve("keep"));
     try(BatchWorkspace w=BatchWorkspace.open(root)){assertEquals(1,w.cleaned);assertFalse(Files.exists(stale));assertTrue(Files.exists(root.resolve("keep")));try(BatchWorkspace other=BatchWorkspace.open(root)){fail();}catch(IOException expected){}}
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void diagnosticHints(){assertTrue(CrashHints.analyze("No handler or callme").contains("CLEO"));assertTrue(CrashHints.analyze("dlopen failed: undefined symbol").contains("Нативные"));assertTrue(CrashHints.analyze("").contains("не доказывает"));}
}
