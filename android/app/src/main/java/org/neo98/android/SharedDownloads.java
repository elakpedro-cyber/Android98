package org.neo98.android;

import android.content.ContentResolver;
import android.content.UriPermission;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.util.*;

/** Read-only, app-private mirror of one user-authorized Android document tree.
 * No general storage permission or server. A new copy replaces the old one only
 * after every selected document has been read successfully.
 */
final class SharedDownloads {
    static final long MAX_BYTES=8L*1024*1024*1024, MAX_FILE=4L*1024*1024*1024;
    static final int MAX_ENTRIES=120000;
    interface Progress { void update(int count,long bytes); }
    private final ContentResolver resolver;
    private final Progress progress;
    private final Set<String> visited=new HashSet<>();
    private int count=0;
    private long bytes=0;
    private long lastReported=0;
    private int lastCount=0;
    private SharedDownloads(ContentResolver resolver,Progress progress){this.resolver=resolver;this.progress=progress;}
    static boolean hasReadGrant(ContentResolver resolver,Uri tree){
        if(tree==null)return false;
        for(UriPermission p:resolver.getPersistedUriPermissions())
            if(tree.equals(p.getUri())&&p.isReadPermission())return true;
        return false;
    }
    static void validateName(String name)throws IOException{
        if(name==null||name.isEmpty()||name.equals(".")||name.equals("..")||name.length()>240||name.endsWith(".")||name.endsWith(" "))
            throw new IOException("Folder contains a filename not supported by Windows 98.");
        String folded=name.toLowerCase(Locale.ROOT);
        if(folded.startsWith(".neo98-")||folded.startsWith(".arm98-"))
            throw new IOException("Folder contains reserved Neo98 metadata.");
        for(int i=0;i<name.length();i++){
            char ch=name.charAt(i);
            if(ch<32||ch=='/'||ch=='\\'||ch==':'||ch=='*'||ch=='?'||ch=='"'||ch=='<'||ch=='>'||ch=='|')
                throw new IOException("Folder contains a filename not supported by Windows 98.");
        }
        String base=folded.split("\\.",2)[0];
        if(base.equals("con")||base.equals("prn")||base.equals("aux")||base.equals("nul")||base.matches("(com|lpt)[1-9]"))
            throw new IOException("Folder contains a reserved DOS filename.");
    }
    private void report(){
        if(progress!=null && (count-lastCount>=32||bytes-lastReported>=4L*1024*1024)){
            progress.update(count,bytes);lastCount=count;lastReported=bytes;
        }
    }
    private void directory(Uri tree,String id,File into,int depth) throws IOException {
        if(depth>64||!visited.add(id))throw new IOException("Invalid or cyclic document tree.");
        Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
        String[] columns={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE,Document.COLUMN_SIZE,Document.COLUMN_LAST_MODIFIED};
        Set<String> names=new HashSet<>();
        try(Cursor c=resolver.query(children,columns,null,null,null)){
            if(c==null)throw new IOException("Cannot read selected folder.");
            while(c.moveToNext()){
                if(++count>MAX_ENTRIES)throw new IOException("Folder contains too many files.");
                String child=c.getString(0),name=c.getString(1),mime=c.getString(2);
                validateName(name);
                if(!names.add(name.toLowerCase(Locale.ROOT)))throw new IOException("Folder contains case-conflicting filenames.");
                File target=new File(into,name);
                if(!target.getCanonicalPath().startsWith(into.getCanonicalPath()+File.separator))
                    throw new IOException("File outside shared folder.");
                if(Document.MIME_TYPE_DIR.equals(mime)){
                    if(!target.mkdir())throw new IOException("Cannot create shared folder.");
                    directory(tree,child,target,depth+1);
                } else {
                    if(!c.isNull(3)&&(c.getLong(3)>MAX_FILE||c.getLong(3)>MAX_BYTES-bytes))
                        throw new IOException("Shared folder exceeds size limit.");
                    Uri source=DocumentsContract.buildDocumentUriUsingTree(tree,child);
                    try(InputStream in=resolver.openInputStream(source); OutputStream out=new BufferedOutputStream(new FileOutputStream(target))){
                        if(in==null)throw new IOException("Cannot read selected file.");
                        byte[] buf=new byte[128*1024]; long length=0; int n;
                        while((n=in.read(buf))!=-1){
                            length+=n;bytes+=n;
                            if(length>MAX_FILE||bytes>MAX_BYTES)throw new IOException("Shared folder exceeds size limit.");
                            if(into.getUsableSpace()<256L*1024*1024)throw new IOException("Not enough storage.");
                            out.write(buf,0,n);report();
                        }
                    }
                    if(!c.isNull(4)&&c.getLong(4)>0)target.setLastModified(c.getLong(4));
                }
                report();
            }
        }
    }
    static void sync(ContentResolver resolver,Uri tree,File target,Progress progress)throws IOException{
        if(!hasReadGrant(resolver,tree))throw new IOException("Permission to the shared folder is missing.");
        if(!DocumentsContract.isTreeUri(tree))throw new IOException("A folder must be selected.");
        File parent=target.getParentFile();
        File stage=new File(parent,"shared-stage-"+UUID.randomUUID());
        File old=new File(parent,"shared-old-"+UUID.randomUUID());
        if(!stage.mkdir())throw new IOException("Cannot stage shared folder.");
        boolean moved=false,committed=false;
        try{
            SharedDownloads copier=new SharedDownloads(resolver,progress);
            copier.directory(tree,DocumentsContract.getTreeDocumentId(tree),stage,0);
            if(progress!=null)progress.update(copier.count,copier.bytes);
            if(target.exists()){
                if(!target.renameTo(old))throw new IOException("Cannot preserve previous shared folder.");
                moved=true;
            }
            if(!stage.renameTo(target))throw new IOException("Cannot replace shared folder.");
            committed=true;
        } finally{
            if(!committed&&moved&&!target.exists()&&!old.renameTo(target))
                throw new IOException("Could not restore previous shared folder.");
            if(stage.exists())try{GuestImport.deleteTree(stage);}catch(IOException ignored){}
            if(committed&&old.exists())try{GuestImport.deleteTree(old);}catch(IOException ignored){}
        }
    }
}
