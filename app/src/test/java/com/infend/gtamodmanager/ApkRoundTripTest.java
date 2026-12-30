package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;
import org.junit.Assume;
import static org.junit.Assert.*;
import com.android.apksig.ApkVerifier;

public class ApkRoundTripTest {
 @Test public void signedResourceRoundTrip()throws Exception{
   String apk=System.getenv("GMM_TEST_APK"),keyFile=System.getenv("GMM_TEST_KEY");
   Assume.assumeTrue(apk!=null&&keyFile!=null);
   Path p=Files.createTempDirectory("signed-roundtrip");
   try{
     ApkEditor.Key key;try(InputStream in=new FileInputStream(keyFile)){key=ApkEditor.readKey(in,"PKCS12","testpass".toCharArray(),"fixture",new char[0]);}
     File original=p.resolve("original.apk").toFile(),unsigned=p.resolve("unsigned.apk").toFile(),signed=p.resolve("result.apk").toFile(),replacement=p.resolve("replacement.bin").toFile();
     ApkEditor.sign(new File(apk),original,key,21);
     byte[] cert=ApkEditor.verifiedCert(original),hash=ApkEditor.hash(original);
     Files.write(replacement.toPath(),new byte[]{8,6,4,2});
     Map<String,File> changes=Map.of("assets/sample.dat",replacement);
     ApkEditor.rewrite(original,unsigned,changes,s->{});ApkEditor.sign(unsigned,signed,key,21);
     ApkEditor.verifyContent(original,signed,changes,s->{});
     ApkVerifier.Result verified=new ApkVerifier.Builder(signed).setMinCheckedPlatformVersion(21).setMaxCheckedPlatformVersion(35).build().verify();
     assertTrue(verified.getErrors().toString(),verified.isVerified());assertTrue(verified.isVerifiedUsingV1Scheme());assertTrue(verified.isVerifiedUsingV2Scheme());assertTrue(verified.isVerifiedUsingV3Scheme());
     assertArrayEquals(cert,ApkEditor.verifiedCert(signed));
     File backup=ApkEditor.commit(original,signed,hash,s->{});assertArrayEquals(hash,ApkEditor.hash(backup));
     assertArrayEquals(cert,ApkEditor.verifiedCert(original));
   }finally{ModEngine.deleteTree(p);}
 }
 @Test public void imgReplacementPreservesOtherSectors()throws Exception{
   Path p=Files.createTempDirectory("img-rebuild");try{
     File src=p.resolve("source.img").toFile(),dst=p.resolve("result.img").toFile(),replacement=p.resolve("new.dff").toFile();
     byte[] raw=new byte[6144];ByteBuffer b=ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);b.put(new byte[]{86,69,82,50}).putInt(2);
     b.position(8);b.putInt(1).putShort((short)1).putShort((short)0).put("car.dff".getBytes());
     b.position(40);b.putInt(2).putShort((short)1).putShort((short)0).put("other.txd".getBytes());Arrays.fill(raw,4096,6144,(byte)42);Files.write(src.toPath(),raw);
     byte[] model=new byte[3000];ByteBuffer.wrap(model).order(ByteOrder.LITTLE_ENDIAN).putInt(16).putInt(2988).putInt(0);Files.write(replacement.toPath(),model);
     ImgEditor.rebuild(src,dst,Map.of("car.dff",replacement),s->{});
     try(RandomAccessFile r=new RandomAccessFile(dst,"r")){List<ImgImport.Item> items=ImgImport.table(r);assertEquals(4096,items.get(0).size);assertEquals(6144,items.get(1).offset);byte[] got=new byte[2048];r.seek(items.get(1).offset);r.readFully(got);assertArrayEquals(Arrays.copyOfRange(raw,4096,6144),got);}
     assertArrayEquals(raw,Files.readAllBytes(src.toPath()));
   }finally{ModEngine.deleteTree(p);}
 }
}
