package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ImportAuditTest {
 static InputStream zip(String... names)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(b)){for(String n:names){z.putNextEntry(new ZipEntry(n));z.write(new byte[]{1,2,3});z.closeEntry();}}return new ByteArrayInputStream(b.toByteArray());}
 @Test public void cleoArchive()throws Exception{Path r=Files.createTempDirectory("gmm-batch");try{Files.createDirectories(r.resolve("modloader/CLEO"));CleoManager c=new CleoManager(r);assertEquals(2,c.importArchive("a.zip",zip("nested/menu.csi","lang/menu.fxt","readme.txt")).size());assertEquals(1,c.state("menu.csi"));try{c.importArchive("bad.zip",zip("new.csa","MENU.CSI"));fail();}catch(IOException expected){}assertFalse(c.list().contains("new.csa"));try{c.importArchive("bad.zip",zip("good.cs","bad.so"));fail();}catch(IOException expected){}assertFalse(c.list().contains("good.cs"));}finally{ModEngine.deleteTree(r);}}
 @Test public void conflictsAndDisable()throws Exception{Path r=Files.createTempDirectory("gmm-conflicts");try{Files.createDirectories(r.resolve("modloader/GMM_a"));Files.createDirectories(r.resolve("modloader/external"));Files.write(r.resolve("modloader/GMM_a/car.dff"),new byte[]{1});Files.write(r.resolve("modloader/external/CAR.DFF"),new byte[]{2});ModEngine m=new ModEngine(r);assertTrue(m.conflictAudit().contains("car.dff (2)"));m.disableManaged();assertTrue(Files.isDirectory(r.resolve("GMM-disabled/GMM_a")));assertTrue(Files.exists(r.resolve("modloader/external/CAR.DFF")));}finally{ModEngine.deleteTree(r);}}
 @Test public void elf()throws Exception{byte[] h=new byte[64];ByteBuffer b=ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);b.put(0,(byte)127);b.put(1,(byte)'E');b.put(2,(byte)'L');b.put(3,(byte)'F');b.put(4,(byte)2);b.put(5,(byte)1);b.put(6,(byte)1);b.putShort(16,(short)3);b.putShort(18,(short)183);b.putInt(20,1);b.putShort(52,(short)64);assertTrue(BinaryInspector.inspect(new ByteArrayInputStream(h)).contains("Архитектура подходит"));assertTrue(BinaryInspector.inspect(new ByteArrayInputStream(new byte[]{77,90,0,0})).contains("Windows"));}
}
