package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.nio.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class RecoveryTest {
 @Test public void saves()throws Exception{Path r=Files.createTempDirectory("save-restore");try{Path dst=r.resolve("GTASAsf1.b");SaveRestore.restore(r,"GTASAsf1.b",new ByteArrayInputStream(new byte[]{1}),false);try{SaveRestore.restore(r,"GTASAsf1.b",new ByteArrayInputStream(new byte[]{2}),false);fail();}catch(IOException expected){}assertArrayEquals(new byte[]{1},Files.readAllBytes(dst));SaveRestore.restore(r,"GTASAsf1.b",new ByteArrayInputStream(new byte[]{2}),true);assertArrayEquals(new byte[]{2},Files.readAllBytes(dst));try(var p=Files.list(r)){Path old=p.filter(x->x.getFileName().toString().endsWith(".bak")).findFirst().orElseThrow();assertArrayEquals(new byte[]{1},Files.readAllBytes(old));}try{SaveRestore.restore(r,"../bad.b",new ByteArrayInputStream(new byte[]{3}),true);fail();}catch(IOException expected){}}finally{ModEngine.deleteTree(r);}}
 @Test public void nativeBackup()throws Exception{Path r=Files.createTempDirectory("native-backup");try{Files.createDirectory(r.resolve("modloader"));ModEngine e=new ModEngine(r);byte[] h=new byte[176];ByteBuffer b=ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);b.put(new byte[]{127,69,76,70,2,1,1});b.putShort(16,(short)3);b.putShort(18,(short)183);b.putInt(20,1);b.putLong(32,64);b.putShort(52,(short)64);b.putShort(54,(short)56);b.putShort(56,(short)2);b.putInt(64,1);b.putInt(120,2);NativeImport.installDisabled(e,"test.so",new ByteArrayInputStream(h));ByteArrayOutputStream o=new ByteArrayOutputStream();ModBackup.exportMods(e,o);ModBackup.restore(e,new ByteArrayInputStream(o.toByteArray()));assertEquals(2,e.list(true).size());}finally{ModEngine.deleteTree(r);}}
 @Test public void catalogValidation()throws Exception{assertEquals("a/b",GithubCatalog.repo("a/b"));assertTrue(GithubCatalog.query("cleo").contains("cleo"));try{GithubCatalog.repo("../x");fail();}catch(IOException expected){}}
}
