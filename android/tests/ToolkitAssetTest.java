package org.neo98.android;
import java.io.*;
import java.nio.file.*;
public class ToolkitAssetTest {
    public static void main(String[] args)throws Exception {
        if(args.length!=1)throw new IllegalArgumentException("installer asset path required");
        File temp=Files.createTempDirectory("neo98-toolkit-test").toFile();
        try {
            File extracted=GuestImport.extractToolkit(new FileInputStream(args[0]),new File(temp,"data"),null);
            String[] expected={"installer-links.tsv","neo98/tools/android_installer_preflight.py","neo98/tools/setup_win98.py"};
            for(String path:expected)if(!new File(extracted,path).isFile())throw new AssertionError("Missing "+path);
            System.out.println("Extracted packaged installer asset and validated "+expected.length+" required files");
        }finally{GuestImport.deleteTree(temp);}
    }
}
