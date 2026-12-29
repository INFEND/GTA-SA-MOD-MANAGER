package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class CleoTest {
 @Test public void manage()throws Exception{
   Path root=Files.createTempDirectory("gmm-cleo");
   try{Path game=Files.createDirectories(root.resolve("modloader/CLEO"));CleoManager m=new CleoManager(root);m.importFile("sample.csi",new ByteArrayInputStream(new byte[]{1,2,3}));assertEquals(1,m.state("sample.csi"));
      try{m.importFile("SAMPLE.CSI",new ByteArrayInputStream(new byte[]{2}));fail();}catch(IOException expected){}
      m.disable("sample.csi");assertEquals(0,m.state("sample.csi"));m.enable("sample.csi");assertEquals(1,m.state("sample.csi"));
      Files.write(game.resolve("sample.csi"),new byte[]{5});assertEquals(2,m.state("sample.csi"));try{m.remove("sample.csi");fail();}catch(IOException expected){}assertArrayEquals(new byte[]{5},Files.readAllBytes(game.resolve("sample.csi")));
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void rejectsNativeAndTraversal()throws Exception{for(String n:new String[]{"../a.csi","x.so","x.lua","x.asi"})try{CleoManager.name(n);fail();}catch(IOException expected){}}
}
