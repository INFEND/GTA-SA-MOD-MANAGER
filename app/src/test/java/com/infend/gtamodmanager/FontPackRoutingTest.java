package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class FontPackRoutingTest {
 static byte[] text(String s){return s.getBytes(StandardCharsets.UTF_8);}
 static byte[] font(boolean otf){
   String[] tags={"cmap","head","maxp","name",otf?"CFF ":"glyf"};
   ByteBuffer b=ByteBuffer.allocate(12+16*tags.length+4*tags.length).order(ByteOrder.BIG_ENDIAN);
   b.putInt(otf?0x4f54544f:0x10000).putShort((short)tags.length).position(12);
   int off=12+16*tags.length;for(String tag:tags){b.put(text(tag)).putInt(0).putInt(off).putInt(4);off+=4;}return b.array();
 }
 static Map<String,byte[]> pack(){
   Map<String,byte[]> entries=new LinkedHashMap<>();
   for(String path:FontRoutes.NAMES.values())if(path.startsWith("files/Fonts/"))entries.put("INFEND_Fonts_RU/"+path.substring(6),font(ModEngine.extension(path).equals("otf")));
   entries.put("INFEND_Fonts_RU/Textures/Fonts/RussianFont.met",text("METRICS1\nRussianFont\n5\n32 0 0 17 52\n1040 1 1 20 52\n"));
   entries.put("INFEND_Fonts_RU/Textures/Fonts/RussianFont.png",XkiAutoInstallTest.png());
   entries.put("INFEND_Fonts_RU/data/fonts.dat",text("[TOTAL_FONTS]\n2\n"));
   for(String n:List.of("font1","font2","font1_sanltd","font2_sanltd"))entries.put("INFEND_Fonts_RU/"+n+".png",XkiAutoInstallTest.png());
   for(String n:List.of("dxt.dat","dxt.toc","dxt.tmb","txt"))entries.put("INFEND_Fonts_RU/texdb/sanltd_fonts/sanltd_fonts."+n,new byte[]{1,2,3});
   entries.put("CHECKS.json",text("{}"));
   for(String n:List.of("Nimbus-license.txt","Noto-license.txt","Oswald-OFL.txt"))entries.put("LICENSES/"+n,text("license"));
   entries.put("PREVIEW.png",XkiAutoInstallTest.png());entries.put("README_RU.txt",text("instructions"));
   return entries;
 }
 @Test public void exactReportedFontPackUpdatesPreviouslyInstalledRevision()throws Exception{
   Path root=Files.createTempDirectory("font-pack");try{
     GamePaths g=IfpRoutingTest.setup(root);XkiAutoInstallTest.loader(g);ModEngine e=g.engine("2.10");String title="GTA-SA-2.10-ARM64-INFEND-Fonts-RU-XkiLoader.zip";
     Map<String,byte[]> entries=pack();assertEquals(28,entries.size());
     // Reproduce the previous 0.6.20 ten-file plan, including the flattened Russian atlas.
     Path stage=Files.createTempDirectory(e.staging,"font-old-");ModEngine.Plan old=new ModEngine.Plan(stage,ModEngine.cleanName(title));Set<String> seen=new HashSet<>();
     for(var en:entries.entrySet()){
       String raw=en.getKey(),leaf=FontRoutes.leaf(raw).toLowerCase(Locale.ROOT),target=null;
       if(raw.startsWith("INFEND_Fonts_RU/")&&ModEngine.extension(raw).equals("png"))target="xkiloader/textures/"+leaf;
       else if(leaf.equals("fonts.dat"))target="xkiloader/"+AmlRoutes.xkiFolder(title)+"/data/fonts.dat";
       else if(raw.contains("/texdb/"))target="files/texdb/sanltd_fonts/"+leaf;
       if(target!=null){Path source=Files.createTempFile(root,"old-resource-",".bin");Files.write(source,en.getValue());AutoRouter.addAml(old,seen,target,source);Files.delete(source);}
     }
     assertEquals(10,old.files.size());String previous=new AutoVersions(e).install(title,old,null).id;
     AutoRouter.Result r=IfpRoutingTest.install(g,e,title,entries,null);assertEquals(r.report(),0,r.skipped);assertEquals(23,r.resources);assertEquals(13,r.externalFonts);assertEquals(6,r.ignored);
     assertTrue(e.list(true).contains(previous));assertEquals(1,e.list(false).size());
     assertTrue(Files.exists(g.files.resolve("Fonts/PRICEDOWNGTAVINT.TTF")));assertTrue(Files.exists(g.files.resolve("Textures/Fonts/RussianFont.met")));
     assertTrue(Files.exists(g.files.resolve("Textures/Fonts/RussianFont.png")));assertTrue(Files.exists(g.root.resolve("xkiloader/textures/russianfont.png")));
     assertFalse(Files.exists(g.root.resolve("xkiloader/textures/preview.png")));assertFalse(Files.exists(g.configs.resolve("CHECKS.json")));
     String id=r.installed.get(0).name;e.toggle(id,false);
     assertFalse(Files.exists(g.files.resolve("Fonts/PRICEDOWNGTAVINT.TTF")));assertFalse(Files.exists(g.files.resolve("Textures/Fonts/RussianFont.met")));assertFalse(Files.exists(g.root.resolve("xkiloader/textures/russianfont.png")));
     e.toggle(id,true);assertTrue(Files.exists(g.files.resolve("Fonts/PRICEDOWNGTAVINT.TTF")));
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void invalidMetricsRejectPairAndInvalidSfntIsNotInstalled()throws Exception{
   Path root=Files.createTempDirectory("font-invalid");try{
     GamePaths g=IfpRoutingTest.setup(root);XkiAutoInstallTest.loader(g);
     AutoRouter.Result r=IfpRoutingTest.install(g,g.engine("2.10"),"corrupt.zip",Map.of("Fonts/PRICEDOWNGTAVINT.TTF",new byte[]{1,2},"Textures/Fonts/RussianFont.png",XkiAutoInstallTest.png(),"Textures/Fonts/RussianFont.met",text("METRICS1\nRussianFont\n5\n32 0 0 100 100\n")),null);
     assertEquals(r.report(),3,r.skipped);assertEquals(0,r.active);
     assertFalse(Files.exists(g.files.resolve("Textures/Fonts/RussianFont.png")));
     assertFalse(Files.exists(g.root.resolve("xkiloader/textures/russianfont.png")));
   }finally{ModEngine.deleteTree(root);}
 }
 @Test public void explicitUnknownFontIsNotGuessed()throws Exception{
   assertNull(AmlRoutes.route("Fonts/some_random.ttf"));
   assertEquals("files/Fonts/HELVETICANEUELTCOM-MD.TTF",AmlRoutes.route("pack/Fonts/helveticaneueltcom-md.ttf"));
   assertEquals("files/Textures/Fonts/RussianFont.met",AmlRoutes.route("pack/Textures/Fonts/RussianFont.met"));
 }
}
