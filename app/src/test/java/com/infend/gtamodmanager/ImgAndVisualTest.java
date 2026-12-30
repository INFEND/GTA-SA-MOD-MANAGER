package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ImgAndVisualTest {
 static byte[] img(byte one,byte two){
   byte[] raw=new byte[6144];ByteBuffer b=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);b.put(new byte[]{86,69,82,50}).putInt(2);
   b.position(8);b.putInt(1).putShort((short)1).putShort((short)0).put("car.dff".getBytes());
   b.position(40);b.putInt(2).putShort((short)1).putShort((short)0).put("ped.txd".getBytes());
   Arrays.fill(raw,2048,4096,one);Arrays.fill(raw,4096,6144,two);return raw;
 }
 @Test public void restoreOneImgEntry()throws Exception{
   Path dir=Files.createTempDirectory("img-resource-restore");try{
     File current=dir.resolve("current.img").toFile(),backup=dir.resolve("backup.img").toFile(),result=dir.resolve("result.img").toFile();
     Files.write(current.toPath(),img((byte)7,(byte)8));Files.write(backup.toPath(),img((byte)1,(byte)2));
     assertEquals(List.of("car.dff","ped.txd"),ImgResourceRecovery.different(current,backup,s->{}));
     ImgResourceRecovery.restore(current,backup,result,List.of("car.dff"),s->{});
     assertArrayEquals(img((byte)1,(byte)8),Files.readAllBytes(result.toPath()));
     assertArrayEquals(img((byte)7,(byte)8),Files.readAllBytes(current.toPath()));
   }finally{ModEngine.deleteTree(dir);}
 }
 @Test public void inferredCategories(){assertEquals(1,ModVisuals.classify("GTA V Peds Pack",Set.of("dff","txd")));assertEquals(2,ModVisuals.classify("Vehicles Pack",Set.of("dff")));assertEquals(5,ModVisuals.classify("Animations",Set.of("ifp")));assertEquals(9,ModVisuals.classify("native",Set.of("so")));}
}
