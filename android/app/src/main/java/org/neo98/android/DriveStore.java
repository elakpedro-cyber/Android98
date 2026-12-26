package org.neo98.android;

import java.io.*;
import java.util.*;

final class DriveStore {
    private final File drive, journal, oldDrive, oldJournal, marker;
    DriveStore(File parent) {
        drive=new File(parent,"drive_c"); journal=new File(parent,"drive_c.registry");
        oldDrive=new File(parent,"drive_c.previous"); oldJournal=new File(parent,"drive_c.previous.registry");
        marker=new File(parent,".drive-promote");
    }
    private static void move(File from,File to) throws IOException {
        if(!from.renameTo(to)) throw new IOException("Cannot move "+from.getName()+" to "+to.getName());
    }
    private static void remove(File f) throws IOException {
        if(f.exists()) GuestImport.deleteTree(f);
    }
    void recover() throws IOException {
        if(marker.isFile()) {
            int flags;
            try(DataInputStream in=new DataInputStream(new FileInputStream(marker))) { flags=in.readUnsignedByte(); }
            if((flags&~3)!=0) throw new IOException("Invalid drive transaction marker");
            if(oldDrive.exists()) { remove(drive); move(oldDrive,drive); }
            else if((flags&1)==0) remove(drive);
            if(oldJournal.exists()) { remove(journal); move(oldJournal,journal); }
            else if((flags&2)==0) remove(journal);
            if(!marker.delete()) throw new IOException("Cannot clear drive transaction marker");
        } else {
            // Retain recovery compatibility with old ZIP-only builds.
            boolean recovered=!drive.exists() && oldDrive.exists();
            if(recovered) move(oldDrive,drive);
            else if(drive.exists()) remove(oldDrive);
            if(!journal.exists() && oldJournal.exists() && recovered) move(oldJournal,journal);
            else remove(oldJournal);
        }
    }
    void promote(File preparedDrive,File preparedJournal) throws IOException {
        recover();
        if(!GuestImport.isPreparedTree(preparedDrive)) throw new IOException("Missing prepared drive");
        if(preparedJournal!=null && !preparedJournal.isFile()) throw new IOException("Missing prepared registry journal");
        int flags=(drive.exists()?1:0)|(journal.exists()?2:0);
        try(FileOutputStream out=new FileOutputStream(marker)) { out.write(flags); out.getFD().sync(); }
        boolean committed=false;
        try {
            if(drive.exists()) move(drive,oldDrive);
            if(journal.exists()) move(journal,oldJournal);
            move(preparedDrive,drive);
            if(preparedJournal!=null) move(preparedJournal,journal);
            if(!marker.delete()) throw new IOException("Cannot commit drive transaction");
            committed=true;
        } finally {
            if(!committed) recover();
        }
        // The transaction is committed; previous-drive cleanup is best effort.
        try { remove(oldDrive); remove(oldJournal); } catch(IOException ignored) {}
    }
    static File findArchivedJournal(File staging,File imported) throws IOException {
        Set<String> seen=new HashSet<>();
        File found=null;
        File[] candidates={
            new File(staging,"drive_c.registry"),
            new File(imported,"drive_c.registry"),
            new File(imported.getParentFile(),imported.getName()+".registry")
        };
        String prefix=staging.getCanonicalPath()+File.separator;
        for(File f:candidates) {
            String path=f.getCanonicalPath();
            if(!path.startsWith(prefix) || !seen.add(path) || !f.isFile()) continue;
            if(found!=null) throw new IOException("ZIP contains ambiguous drive registry journals");
            found=f;
        }
        // The journal must be a sibling before promote renames the drive tree.
        if(found!=null && found.getCanonicalPath().startsWith(imported.getCanonicalPath()+File.separator)) {
            File sibling=new File(staging.getParentFile(),staging.getName()+".registry");
            if(sibling.exists()) throw new IOException("Registry staging conflict");
            move(found,sibling);
            return sibling;
        }
        return found;
    }
}

