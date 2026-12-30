package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.zip.CRC32;
import org.apache.commons.compress.archivers.zip.*;
import com.android.apksig.ApkSigner;
import com.android.apksig.ApkVerifier;

/** Editing user-owned standalone APK copies; no APK code, manifest or signing bypass. */
final class ApkEditor {
 static final long MAX=3900L*1024*1024, KEY_MAX=4L*1024*1024;
 static final int MAX_ENTRIES=100000;
 interface Progress{void step(String text);}
 static final class Key {
   final PrivateKey privateKey;final X509Certificate cert;
   Key(PrivateKey k,X509Certificate c){privateKey=k;cert=c;}
 }
 static boolean allowed(String name){
   if(name==null||!GameSnapshot.safe(name))return false;
   String s=name.toLowerCase(Locale.ROOT),ext=ModEngine.extension(s);
   if(!s.startsWith("assets/")&&!s.startsWith("res/raw/")&&!s.startsWith("res/raw-")&&!ext.equals("img"))return false;
   if(s.startsWith("lib/")||s.startsWith("meta-inf/")||s.contains("/../")||Set.of("dex","so","jar","apk","exe","dll","asi","xml","arsc","pem","pk8","jks","p12","bks","class").contains(ext))return false;
   return !s.endsWith("/")&&!s.startsWith("androidmanifest");
 }
 static boolean signingEntry(String n){
   String u=n.toUpperCase(Locale.ROOT);
   if(!u.startsWith("META-INF/"))return false;
   String leaf=u.substring(9);
   return !leaf.contains("/")&&(leaf.equals("MANIFEST.MF")||leaf.endsWith(".SF")||leaf.endsWith(".RSA")||leaf.endsWith(".DSA")||leaf.endsWith(".EC")||leaf.startsWith("SIG-"));
 }
 static Key readKey(InputStream in,String format,char[] password,String alias,char[] keyPassword)throws Exception{
   ByteArrayOutputStream data=new ByteArrayOutputStream();ArchiveSupport.copy(in,data,KEY_MAX);
   byte[] bytes=data.toByteArray();
   try{
     KeyStore ks=KeyStore.getInstance(format);ks.load(new ByteArrayInputStream(bytes),password);
     if(alias.trim().isEmpty()){List<String> names=new ArrayList<>();Enumeration<String> aliases=ks.aliases();while(aliases.hasMoreElements()){String a=aliases.nextElement();if(ks.isKeyEntry(a))names.add(a);}if(names.size()!=1)throw new IOException("Укажи alias ключа (найдено: "+names.size()+")");alias=names.get(0);}
     java.security.Key k=ks.getKey(alias,keyPassword.length==0?password:keyPassword);java.security.cert.Certificate cert=ks.getCertificate(alias);
     if(!(k instanceof PrivateKey)||!(cert instanceof X509Certificate))throw new IOException("Нет закрытого ключа и сертификата X.509");
     return new Key((PrivateKey)k,(X509Certificate)cert);
   }finally{Arrays.fill(bytes,(byte)0);}
 }
 static byte[] verifiedCert(File apk)throws Exception{
   ApkVerifier.Result result=new ApkVerifier.Builder(apk).build().verify();
   if(!result.isVerified()||result.getSignerCertificates().size()!=1)throw new IOException("APK не прошёл проверку подписи или содержит несколько подписантов: "+result.getErrors());
   return result.getSignerCertificates().get(0).getEncoded();
 }
 static String fingerprint(byte[] cert)throws Exception{
   StringBuilder s=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(cert))s.append(String.format(Locale.ROOT,"%02X",b&255));return s.toString();
 }
 static void requireCert(byte[] actual,byte[] expected)throws IOException{if(!MessageDigest.isEqual(actual,expected))throw new IOException("Сертификат не совпадает. Нужен оригинальный закрытый ключ, которым подписана установленная GTA. APK не изменён.");}
 static List<String> entries(File apk)throws IOException{
   List<String> result=new ArrayList<>();
   try(ZipFile z=ZipFile.builder().setFile(apk).get()){Enumeration<ZipArchiveEntry> it=z.getEntries();int count=0;while(it.hasMoreElements()){ZipArchiveEntry e=it.nextElement();if(++count>MAX_ENTRIES)throw new IOException("Слишком много записей APK");if(!e.isDirectory()&&allowed(e.getName()))result.add(e.getName());}}
   result.sort(String.CASE_INSENSITIVE_ORDER);return result;
 }
 static void extract(File apk,String entry,File target)throws IOException{
   if(!allowed(entry))throw new IOException("Недопустимый ресурс");
   try(ZipFile z=ZipFile.builder().setFile(apk).get()){
     ZipArchiveEntry item=z.getEntry(entry);
     if(item==null||item.isDirectory()||item.getSize()<0||item.getSize()>MAX)throw new IOException("Ресурс отсутствует или слишком большой");
     try(InputStream in=z.getInputStream(item);OutputStream out=new FileOutputStream(target)){ArchiveSupport.copy(in,out,MAX);}
     if(target.length()!=item.getSize())throw new IOException("Размер ресурса не совпадает");
   }
 }
 static void verifyContent(File source,File candidate,Map<String,File> replacement,Progress progress)throws Exception{
   try(ZipFile original=ZipFile.builder().setFile(source).get();ZipFile output=ZipFile.builder().setFile(candidate).get()){
     Set<String> expected=new HashSet<>(),actual=new HashSet<>();
     Enumeration<ZipArchiveEntry> before=original.getEntries();int count=0;
     while(before.hasMoreElements()){
       ZipArchiveEntry e=before.nextElement();String name=e.getName();if(signingEntry(name))continue;
       if(!expected.add(name))throw new IOException("Повтор исходного пути");
       ZipArchiveEntry next=output.getEntry(name);if(next==null||next.isDirectory()!=e.isDirectory()||next.getMethod()!=e.getMethod())throw new IOException("Потеря или изменение структуры: "+name);
       File change=replacement.get(name);
       if(change==null){if(e.getSize()!=next.getSize()||e.getCrc()!=next.getCrc())throw new IOException("Нетронутый ресурс изменился: "+name);}
       else{
         if(change.length()!=next.getSize())throw new IOException("Размер замены не совпадает: "+name);
         MessageDigest md=MessageDigest.getInstance("SHA-256");try(InputStream in=output.getInputStream(next)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}
         if(!MessageDigest.isEqual(md.digest(),hash(change)))throw new IOException("Содержимое замены не совпадает: "+name);
       }
       if(++count%128==0)progress.step("Проверка содержимого · "+count);
     }
     Enumeration<ZipArchiveEntry> after=output.getEntries();while(after.hasMoreElements()){String n=after.nextElement().getName();if(!signingEntry(n)&&!actual.add(n))throw new IOException("Повтор пути результата");}
     if(!actual.equals(expected))throw new IOException("Набор ресурсов APK изменился");
   }
 }
 static void rewrite(File source,File unsigned,Map<String,File> replacement,Progress progress)throws IOException{
   if(replacement.isEmpty()||replacement.size()>MAX_ENTRIES)throw new IOException("Недопустимое количество ресурсов APK");
   Set<String> found=new HashSet<>(),seen=new HashSet<>();
   try(ZipFile z=ZipFile.builder().setFile(source).get();ZipArchiveOutputStream out=new ZipArchiveOutputStream(unsigned)){
     out.setUseZip64(Zip64Mode.Never);out.setLevel(1);
     Enumeration<ZipArchiveEntry> it=z.getEntriesInPhysicalOrder();int count=0;
     while(it.hasMoreElements()){
       ZipArchiveEntry old=it.nextElement();String name=old.getName();
       if(++count>MAX_ENTRIES||!seen.add(name))throw new IOException("Повтор имени или слишком много записей APK");
       if(signingEntry(name))continue;
       if(old.getMethod()!=ZipArchiveOutputStream.STORED&&old.getMethod()!=ZipArchiveOutputStream.DEFLATED)throw new IOException("Неподдерживаемое сжатие: "+name);
       File file=replacement.get(name);
       if(file==null){try(InputStream raw=z.getRawInputStream(old)){if(raw==null)throw new IOException("Не удалось прочитать: "+name);out.addRawArchiveEntry(new ZipArchiveEntry(old),raw);}}
       else{
         if(old.isDirectory()||!allowed(name)||!file.isFile()||file.length()<=0||file.length()>MAX)throw new IOException("Недопустимая замена: "+name);
         ZipArchiveEntry e=new ZipArchiveEntry(name);e.setMethod(old.getMethod());e.setTime(old.getTime());e.setSize(file.length());
         if(e.getMethod()==ZipArchiveOutputStream.STORED){CRC32 crc=new CRC32();try(InputStream in=new FileInputStream(file)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)crc.update(b,0,n);}e.setCrc(crc.getValue());e.setCompressedSize(file.length());e.setAlignment(4);}
         out.putArchiveEntry(e);try(InputStream in=new FileInputStream(file)){ArchiveSupport.copy(in,out,MAX);}out.closeArchiveEntry();found.add(name);
       }
       if(count%32==0)progress.step("Сборка APK · записей: "+count);
       if(unsigned.length()>MAX)throw new IOException("Размер APK превышает 3900 МиБ");
     }
     if(!found.equals(replacement.keySet()))throw new IOException("Не найдены все выбранные ресурсы");
   }
   if(unsigned.length()>MAX)throw new IOException("Размер APK превышает лимит");
 }
 static void sign(File unsigned,File signed,Key key,int minSdk)throws Exception{
   ApkSigner.SignerConfig cfg=new ApkSigner.SignerConfig.Builder("GMM",key.privateKey,List.of(key.cert)).build();
   new ApkSigner.Builder(List.of(cfg)).setInputApk(unsigned).setOutputApk(signed)
     .setMinSdkVersion(minSdk).setV1SigningEnabled(true).setV2SigningEnabled(true).setV3SigningEnabled(true).setV4SigningEnabled(false)
     .setOtherSignersSignaturesPreserved(false).setLibraryPageAlignmentBytes(16384).build().sign();
   if(signed.length()>MAX)throw new IOException("Подписанный APK превышает лимит");
   requireCert(verifiedCert(signed),key.cert.getEncoded());
 }
 static byte[] hash(File file)throws Exception{
   MessageDigest d=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] b=new byte[262144];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}return d.digest();
 }
 static File backupName(File source){return new File(source.getParentFile(),source.getName()+".gmm-backup-"+System.currentTimeMillis()+"-"+UUID.randomUUID().toString().substring(0,8)+".apk");}
 static File commit(File source,File candidate,byte[] initialHash,Progress p)throws Exception{
   if(!source.isFile()||!candidate.isFile()||!source.getCanonicalFile().equals(source)||!candidate.getCanonicalFile().equals(candidate)||!source.getParentFile().equals(candidate.getParentFile()))throw new IOException("Неверный путь APK");
   p.step("Проверка исходного APK");requireCert(hash(source),initialHash);
   File backup=backupName(source);
   try{Files.copy(source.toPath(),backup.toPath());if(!MessageDigest.isEqual(hash(backup),initialHash)||!MessageDigest.isEqual(hash(source),initialHash))throw new IOException("Исходный APK изменился; замена отменена");}
   catch(Exception ex){Files.deleteIfExists(backup.toPath());throw ex;}
   // No non-atomic fallback: the original remains if replacement cannot be committed.
   p.step("Атомарная замена APK");
   Files.move(candidate.toPath(),source.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
   return backup;
 }
}
