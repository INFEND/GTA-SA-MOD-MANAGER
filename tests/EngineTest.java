package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
public class EngineTest {
 static byte[] zip(String... names)throws Exception{ByteArrayOutputStream b=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(b)){for(String n:names){z.putNextEntry(new ZipEntry(n));z.write(new byte[]{1,2,3});z.closeEntry();}}return b.toByteArray();}
 static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);System.out.println("PASS: "+msg);}
 static ModEngine.Plan read(ModEngine e,String... names)throws Exception{return e.analyze(new ByteArrayInputStream(zip(names)),"mod.zip");}
 public static void main(String[] args)throws Exception{Path root=Files.createTempDirectory("gmm-test");try{
   Path mods=Files.createDirectory(root.resolve("modloader"));Files.createDirectories(mods.resolve("Existing"));Files.write(mods.resolve("Existing/car.dff"),new byte[]{7});ModEngine e=new ModEngine(root);
   ModEngine.Plan p=read(e,"car.dff","car.txd","README.txt");check(p.canInstall()&&p.files.size()==2,"valid ZIP with docs skipped");check(p.conflicts.size()==1,"conflict detection");String id=e.install(p);check(Files.exists(mods.resolve(id+"/car.dff")),"installation");check(Files.readAllBytes(mods.resolve("Existing/car.dff"))[0]==7,"existing file untouched");e.toggle(id,false);check(!Files.exists(mods.resolve(id))&&e.list(true).contains(id),"disable outside loader");e.toggle(id,true);check(e.list(false).contains(id),"enable / rollback");
   for(String bad:new String[]{"../escape.dff","C:/escape.dff","/escape.dff","x/../../escape.dff","x/.data/a.dat"}){boolean refused=false;try{read(e,bad);}catch(IOException ex){refused=true;}check(refused,"reject path "+bad);}
   p=read(e,"Emmet/.nomedia","Emmet/car.dff","__MACOSX/._car.dff","folder/.DS_Store","Thumbs.db");check(p.canInstall()&&p.files.size()==1&&p.files.contains("Emmet/car.dff"),"ignore harmless archive metadata");e.discard(p);
   for(String bad:new String[]{"../.nomedia","__MACOSX/../../escape.dff","/folder/.nomedia"}){boolean refused=false;try{read(e,bad);}catch(IOException ex){refused=true;}check(refused,"reject malicious metadata path "+bad);}
   p=read(e,"car.dff","evil.so");check(!p.canInstall(),"block native plugin");e.discard(p);
   p=read(e,"main.scm","x.csi","x.asi");check(!p.canInstall()&&p.blocked.size()==3,"block unverified scripts");e.discard(p);
   boolean duplicate=false;try{read(e,"a.dff","A.DFF");}catch(IOException ex){duplicate=true;}check(duplicate,"reject case-insensitive duplicate");
   p=e.analyze(new ByteArrayInputStream(new byte[]{4,5}),"timecyc.dat");check(p.canInstall()&&p.warnings.size()==1,"single file with warning");e.discard(p);
   p=read(e,"Android/data/com.rockstargames.gtasa/files/a.dff");check(!p.canInstall(),"block whole game tree");e.discard(p);
   boolean unmanaged=false;try{e.toggle("Existing",false);}catch(IOException ex){unmanaged=true;}check(unmanaged,"protect unmanaged mod");
   check(!Files.exists(root.resolve("escape.dff")),"no path escape");
   e.remove(id,false);check(!e.list(false).contains(id)&&e.trashList().size()==1,"trash reversible");
   String restored=e.restoreTrash(e.trashList().get(0));check(restored.equals(id)&&e.list(true).contains(id),"restore disabled");
   e.toggle(id,true);check(Files.exists(mods.resolve(id+"/car.dff")),"restored files intact");
 }finally{ModEngine.deleteTree(root);}}
}
