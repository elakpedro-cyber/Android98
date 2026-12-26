package org.neo98.android;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
public class GameImportTest {
    static int checks;
    static void check(boolean b){if(!b)throw new AssertionError(); ++checks;}
    static InputStream zip(String ...names)throws IOException{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(bytes)){for(String name:names){z.putNextEntry(new ZipEntry(name));z.write(new byte[]{'M','Z',1}); z.closeEntry();}}
        return new ByteArrayInputStream(bytes.toByteArray());
    }
    static void reject(File base,File drive,String... names)throws IOException{
        File stage=new File(base,"scratch");
        try{GameImport.install(zip(names),"bad.zip",drive,stage,null);throw new AssertionError("unsafe imported");}
        catch(IOException expected){check(!stage.exists());}
    }
    public static void main(String[] args)throws Exception {
        File base=Files.createTempDirectory("game-import-test").toFile();
        try {
            File drive=new File(base,"C");
            new File(drive,"WINDOWS").mkdirs();Files.write(new File(drive,".neo98-index").toPath(),new byte[]{1});
            File a=GameImport.install(zip("GAME.EXE","Data/test.dat"),"My Game.zip",drive,new File(base,"scratch"),null);
            check(new File(a,"GAME.EXE").isFile());check(new File(a,"Data/test.dat").isFile());
            File b=GameImport.install(zip("GAME.EXE"),"My Game.zip",drive,new File(base,"scratch"),null);
            check(!a.equals(b));check(new File(a,"Data/test.dat").isFile());
            reject(base,drive,"../WINDOWS/FILE.EXE");reject(base,drive,"C:/WINDOWS/STUFF.EXE");reject(base,drive,"GAME.EXE","game.exe");reject(base,drive,"Only.dat");
            File c=GameImport.install(new ByteArrayInputStream(new byte[]{'M','Z',1}),"demo.exe",drive,new File(base,"scratch"),null);
            check(new File(c,"DEMO.EXE").isFile());check(new File(drive,"WINDOWS").isDirectory());
            try{GameImport.install(new ByteArrayInputStream(new byte[]{1,2}),"bad.exe",drive,new File(base,"scratch"),null);throw new AssertionError();}catch(IOException good){check(!new File(base,"scratch").exists());}
            System.out.println("Passed "+checks+" GameImport checks");
        }finally{GuestImport.deleteTree(base);}
    }
}
