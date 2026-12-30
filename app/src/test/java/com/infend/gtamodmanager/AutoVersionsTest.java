package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class AutoVersionsTest {
 static ModEngine.Plan plan(ModEngine e,byte value)throws IOException{
   Path stage=Files.createTempDirectory(e.staging,"revision-");ModEngine.Plan p=new ModEngine.Plan(stage,"pack");
   Files.write(stage.resolve("car.dff"),new byte[]{value});p.files.add("car.dff");return p;
 }
 @Test public void duplicateAndRevision()throws Exception{
   Path root=Files.createTempDirectory("versions");try{
     Files.createDirectory(root.resolve("modloader"));ModEngine e=new ModEngine(root);Files.createDirectory(e.mods.resolve("external"));
     AutoVersions v=new AutoVersions(e);AutoVersions.Outcome first=v.install("pack.zip",plan(e,(byte)1));
     AutoVersions.Outcome again=v.install("pack.zip",plan(e,(byte)1));assertFalse(again.changed);assertEquals(first.id,again.id);assertEquals(2,e.list(false).size());
     AutoVersions.Outcome next=v.install("pack.zip",plan(e,(byte)2));assertEquals(first.id,next.previous);assertTrue(e.list(true).contains(first.id));assertTrue(e.list(false).contains(next.id));assertTrue(e.list(false).contains("external"));
     assertArrayEquals(new byte[]{1},Files.readAllBytes(e.disabled.resolve(first.id).resolve("car.dff")));
     assertArrayEquals(new byte[]{2},Files.readAllBytes(e.mods.resolve(next.id).resolve("car.dff")));
     e.toggle(next.id,false);AutoVersions.Outcome enabled=v.install("pack.zip",plan(e,(byte)2));assertEquals(next.id,enabled.id);assertTrue(enabled.changed);
     Files.write(e.mods.resolve(next.id).resolve("car.dff"),new byte[]{9});try{v.install("pack.zip",plan(e,(byte)3));fail();}catch(IOException expected){}
     assertArrayEquals(new byte[]{9},Files.readAllBytes(e.mods.resolve(next.id).resolve("car.dff")));
   }finally{ModEngine.deleteTree(root);}
 }
}
