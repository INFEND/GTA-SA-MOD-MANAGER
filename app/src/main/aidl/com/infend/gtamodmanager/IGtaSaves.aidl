package com.infend.gtamodmanager;
import android.os.ParcelFileDescriptor;
interface IGtaSaves {
 String[] listSaves() = 0;
 ParcelFileDescriptor readSave(String name) = 1;
 String restoreSave(String name, in ParcelFileDescriptor source, boolean replace) = 2;
 void destroy() = 16777114;
}
