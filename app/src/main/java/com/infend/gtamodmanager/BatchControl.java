package com.infend.gtamodmanager;
import java.io.*;
/** Cooperative pause/stop at safe boundaries, never inside a mod transaction. */
final class BatchControl {
 private boolean paused,stopped,sealed;
 synchronized boolean pause(){if(sealed||stopped)return false;paused=!paused;notifyAll();return paused;}
 synchronized void stop(){if(!sealed){stopped=true;paused=false;notifyAll();}}
 synchronized boolean checkpoint()throws IOException{
   try{while(paused&&!stopped)wait();}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new IOException("Очередь прервана",ex);}
   return !stopped;
 }
 synchronized boolean seal()throws IOException{if(!checkpoint())return false;sealed=true;return true;}
 synchronized boolean stopped(){return stopped;}
}
