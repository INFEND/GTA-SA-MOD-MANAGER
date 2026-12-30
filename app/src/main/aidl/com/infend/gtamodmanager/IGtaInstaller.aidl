package com.infend.gtamodmanager;
import android.os.ParcelFileDescriptor;
interface IGtaInstaller {
 String installGta(in ParcelFileDescriptor apk, long size) = 0;
 void destroy() = 16777114;
}
