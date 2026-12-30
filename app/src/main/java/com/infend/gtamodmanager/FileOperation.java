package com.infend.gtamodmanager;
/** Shared size limit and progress callback for local archive/file operations. */
final class FileOperation {
 static final long MAX_FILE=3900L*1024*1024;
 interface Progress {void step(String text);}
 private FileOperation(){}
}
