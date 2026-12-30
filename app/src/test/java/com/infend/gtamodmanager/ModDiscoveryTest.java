package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ModDiscoveryTest {
 @Test public void discoverNestedAndProtectOtherDownloads()throws Exception{
   Path root=Files.createTempDirectory("mod-discovery");try{
     Path download=Files.createDirectory(root.resolve("Download")),nested=Files.createDirectories(download.resolve("folder/subfolder")),work=Files.createDirectory(root.resolve("work"));
     Path library=Files.createDirectory(download.resolve("GTASAMODS"));Files.write(library.resolve("pack.zip"),new byte[]{42});
     byte[] inner=AutoRouterTest.archive(Map.of("models/emmet.dff",new byte[]{1}));
     Path pack=nested.resolve("pack.zip");Files.write(pack,AutoRouterTest.archive(Map.of("peds.zip",inner)));
     Path other=download.resolve("photos.zip");Files.write(other,AutoRouterTest.archive(Map.of("photo.jpg",new byte[]{2})));
     Files.write(nested.resolve("handling.cfg"),new byte[]{1,2});
     Files.write(download.resolve("random.cfg"),new byte[]{3});Files.write(download.resolve("unrelated.apk"),new byte[]{4});
     ModDiscovery.Result result=ModDiscovery.scan(download,work,s->{});
     assertEquals(2,result.moved);assertFalse(Files.exists(pack));assertTrue(Files.exists(library.resolve("pack (1).zip")));assertArrayEquals(new byte[]{42},Files.readAllBytes(library.resolve("pack.zip")));
     assertTrue(Files.exists(library.resolve("folder/subfolder/handling.cfg")));assertTrue(Files.exists(other));assertTrue(Files.exists(download.resolve("random.cfg")));assertTrue(Files.exists(download.resolve("unrelated.apk")));
     assertEquals(0,ModDiscovery.scan(download,work,s->{}).moved);
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void sortModes()throws Exception{
   Path root=Files.createTempDirectory("picker-sort");try{
     File a=root.resolve("a.rar").toFile(),b=root.resolve("b.zip").toFile();Files.write(a.toPath(),new byte[]{1,2});Files.write(b.toPath(),new byte[]{1});a.setLastModified(100000);b.setLastModified(200000);
     List<File> files=new ArrayList<>(List.of(b,a));files.sort(ArchivePicker.order(1,false));assertEquals(a,files.get(0));files.sort(ArchivePicker.order(2,false));assertEquals(b,files.get(0));files.sort(ArchivePicker.order(0,true));assertEquals(b,files.get(0));files.sort(ArchivePicker.order(3,false));assertEquals(a,files.get(0));
   }finally{ModEngine.deleteTree(root);}
 }
}
