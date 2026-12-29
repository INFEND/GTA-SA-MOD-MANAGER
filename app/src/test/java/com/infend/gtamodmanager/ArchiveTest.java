package com.infend.gtamodmanager;
import org.junit.Test;
import static org.junit.Assert.*;
import org.apache.commons.compress.archivers.sevenz.*;
import java.nio.file.*;
import java.io.*;
public class ArchiveTest {
 @Test public void sevenZip()throws Exception{
    Path root=Files.createTempDirectory("gmm7z");
    try{Files.createDirectory(root.resolve("modloader"));Path archive=root.resolve("sample.7z");
       try(SevenZOutputFile z=new SevenZOutputFile(archive.toFile())){SevenZArchiveEntry x=new SevenZArchiveEntry();x.setName("car.dff");z.putArchiveEntry(x);z.write(new byte[]{1,2,3});z.closeArchiveEntry();}
       ModEngine e=new ModEngine(root);try(InputStream in=Files.newInputStream(archive)){ModEngine.Plan p=ArchiveSupport.analyze(e,in,"sample.7z");assertTrue(p.canInstall());assertEquals("car.dff",p.files.get(0));e.discard(p);}
    }finally{ModEngine.deleteTree(root);}
 }
 @Test public void rejectsTraversal()throws Exception{try(java.util.zip.ZipOutputStream z=new java.util.zip.ZipOutputStream(new ByteArrayOutputStream())){ArchiveSupport.Writer w=new ArchiveSupport.Writer(z);try{w.start("../escape.dff",false,1);fail();}catch(IOException expected){}}}
 @Test public void versions(){assertTrue(Updates.newer("v0.2.0","0.1.0"));assertFalse(Updates.newer("v0.1.0","0.1.0"));assertFalse(Updates.newer("v0.1.9","0.2.0"));}
 @Test public void resumeRange(){assertTrue(Updates.validRange("bytes 50-99/100",50,100));assertFalse(Updates.validRange("bytes 0-99/100",50,100));assertFalse(Updates.validRange("bytes 50-98/100",50,100));assertFalse(Updates.validRange(null,50,100));}
 @Test public void pauseAndCancel()throws Exception{Updates.Control c=new Updates.Control();c.check();for(int n:new int[]{1,2}){c.action=n;try{c.check();fail();}catch(InterruptedIOException expected){}}}
}
