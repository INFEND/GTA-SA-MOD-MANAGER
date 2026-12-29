package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class DownloadSnapshotTest {
 @Test public void inputs()throws Exception{assertEquals("skin.zip",ModDownloads.archiveName("skin.zip"));assertTrue(ModDownloads.signature(new byte[]{80,75,3,4},"zip"));assertFalse(ModDownloads.signature("<html>".getBytes(),"zip"));assertEquals("example.com",ModDownloads.url("https://example.com/a.zip").getHost());for(String s:new String[]{"http://example.com","https://user@example.com","https://example.com:8080"})try{ModDownloads.url(s);fail();}catch(IOException expected){}}
 @Test public void snapshot()throws Exception{Path r=Files.createTempDirectory("gmm-snapshot");try{Files.createDirectories(r.resolve("modloader/.data"));Files.write(r.resolve("modloader/.data/config.ini"),new byte[]{1,2});Files.createDirectory(r.resolve("GMM-staging"));Files.write(r.resolve("GMM-staging/tmp.dff"),new byte[]{5});List<GameSnapshot.Entry> entries=GameSnapshot.scan(Map.of("GTASA",r));assertEquals(1,entries.size());ByteArrayOutputStream b=new ByteArrayOutputStream();GameSnapshot.write(entries,b);try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(b.toByteArray()))){assertEquals("GMM-SNAPSHOT.txt",z.getNextEntry().getName());assertEquals("GTASA/modloader/.data/config.ini",z.getNextEntry().getName());assertArrayEquals(new byte[]{1,2},z.readAllBytes());}Files.write(r.resolve("modloader/.data/config.ini"),new byte[]{9});try{GameSnapshot.write(entries,new ByteArrayOutputStream());fail();}catch(IOException expected){}}finally{ModEngine.deleteTree(r);}}
}
