package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class RecoveryQueueTest {
 static void zip(File file,byte first,byte second)throws IOException{
   try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(file))){
     z.putNextEntry(new ZipEntry("assets/one.dat"));z.write(first);z.closeEntry();
     z.putNextEntry(new ZipEntry("assets/two.dat"));z.write(second);z.closeEntry();
     z.putNextEntry(new ZipEntry("classes.dex"));z.write(first);z.closeEntry();
   }
 }
 @Test public void restoreOnlySelectedEntry()throws Exception{
   Path dir=Files.createTempDirectory("resource-restore");
   try{
     File a=dir.resolve("new.apk").toFile(),b=dir.resolve("backup.apk").toFile(),result=dir.resolve("result.apk").toFile();zip(a,(byte)7,(byte)8);zip(b,(byte)1,(byte)2);
     assertEquals(List.of("assets/one.dat","assets/two.dat"),ApkResourceRecovery.different(a,b));
     Map<String,File> changes=ApkResourceRecovery.extractSelected(b,dir,List.of("assets/one.dat"));ApkEditor.rewrite(a,result,changes,s->{});ApkEditor.verifyContent(a,result,changes,s->{});
     try(ZipFile z=new ZipFile(result)){assertEquals(1,z.getInputStream(z.getEntry("assets/one.dat")).read());assertEquals(8,z.getInputStream(z.getEntry("assets/two.dat")).read());assertEquals(7,z.getInputStream(z.getEntry("classes.dex")).read());}
   }finally{ModEngine.deleteTree(dir);}
 }
 @Test public void pauseResumeAndStop()throws Exception{
   BatchControl control=new BatchControl();ExecutorService thread=Executors.newSingleThreadExecutor();
   try{
     assertTrue(control.pause());Future<Boolean> result=thread.submit(()->control.checkpoint());assertFalse(result.isDone());
     assertFalse(control.pause());assertTrue(result.get(2,TimeUnit.SECONDS));control.stop();assertFalse(control.checkpoint());assertFalse(control.seal());
     BatchControl finalStage=new BatchControl();assertTrue(finalStage.seal());finalStage.stop();assertFalse(finalStage.stopped());
   }finally{thread.shutdownNow();}
 }
}
