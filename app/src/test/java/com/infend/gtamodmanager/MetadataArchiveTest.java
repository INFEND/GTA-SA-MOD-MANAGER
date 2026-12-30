package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.apache.commons.compress.archivers.sevenz.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class MetadataArchiveTest {
 @Test public void pedsAndNestedMetadata()throws Exception{
   Path root=Files.createTempDirectory("peds-test");
   try{Path gta=Files.createDirectories(root.resolve("GTASA/modloader")).getParent();ModEngine engine=new ModEngine(gta);Path work=Files.createDirectory(root.resolve("stage"));
     byte[] model=new byte[16];ByteBuffer.wrap(model).order(ByteOrder.LITTLE_ENDIAN).putInt(16).putInt(4).putInt(0);
     byte[] nested=AutoRouterTest.archive(Map.of("Emmet/.nomedia",new byte[0],"Emmet/emmet.dff",model,"__MACOSX/._emmet.dff",new byte[]{1}));
     byte[] data=AutoRouterTest.archive(Map.of("wrapper/peds.zip",nested,".DS_Store",new byte[]{2},"Thumbs.db",new byte[]{3}));
     List<RecursiveArchives.Item> files=RecursiveArchives.unpack(work,new ByteArrayInputStream(data),"gtav-peds-pack.zip");
     assertEquals(1,files.size());assertEquals("emmet.dff",files.get(0).leaf());
     AutoRouter.Result result=new AutoRouter.Result();AutoRouter.installLoader(engine,root,"gtav-peds-pack.zip",files,false,result);
     assertEquals(1,result.active);assertEquals(0,result.skipped);assertTrue(Files.exists(engine.mods.resolve(engine.list(false).get(0)).resolve("emmet.dff")));
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void sevenZipMetadata()throws Exception{
   Path root=Files.createTempDirectory("7z-metadata");
   try{
     File archive=root.resolve("test.7z").toFile(),data=root.resolve("payload").toFile();Files.write(data.toPath(),new byte[]{1,2,3});
     try(SevenZOutputFile z=new SevenZOutputFile(archive)){
       for(String name:List.of("Emmet/.nomedia","Emmet/emmet.dff","__MACOSX/._emmet.dff")){SevenZArchiveEntry e=z.createArchiveEntry(data,name);z.putArchiveEntry(e);z.write(new byte[]{1,2,3});z.closeArchiveEntry();}
     }
     try(InputStream in=new FileInputStream(archive)){List<RecursiveArchives.Item> files=RecursiveArchives.unpack(root,in,"test.7z");assertEquals(1,files.size());assertEquals("emmet.dff",files.get(0).leaf());}
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void metadataStillRejectsTraversal()throws Exception{
   Path root=Files.createTempDirectory("bad-metadata");try{for(String bad:List.of("../.nomedia","__MACOSX/../../escape.dff","/x/.nomedia","C:/x/.nomedia")){try{RecursiveArchives.unpack(root,new ByteArrayInputStream(AutoRouterTest.archive(Map.of(bad,new byte[]{1}))),"bad.zip");fail(bad);}catch(IOException expected){}}}finally{ModEngine.deleteTree(root);}
 }
}
