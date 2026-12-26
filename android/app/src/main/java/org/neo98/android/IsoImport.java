package org.neo98.android;

import java.io.*;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

final class IsoImport {
    private static final long MAX_ISO_BYTES=2L*1024*1024*1024;
    private static final long FREE_RESERVE=256L*1024*1024;
    private static final int SECTOR=2048;
    private static final Pattern KEY=Pattern.compile("(?i)\\b[A-Z0-9]{5}(?:[- ]?[A-Z0-9]{5}){4}\\b");
    interface Progress { void update(long copied); }
    private IsoImport() {}
    static String normalizeKey(CharSequence input) {
        String raw=input.toString().replace("-","").replaceAll("\\s+","").toUpperCase(Locale.ROOT);
        if (!raw.matches("[A-Z0-9]{25}")) return null;
        return raw.substring(0,5)+"-"+raw.substring(5,10)+"-"+raw.substring(10,15)+"-"+raw.substring(15,20)+"-"+raw.substring(20,25);
    }
    static String redact(String text) {
        if(text==null) return "";
        return KEY.matcher(text).replaceAll("[product key hidden]");
    }
    static void copy(InputStream in, File dest, AtomicBoolean canceled, Progress progress) throws IOException {
        byte[] chunk=new byte[65536];
        long total=0, last=0;
        try(InputStream source=new BufferedInputStream(in); OutputStream out=new BufferedOutputStream(new FileOutputStream(dest))) {
            int n;
            while((n=source.read(chunk))!=-1) {
                if(canceled.get()) throw new InterruptedIOException("Installation canceled");
                total+=n;
                if(total>MAX_ISO_BYTES) throw new IOException("ISO exceeds the 2 GiB import limit");
                if(dest.getParentFile().getUsableSpace()<FREE_RESERVE) throw new IOException("Not enough private storage");
                out.write(chunk,0,n);
                if(total-last>=4*1024*1024) { if(progress!=null) progress.update(total); last=total; }
            }
        }
        if(canceled.get()) throw new InterruptedIOException("Installation canceled");
        if(total<17L*SECTOR) throw new IOException("ISO image is too short");
        boolean valid=false;
        try(RandomAccessFile iso=new RandomAccessFile(dest,"r")) {
            // ISO9660 primary volume descriptor, allowing El Torito descriptors before it.
            for(int sector=16; sector<64 && (long)(sector+1)*SECTOR<=total; sector++) {
                iso.seek((long)sector*SECTOR);
                int type=iso.readUnsignedByte(); byte[] id=new byte[5]; iso.readFully(id);
                if(!java.util.Arrays.equals(id,new byte[]{67,68,48,48,49})) break;
                int version=iso.readUnsignedByte();
                if(type==1 && version==1) { valid=true; break; }
                if(type==255) break;
            }
        }
        if(!valid) throw new IOException("Selected file is not a valid ISO9660 image");
        if(progress!=null) progress.update(total);
    }
}
