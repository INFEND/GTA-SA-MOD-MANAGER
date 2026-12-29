package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class BackupProfileTest {
 @Test public void copiesWithoutReplacing()throws Exception{Path root=Files.createTempDirectory("gmm-backup");try{Files.createDirectories(root.resolve("modloader/GMM_a"));Files.write(root.resolve("modloader/GMM_a/car.dff"),new byte[]{1,2,3});ModEngine e=new ModEngine(root);ByteArrayOutputStream b=new ByteArrayOutputStream();ModBackup.exportMods(e,b);ModBackup.restore(e,new ByteArrayInputStream(b.toByteArray()));assertEquals(1,e.list(true).size());assertEquals(1,e.list(false).size());assertArrayEquals(new byte[]{1,2,3},Files.readAllBytes(e.disabled.resolve(e.list(true).get(0)).resolve("car.dff")));}finally{ModEngine.deleteTree(root);}}
 @Test public void badZipNoChange()throws Exception{Path root=Files.createTempDirectory("gmm-bad-backup");try{Files.createDirectory(root.resolve("modloader"));ModEngine e=new ModEngine(root);ByteArrayOutputStream b=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(b)){z.putNextEntry(new ZipEntry(ModBackup.MARKER));z.closeEntry();z.putNextEntry(new ZipEntry("active/GMM_a/../../escape.dff"));z.write(1);z.closeEntry();}try{ModBackup.restore(e,new ByteArrayInputStream(b.toByteArray()));fail();}catch(IOException expected){}assertTrue(e.list(true).isEmpty());}finally{ModEngine.deleteTree(root);}}
 @Test public void profiles()throws Exception{Path root=Files.createTempDirectory("gmm-profile");try{Files.createDirectories(root.resolve("modloader/GMM_a"));Files.createDirectories(root.resolve("modloader/external"));ModEngine e=new ModEngine(root);Files.createDirectory(e.disabled.resolve("GMM_b"));ModProfiles p=new ModProfiles(e);p.save("Первый");e.toggle("GMM_a",false);e.toggle("GMM_b",true);p.apply("Первый");assertTrue(e.list(false).contains("GMM_a"));assertTrue(e.list(false).contains("external"));assertTrue(e.list(true).contains("GMM_b"));}finally{ModEngine.deleteTree(root);}}
}
