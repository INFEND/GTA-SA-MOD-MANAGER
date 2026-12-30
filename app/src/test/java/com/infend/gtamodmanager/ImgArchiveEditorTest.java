package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ImgArchiveEditorTest {
 static File rw(Path dir,String name,int type,int len,int payload)throws IOException{
   File f=dir.resolve(name).toFile();byte[] raw=new byte[len];Arrays.fill(raw,(byte)payload);
   ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).putInt(type).putInt(len-12).putInt(0x1803ffff);
   Files.write(f.toPath(),raw);return f;
 }
 static ImgArchiveEditor.Plan plan(File f,File... input)throws IOException{
   List<RecursiveArchives.Item> items=new ArrayList<>();for(File x:input)items.add(new RecursiveArchives.Item("nested/"+x.getName(),x));
   return ImgArchiveEditor.plan(ImgArchiveEditor.inspect(f),items);
 }
 @Test public void bulkReplaceAndPartialAndFullRollback()throws Exception{
   Path dir=Files.createTempDirectory("img-editor-test");
   try{
     File source=dir.resolve("gta3.img").toFile();byte[] original=ImgAndVisualTest.img((byte)1,(byte)2);Files.write(source.toPath(),original);
     File car=rw(dir,"CAR.DFF",16,3000,7),ped=rw(dir,"ped.txd",22,72,8);
     ImgArchiveEditor.Plan p=plan(source,car,ped);assertEquals(Set.of("car.dff","ped.txd"),p.replacements.keySet());
     ImgArchiveEditor.Backup b=ImgArchiveEditor.apply(p,p.replacements.keySet(),()->{},s->{});
     assertArrayEquals(original,Files.readAllBytes(b.file.toPath()));
     assertEquals(1,ImgArchiveEditor.backups(source).size());
     ImgArchiveEditor.Snapshot now=ImgArchiveEditor.inspect(source);
     assertEquals(List.of("car.dff","ped.txd"),ImgArchiveEditor.differences(now,b,s->{}));
     ImgArchiveEditor.rollback(now,b,List.of("car.dff"),()->{},s->{});
     now=ImgArchiveEditor.inspect(source);assertEquals(List.of("ped.txd"),ImgArchiveEditor.differences(now,b,s->{}));
     ImgArchiveEditor.rollback(now,b,null,()->{},s->{});
     assertArrayEquals(original,Files.readAllBytes(source.toPath()));assertEquals(3,ImgArchiveEditor.backups(source).size());
   }finally{ModEngine.deleteTree(dir);}
 }
 @Test public void duplicateUnknownInvalidAndStaleSource()throws Exception{
   Path dir=Files.createTempDirectory("img-editor-plan");
   try{
     File f=dir.resolve("gta3.img").toFile();Files.write(f.toPath(),ImgAndVisualTest.img((byte)1,(byte)2));
     File car=rw(dir,"car.dff",16,128,7),dup=rw(dir,"CAR.DFF",16,128,8),bad=rw(dir,"ped.txd",16,64,1),unknown=rw(dir,"extra.dff",16,64,8);
     ImgArchiveEditor.Plan p=plan(f,car,dup,bad,unknown);assertTrue(p.replacements.isEmpty());assertEquals(3,p.skipped.size());
     ImgArchiveEditor.Plan valid=plan(f,car);byte[] modified=ImgAndVisualTest.img((byte)3,(byte)4);Files.write(f.toPath(),modified);
     try{ImgArchiveEditor.apply(valid,valid.replacements.keySet(),()->{},s->{});fail("stale source");}catch(IOException expected){}
     assertArrayEquals(modified,Files.readAllBytes(f.toPath()));assertTrue(ImgArchiveEditor.backups(f).isEmpty());
   }finally{ModEngine.deleteTree(dir);}
 }
 @Test public void guardFailureAndCorruptBackupNeverOverwrite()throws Exception{
   Path dir=Files.createTempDirectory("img-editor-guard");
   try{
     File f=dir.resolve("gta3.img").toFile();byte[] original=ImgAndVisualTest.img((byte)1,(byte)2);Files.write(f.toPath(),original);
     File car=rw(dir,"car.dff",16,128,7);ImgArchiveEditor.Plan p=plan(f,car);
     int[] calls={0};
     try{ImgArchiveEditor.apply(p,p.replacements.keySet(),()->{if(++calls[0]==2)throw new IOException("managed");},s->{});fail("guard");}catch(IOException expected){}
     assertArrayEquals(original,Files.readAllBytes(f.toPath()));
     ImgArchiveEditor.Backup b=ImgArchiveEditor.apply(p,p.replacements.keySet(),()->{},s->{});
     byte[] modified=Files.readAllBytes(f.toPath());Files.write(b.file.toPath(),ImgAndVisualTest.img((byte)9,(byte)8));
     try{ImgArchiveEditor.rollback(ImgArchiveEditor.inspect(f),b,null,()->{},s->{});fail("corrupt backup");}catch(IOException expected){}
     assertArrayEquals(modified,Files.readAllBytes(f.toPath()));
   }finally{ModEngine.deleteTree(dir);}
 }
}
