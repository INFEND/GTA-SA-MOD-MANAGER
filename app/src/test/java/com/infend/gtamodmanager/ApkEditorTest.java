package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ApkEditorTest {
 @Test public void rewriteAndRollback()throws Exception{
   Path dir=Files.createTempDirectory("apk-edit");try{
     File source=dir.resolve("game.apk").toFile(),candidate=dir.resolve("new.apk").toFile(),replacement=dir.resolve("new.img").toFile();
     try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(source))){for(String n:new String[]{"AndroidManifest.xml","assets/gta3.img","assets/other.dat","META-INF/OLD.SF"}){z.putNextEntry(new ZipEntry(n));z.write(n.getBytes());z.closeEntry();}}
     Files.write(replacement.toPath(),new byte[]{7,8,9});
     byte[] before=ApkEditor.hash(source);ApkEditor.rewrite(source,candidate,Map.of("assets/gta3.img",replacement),s->{});
     try(java.util.zip.ZipFile z=new java.util.zip.ZipFile(candidate)){assertArrayEquals(new byte[]{7,8,9},z.getInputStream(z.getEntry("assets/gta3.img")).readAllBytes());assertNotNull(z.getEntry("AndroidManifest.xml"));assertNull(z.getEntry("META-INF/OLD.SF"));}
     File backup=ApkEditor.commit(source,candidate,before,s->{});assertArrayEquals(before,ApkEditor.hash(backup));
   }finally{ModEngine.deleteTree(dir);}
 }
 @Test public void restrictedEntries()throws Exception{assertTrue(ApkEditor.allowed("assets/models/gta3.img"));assertFalse(ApkEditor.allowed("AndroidManifest.xml"));assertFalse(ApkEditor.allowed("assets/lib.so"));assertFalse(ApkEditor.allowed("assets/../x.img"));try{ApkEditor.requireCert(new byte[]{1},new byte[]{2});fail();}catch(IOException expected){}}
}
