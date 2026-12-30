package com.infend.gtamodmanager;
import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.security.cert.*;
import java.security.spec.PKCS8EncodedKeySpec;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.util.*;
/** Persistent local key encrypted with a non-exportable Android Keystore AES key. */
final class WorkshopVault {
 static final String ALIAS="gmm-workshop-vault-v1";
 static File file(Context c){return new File(c.getNoBackupFilesDir(),"workshop-key.enc");}
 static SecretKey key(boolean create)throws Exception{
   KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);java.security.Key old=ks.getKey(ALIAS,null);
   if(old instanceof SecretKey)return (SecretKey)old;
   if(!create)throw new IOException("Ключ хранилища недоступен");
   KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
   generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());return generator.generateKey();
 }
 static void save(Context c,ApkEditor.Key k)throws Exception{
   byte[] privateBytes=k.privateKey.getEncoded();if(privateBytes==null)throw new IOException("Закрытый ключ не экспортируется из выбранного хранилища");
   byte[] plain=null;File tmp=null;
   try{
     ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(DataOutputStream d=new DataOutputStream(bytes)){d.writeUTF(k.privateKey.getAlgorithm());byte[] cert=k.cert.getEncoded();d.writeInt(cert.length);d.write(cert);d.writeInt(privateBytes.length);d.write(privateBytes);}plain=bytes.toByteArray();
     Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key(true));byte[] enc=cipher.doFinal(plain),iv=cipher.getIV();
     tmp=File.createTempFile("workshop-",".tmp",c.getNoBackupFilesDir());try(DataOutputStream out=new DataOutputStream(new FileOutputStream(tmp))){out.writeInt(1);out.writeInt(iv.length);out.write(iv);out.write(enc);}
     Files.move(tmp.toPath(),file(c).toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
   }finally{Arrays.fill(privateBytes,(byte)0);if(plain!=null)Arrays.fill(plain,(byte)0);if(tmp!=null)Files.deleteIfExists(tmp.toPath());}
 }
 static ApkEditor.Key load(Context c)throws Exception{
   File f=file(c);if(!f.isFile()||f.length()>1024*1024)throw new IOException("Сначала настрой оригинальный ключ APK в мастерской");
   byte[] plain=null,secret=null;
   try(DataInputStream in=new DataInputStream(new FileInputStream(f))){
     if(in.readInt()!=1)throw new IOException("Неизвестный формат ключа");int n=in.readInt();if(n!=12)throw new IOException("Некорректный IV");byte[] iv=new byte[n];in.readFully(iv);byte[] enc=in.readAllBytes();
     Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,iv));plain=cipher.doFinal(enc);
     try(DataInputStream d=new DataInputStream(new ByteArrayInputStream(plain))){String alg=d.readUTF();int len=d.readInt();if(len<=0||len>65536)throw new IOException("Сертификат повреждён");byte[] cert=new byte[len];d.readFully(cert);int k=d.readInt();if(k<=0||k>65536)throw new IOException("Ключ повреждён");secret=new byte[k];d.readFully(secret);if(d.read()!=-1)throw new IOException("Лишние данные");
       return new ApkEditor.Key(KeyFactory.getInstance(alg).generatePrivate(new PKCS8EncodedKeySpec(secret)),(X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(cert)));
     }
   }finally{if(plain!=null)Arrays.fill(plain,(byte)0);if(secret!=null)Arrays.fill(secret,(byte)0);}
 }
 static boolean configured(Context c){return file(c).isFile();}
 static void clear(Context c)throws Exception{Files.deleteIfExists(file(c).toPath());KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);ks.deleteEntry(ALIAS);}
}
