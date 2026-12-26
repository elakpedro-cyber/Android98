package org.neo98.android;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

public class IsoImportTest {
    static int checks;
    static void check(boolean test,String what){if(!test) throw new AssertionError(what);++checks;}
    static void reject(byte[] data, File target, boolean cancel) throws IOException {
        try { IsoImport.copy(new ByteArrayInputStream(data),target,new AtomicBoolean(cancel),null); throw new AssertionError("accepted invalid ISO"); }
        catch(IOException expected){++checks;}
    }
    public static void main(String[] args) throws Exception {
        // Synthetic placeholders, not real license keys or Windows media.
        String placeholder="AAAAA-BBBBB-CCCCC-DDDDD-EEEEE";
        check(placeholder.equals(IsoImport.normalizeKey("aaaaa bbbbb ccccc ddddd eeeee")),"normalization");
        check(placeholder.equals(IsoImport.normalizeKey("AAAAABBBBBCCCCCDDDDDEEEEE")),"compact normalization");
        check(IsoImport.normalizeKey("not a key")==null,"invalid key length");
        check(IsoImport.normalizeKey("AAAAA-BBBBB-CCCCC-DDDDD-EEEE!") == null,"invalid character");
        check(!IsoImport.redact("error "+placeholder).contains(placeholder),"redact hyphenated placeholder");
        check(!IsoImport.redact("AAAAABBBBBCCCCCDDDDDEEEEE").contains("AAAAA"),"redact compact placeholder");
        byte[] iso=new byte[18*2048]; int p=16*2048;
        iso[p]=1; iso[p+1]=67; iso[p+2]=68; iso[p+3]=48; iso[p+4]=48; iso[p+5]=49; iso[p+6]=1;
        File base=Files.createTempDirectory("neo98-iso-test").toFile();
        try {
            File target=new File(base,"sample.iso");
            IsoImport.copy(new ByteArrayInputStream(iso),target,new AtomicBoolean(false),null);
            check(Arrays.equals(iso,Files.readAllBytes(target.toPath())),"copy exact");
            byte[] eltorito=iso.clone(); eltorito[p]=0; System.arraycopy(iso,p,eltorito,p+2048,7);
            IsoImport.copy(new ByteArrayInputStream(eltorito),target,new AtomicBoolean(false),null);
            check(Arrays.equals(eltorito,Files.readAllBytes(target.toPath())),"descriptor sequence");
            reject(new byte[20],target,false);
            reject(new byte[18*2048],target,false);
            reject(iso,target,true);
            File fakeDrive=new File(base,"drive_c"); new File(fakeDrive,"WINDOWS").mkdirs();
            check(!GuestImport.isPreparedTree(fakeDrive),"missing sidecar not ready");
            new File(fakeDrive,".neo98-index").createNewFile();
            check(GuestImport.isPreparedTree(fakeDrive),"prepared sidecar accepted");
        } finally { GuestImport.deleteTree(base); }
        System.out.println("Passed "+checks+" ISO workflow checks");
    }
}
