package com.infend.gtamodmanager;
import android.os.ParcelFileDescriptor;
interface IGtaSaves {
 String[] listSaves() = 0;
 ParcelFileDescriptor readSave(String name) = 1;
 void destroy() = 16777114;
}
