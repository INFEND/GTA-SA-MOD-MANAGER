package com.infend.gtamodmanager;
import java.nio.file.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class GarageMetadataTest {
 @Test public void modCategoryAndSizeShareOneInspection() throws Exception {
    Path root=Files.createTempDirectory("gmm-size");
    try{
      Files.write(root.resolve("body.dff"),new byte[25]);
      Path sub=Files.createDirectory(root.resolve("models"));
      Files.write(sub.resolve("body.txd"),new byte[43]);
      ModVisuals.Info info=ModVisuals.inspect(root,"Vehicles pack");
      assertEquals(2,info.category);
      assertEquals(68L,info.bytes);
      assertTrue(info.complete);
      assertEquals(info.category,ModVisuals.category(root,"Vehicles pack"));
    }finally{ModEngine.deleteTree(root);}
 }
}
