package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class FinalToolsTest {
 @Test public void restoreMissingOnly()throws Exception{Path r=Files.createTempDirectory("snapshot-restore");try{Path source=Files.createDirectory(r.resolve("source")),target=Files.createDirectory(r.resolve("target")),stage=Files.createDirectory(r.resolve("stage"));Files.write(source.resolve("a.dff"),new byte[]{1});Files.write(source.resolve("b.dff"),new byte[]{2});Files.write(source.resolve("bad.so"),new byte[]{3});Files.write(target.resolve("a.dff"),new byte[]{7});ByteArrayOutputStream b=new ByteArrayOutputStream();GameSnapshot.write(GameSnapshot.scan(Map.of("GTASA",source)),b);SnapshotRestore.Plan p=SnapshotRestore.analyze(stage,Map.of("GTASA",target),new ByteArrayInputStream(b.toByteArray()));assertEquals(1,p.files.size());SnapshotRestore.restore(p);assertArrayEquals(new byte[]{7},Files.readAllBytes(target.resolve("a.dff")));assertArrayEquals(new byte[]{2},Files.readAllBytes(target.resolve("b.dff")));assertFalse(Files.exists(target.resolve("bad.so")));SnapshotRestore.discard(p);}finally{ModEngine.deleteTree(r);}}
 @Test public void img()throws Exception{Path r=Files.createTempDirectory("img-test");try{Files.createDirectory(r.resolve("modloader"));byte[] raw=new byte[4096];ByteBuffer b=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);b.put(new byte[]{86,69,82,50}).putInt(1).putInt(1).putShort((short)1).putShort((short)0).put("car.dff".getBytes());b.position(2048);b.putInt(16).putInt(4).putInt(0).putInt(42);ModEngine e=new ModEngine(r);ImgImport.importAssets(e,new ByteArrayInputStream(raw),"car.img");assertEquals(1,e.list(true).size());assertEquals(16,Files.size(e.disabled.resolve(e.list(true).get(0)).resolve("car.dff")));}finally{ModEngine.deleteTree(r);}}
 @Test public void nativeRejectAndCatalog()throws Exception{Path r=Files.createTempDirectory("native-test");try{Files.createDirectory(r.resolve("modloader"));ModEngine e=new ModEngine(r);try{NativeImport.installDisabled(e,"fake.so",new ByteArrayInputStream(new byte[]{1,2}));fail();}catch(IOException expected){}assertTrue(e.list(true).isEmpty());assertFalse(CatalogIndex.search("скины").isEmpty());assertTrue(CatalogIndex.search("zzzz").isEmpty());}finally{ModEngine.deleteTree(r);}}
}
