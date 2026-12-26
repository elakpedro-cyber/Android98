package org.neo98.android;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public class GuestImportTest {
    static int checks;
    static void assertTrue(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
        ++checks;
    }
    static byte[] archive(String... entries) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bytes)) {
            for (String name : entries) {
                z.putNextEntry(new ZipEntry(name));
                if (!name.endsWith("/")) z.write(new byte[]{77,90});
                z.closeEntry();
            }
        }
        return bytes.toByteArray();
    }
    static void reject(File base, byte[] zip, String name) throws IOException {
        File target = new File(base,name);
        try {
            GuestImport.extract(new ByteArrayInputStream(zip),target,null);
            throw new AssertionError("Accepted "+name);
        } catch (IOException desired) { ++checks; }
        finally { GuestImport.deleteTree(target); }
    }
    public static void main(String[] args) throws Exception {
        File base=Files.createTempDirectory("neo98-zip-tests").toFile();
        try {
            File root=GuestImport.extract(new ByteArrayInputStream(archive("WINDOWS/","WINDOWS/EXPLORER.EXE","PROGRAM FILES/App/demo.exe",".neo98-setup.json","WINDOWS/.sidecar")),new File(base,"valid"),null);
            assertTrue(root.getName().equals("valid"),"root tree");
            assertTrue(new File(root,".neo98-setup.json").isFile(),"root hidden sidecar preserved");
            assertTrue(new File(root,"WINDOWS/.sidecar").isFile(),"nested hidden sidecar preserved");
            assertTrue(GuestImport.listExecutables(root).equals(Arrays.asList("PROGRAM FILES/App/demo.exe","WINDOWS/EXPLORER.EXE")),"exe scan");
            root=GuestImport.extract(new ByteArrayInputStream(archive("drive_c/windows/","drive_c/windows/explorer.exe")),new File(base,"wrapped"),null);
            assertTrue(root.getName().equals("drive_c"),"wrapped tree");
            reject(base,archive("../escape.exe","WINDOWS/explorer.exe"),"traversal");
            reject(base,archive("a/../../escape.exe","WINDOWS/explorer.exe"),"nested traversal");
            reject(base,archive("a\\..\\..\\escape.exe","WINDOWS/explorer.exe"),"backslash traversal");
            reject(base,archive("/WINDOWS/explorer.exe"),"absolute path");
            reject(base,archive("C:/WINDOWS/explorer.exe"),"drive prefix");
            reject(base,archive("WINDOWS/explorer.exe","windows/other.exe"),"case conflict");
            reject(base,archive("WINDOWS/explorer.exe","WINDOWS/EXPLORER.EXE"),"case duplicate");
            reject(base,archive("some/thing.exe"),"not windows");
            reject(base,archive("a/WINDOWS/x.exe","b/WINDOWS/x.exe"),"ambiguous root");
            reject(base,new byte[]{0,1,2,3},"invalid archive");
            assertTrue(!new File(base,"escape.exe").exists(),"no escape");
            System.out.println("Passed "+checks+" GuestImport checks");
        } finally { GuestImport.deleteTree(base); }
    }
}

