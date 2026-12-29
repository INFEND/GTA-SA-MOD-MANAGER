package com.infend.gtamodmanager;
import java.io.*;
import java.nio.*;
final class BinaryInspector {
 static String inspect(InputStream in)throws IOException{
   byte[] h=in.readNBytes(64);
   if(h.length<4)throw new IOException("Файл слишком короткий");
   if(h[0]=='M'&&h[1]=='Z')return "PE/Windows (MZ): не является Android ELF. ASI/DLL нельзя установить напрямую.";
   if(h[0]!=127||h[1]!='E'||h[2]!='L'||h[3]!='F')return "Не ELF и не PE. Формат нативной библиотеки не подтверждён.";
   if(h.length<52)throw new IOException("Усечённый ELF");
   int cls=h[4]&255,order=h[5]&255;
   if((cls!=1&&cls!=2)||(order!=1&&order!=2)||h[6]!=1||cls==2&&h.length<64)throw new IOException("Некорректный ELF");
   ByteBuffer b=ByteBuffer.wrap(h).order(order==1?ByteOrder.LITTLE_ENDIAN:ByteOrder.BIG_ENDIAN);
   int type=b.getShort(16)&65535,machine=b.getShort(18)&65535,eh=b.getShort(cls==2?52:40)&65535;
   if(b.getInt(20)!=1||eh!=(cls==2?64:52))throw new IOException("Некорректный заголовок ELF");
   String arch=machine==183?"AArch64 (ARM64)":machine==40?"ARM (32 бит)":machine==62?"x86-64":machine==3?"x86":"e_machine="+machine;
   boolean candidate=cls==2&&order==1&&machine==183&&type==3;
   return "ELF"+(cls==2?"64":"32")+" · "+arch+"\nПорядок байтов: "+(order==1?"little-endian":"big-endian")+"\nТип: "+(type==3?"ET_DYN":type==2?"ET_EXEC":String.valueOf(type))+"\n"+(candidate?"Архитектура подходит ARM64, но ABI Android, зависимости, символы и версия GTA не подтверждены.":"Не соответствует базовым требованиям ARM64 Android .so.")+"\nТолько анализ заголовка; установка нативного кода заблокирована.";
 }
}
