package org.neo98.android;
import java.io.*;
import java.nio.file.*;
public class DriveStoreTest {
    static int checks;
    static void check(boolean success,String what) { if(!success)throw new AssertionError(what);++checks; }
    static File tree(File directory, String marker) throws IOException {
        if(!new File(directory,"WINDOWS").mkdirs()) throw new IOException("mkdir");
        Files.write(new File(directory,".neo98-index").toPath(), marker.getBytes("UTF-8"));
        return directory;
    }
    static File file(File name,String contents)throws IOException { Files.write(name.toPath(),contents.getBytes("UTF-8"));return name; }
    static String read(File name)throws IOException{return new String(Files.readAllBytes(name.toPath()),"UTF-8");}
    public static void main(String[]args)throws Exception {
        File parent=Files.createTempDirectory("neo98-registry-test").toFile();
        try {
            DriveStore store=new DriveStore(parent);
            File live=new File(parent,"drive_c"), journal=new File(parent,"drive_c.registry");
            File old=new File(parent,"drive_c.previous"), oldJournal=new File(parent,"drive_c.previous.registry");
            tree(live,"old");file(journal,"old-registry");
            File setup=new File(parent,"setup");setup.mkdirs();
            File incoming=tree(new File(setup,"drive_c"),"new"), incomingJournal=file(new File(setup,"drive_c.registry"),"new-registry");
            store.promote(incoming,incomingJournal);
            check(read(new File(live,".neo98-index")).equals("new"),"new drive");
            check(read(journal).equals("new-registry"),"new registry");
            check(!old.exists()&&!oldJournal.exists(),"backup cleared after commit");
            check(live.renameTo(old)&&journal.renameTo(oldJournal),"simulate interrupted replacement");
            tree(live,"incomplete");file(journal,"incomplete-registry");
            Files.write(new File(parent,".drive-promote").toPath(),new byte[]{3});
            store.recover();
            check(read(new File(live,".neo98-index")).equals("new"),"old drive restored");
            check(read(journal).equals("new-registry"),"old registry restored");
            check(!new File(parent,".drive-promote").exists(),"marker cleared");
            File zip=tree(new File(parent,"import"),"zip");
            file(new File(zip,"drive_c.registry"),"zip-registry");
            File found=DriveStore.findArchivedJournal(zip,zip);
            check(found.isFile()&&!new File(zip,"drive_c.registry").exists(),"journal staged as sibling");
            store.promote(zip,found);
            check(read(journal).equals("zip-registry"),"ZIP registry journal promoted");
            store.promote(tree(new File(parent,"another"),"legacy"),null);
            check(!journal.exists(),"old registry not retained for journal-less ZIP");
        }finally{GuestImport.deleteTree(parent);}
        System.out.println("Passed "+checks+" drive promotion/recovery checks");
    }
}
