package org.neo98.android;
import java.io.*;
import java.util.*;

final class GameImport {
    private GameImport() {}
    private static File childCase(File root,String name) throws IOException {
        File[] files=root.listFiles();
        if(files==null) throw new IOException("Cannot inspect guest folder");
        File found=null;
        for(File f:files) if(f.getName().equalsIgnoreCase(name)) {
            if(found!=null) throw new IOException("Conflicting guest folder name");
            found=f;
        }
        return found;
    }
    static File install(InputStream stream,String original,File drive,File stage,
                        GuestImport.Progress progress)throws IOException {
        if(!GuestImport.isPreparedTree(drive)) throw new IOException("Install Windows first");
        if(original==null || original.indexOf('/')>=0 || original.indexOf((char)92)>=0)
            throw new IOException("Select a game EXE or ZIP");
        String lower=original.toLowerCase(Locale.ROOT);
        boolean zip=lower.endsWith(".zip"), exe=lower.endsWith(".exe");
        if(!zip && !exe) throw new IOException("Supported game package: EXE or ZIP");
        String name=original.substring(0,original.length()-4).toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9_-]","_");
        if(name.isEmpty())name="GAME";
        if(name.length()>40)name=name.substring(0,40);
        // Keep imports separate from Windows and existing games.
        File games=childCase(drive,"GAMES");
        if(games==null){games=new File(drive,"GAMES");if(!games.mkdir())throw new IOException("Cannot create C:/GAMES");}
        if(!games.isDirectory() || java.nio.file.Files.isSymbolicLink(games.toPath()) ||
           !games.getCanonicalPath().startsWith(drive.getCanonicalPath()+File.separator))
            throw new IOException("Unsafe C:/GAMES location");
        String unique=name;
        for(int n=2;childCase(games,unique)!=null;n++) {
            if(n>999)throw new IOException("Too many matching game folders");
            unique=name+"_"+n;
        }
        File destination=new File(games,unique);
        try {
            if(zip) GuestImport.extractGame(stream,stage,progress);
            else {
                if(!stage.mkdir())throw new IOException("Cannot create game staging");
                File output=new File(stage,name+".EXE");
                try(InputStream in=new BufferedInputStream(stream);OutputStream out=new BufferedOutputStream(new FileOutputStream(output))){
                    int a=in.read(),b=in.read();
                    if(a!='M'||b!='Z')throw new IOException("Not a DOS/Windows executable");
                    out.write(a);out.write(b);byte[] buf=new byte[65536];int n;long bytes=2;
                    while((n=in.read(buf))!=-1){
                        bytes+=n;
                        if(bytes>GuestImport.MAX_FILE || stage.getUsableSpace()<256L*1024*1024)
                            throw new IOException("Game exceeds storage limit");
                        out.write(buf,0,n);
                        if(progress!=null && bytes%(4L*1024*1024)<n)progress.update(1,bytes);
                    }
                }
            }
            if(GuestImport.listExecutables(stage).isEmpty())throw new IOException("No EXE files in package");
            if(childCase(games,unique)!=null || !stage.renameTo(destination))
                throw new IOException("Cannot safely commit game import");
            return destination;
        } finally { if(stage.exists()) GuestImport.deleteTree(stage); }
    }
}
