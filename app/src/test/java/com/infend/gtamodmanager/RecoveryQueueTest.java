package com.infend.gtamodmanager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class RecoveryQueueTest {
 @Test public void pauseResumeAndStop()throws Exception{
   BatchControl control=new BatchControl();ExecutorService thread=Executors.newSingleThreadExecutor();
   try{
     assertTrue(control.pause());Future<Boolean> result=thread.submit(()->control.checkpoint());assertFalse(result.isDone());
     assertFalse(control.pause());assertTrue(result.get(2,TimeUnit.SECONDS));control.stop();assertFalse(control.checkpoint());assertFalse(control.seal());
     BatchControl finalStage=new BatchControl();assertTrue(finalStage.seal());finalStage.stop();assertFalse(finalStage.stopped());
   }finally{thread.shutdownNow();}
 }
}
