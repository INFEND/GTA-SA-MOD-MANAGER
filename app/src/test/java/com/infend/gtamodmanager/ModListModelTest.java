package com.infend.gtamodmanager;
import java.util.*;
import java.nio.file.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ModListModelTest {
 static List<String> names(ModListModel model){List<String> out=new ArrayList<>();for(ModListModel.Entry e:model.entries())out.add(e.name);return out;}
 @Test public void enabledAndDisabledShareOrderAndIdentity(){
   ModListModel model=new ModListModel();
   model.reconcile(List.of("Zulu","Bravo"),List.of("echo","alpha","Charlie"));
   assertEquals(List.of("alpha","Bravo","Charlie","echo","Zulu"),names(model));
   List<ModListModel.Entry> original=new ArrayList<>(model.entries());
   ModListModel.Entry bravo=original.get(1);assertFalse(bravo.disabled);
   model.reconcile(List.of("Zulu","alpha"),List.of("Bravo","echo","Charlie"));
   assertEquals(original,model.entries());assertTrue(bravo.disabled);assertFalse(original.get(0).disabled);
   model.reconcile(List.of("Bravo","Zulu"),List.of("alpha","Charlie","echo"));
   assertEquals(original,model.entries());assertFalse(bravo.disabled);
 }
 @Test public void filtersDoNotAffectOrdering(){
   ModListModel m=new ModListModel();m.reconcile(List.of("A","C"),List.of("B"));
   Map<String,List<String>> conflicts=Map.of("A",List.of("a"),"B",List.of("b"));
   assertEquals(List.of("A","B","C"),names(m));
   assertTrue(ModListModel.matchesState(m.entries().get(1),0,conflicts));
   assertFalse(ModListModel.matchesState(m.entries().get(1),1,conflicts));
   assertTrue(ModListModel.matchesState(m.entries().get(1),2,conflicts));
   assertFalse(ModListModel.matchesState(m.entries().get(1),3,conflicts));
   assertTrue(ModListModel.matchesState(m.entries().get(0),3,conflicts));
   assertFalse(ModListModel.matchesState(m.entries().get(2),3,conflicts));
 }
 @Test public void duplicateNamesAndCaseVariantsAreNotCollapsed(){
   ModListModel m=new ModListModel();m.reconcile(List.of("car","Car","dupe"),List.of("dupe","a"));
   assertEquals(List.of("a","Car","car","dupe","dupe"),names(m));
   ModListModel.Entry active=m.entries().get(3),off=m.entries().get(4);
   assertFalse(active.disabled);assertTrue(off.disabled);
   m.reconcile(List.of("dupe","Car"),List.of("car","a","dupe"));
   assertSame(active,m.entries().get(3));assertSame(off,m.entries().get(4));
   m.reconcile(List.of("Car"),List.of("dupe","car","a","b"));
   assertSame(off,m.entries().get(4));assertTrue(off.disabled);assertFalse(m.contains(active));
 }
 @Test public void actualModFolderTogglesKeepSameIdentity()throws Exception{
   Path root=Files.createTempDirectory("gmm-list-stability");
   try{
     Files.createDirectories(root.resolve("modloader/Beta"));
     Files.createDirectories(root.resolve("modloader/Zulu"));
     ModEngine e=new ModEngine(root);Files.createDirectories(e.disabled.resolve("Alpha"));
     ModListModel m=new ModListModel();m.reconcile(e.list(false),e.list(true));
     List<ModListModel.Entry> before=new ArrayList<>(m.entries());
     assertEquals(List.of("Alpha","Beta","Zulu"),names(m));
     ConflictGuard.moveState(e,"Beta",false);m.reconcile(e.list(false),e.list(true));
     assertEquals(before,m.entries());assertTrue(before.get(1).disabled);
     ConflictGuard.moveState(e,"Beta",true);m.reconcile(e.list(false),e.list(true));
     assertEquals(before,m.entries());assertFalse(before.get(1).disabled);
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void externalOwnershipChangesKeepUnchangedRows(){
   ModListModel m=new ModListModel();m.reconcile(List.of("AML · test.so","package"),List.of("Z"));
   ModListModel.Entry packageRow=m.entries().get(1),z=m.entries().get(2);
   m.reconcile(List.of("package"),List.of("Z"));
   assertSame(packageRow,m.entries().get(0));assertSame(z,m.entries().get(1));
   m.reconcile(List.of("AML · test.so"),List.of("package","Z"));
   assertSame(packageRow,m.entries().get(1));assertTrue(packageRow.disabled);assertSame(z,m.entries().get(2));
 }
}
