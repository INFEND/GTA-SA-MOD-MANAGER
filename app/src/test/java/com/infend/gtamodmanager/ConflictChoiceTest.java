package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ConflictChoiceTest {
 @Test public void mergeAndDisable()throws Exception{
   Path root=Files.createTempDirectory("conflict-choice");
   try{
     Path existing=Files.createDirectories(root.resolve("modloader/External"));Files.write(existing.resolve("car.dff"),new byte[]{1});
     ModEngine e=new ModEngine(root);AutoVersions v=new AutoVersions(e);
     AutoVersions.Outcome newMod=v.install("merge.zip",AutoVersionsTest.plan(e,(byte)2),hits->{assertEquals("External",hits.get(0).mod);return ConflictGuard.Choice.MERGE;});
     assertTrue(e.list(false).contains("External"));assertTrue(e.list(false).contains(newMod.id));
     Map<String,List<String>> audit=ConflictGuard.audit(e);assertTrue(audit.get("External").get(0).contains("car.dff"));assertTrue(audit.get(newMod.id).get(0).contains("External"));
     AutoVersions.Outcome newer=v.install("disable.zip",AutoVersionsTest.plan(e,(byte)3),hits->ConflictGuard.Choice.DISABLE);
     assertEquals(List.of(newer.id),e.list(false));assertTrue(e.list(true).containsAll(List.of("External",newMod.id)));assertTrue(ConflictGuard.audit(e).isEmpty());
     ConflictGuard.moveState(e,"External",true);assertTrue(ConflictGuard.audit(e).containsKey("External"));
     try{v.install("cancel.zip",AutoVersionsTest.plan(e,(byte)4),hits->ConflictGuard.Choice.CANCEL);fail();}catch(IOException expected){}
     assertEquals(2,e.list(false).size());
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void failureRestoresDisabledMod()throws Exception{
   Path root=Files.createTempDirectory("conflict-recovery");
   try{
     Path old=Files.createDirectories(root.resolve("modloader/External"));Files.write(old.resolve("car.dff"),new byte[]{1});ModEngine e=new ModEngine(root);
     ModEngine.Plan plan=AutoVersionsTest.plan(e,(byte)2);
     try(ConflictGuard.Decision d=ConflictGuard.decide(e,plan,null,hits->ConflictGuard.Choice.DISABLE)){assertFalse(e.list(false).contains("External"));}
     assertTrue(e.list(false).contains("External"));assertTrue(e.list(true).isEmpty());
   }finally{ModEngine.deleteTree(root);}
 }
}
