package org.neo98.android;

import java.io.*;
import java.util.*;
import java.util.zip.*;

final class GuestImport {
    static final long MAX_BYTES = 12L * 1024 * 1024 * 1024;
    static final long MAX_FILE = 4L * 1024 * 1024 * 1024;
    static final int MAX_ENTRIES = 160000;
    interface Progress { void update(int count, long bytes); }

    private GuestImport() {}

    static File extract(InputStream source, File staging, Progress progress) throws IOException {
        return extractArchive(source,staging,progress,true,true);
    }
    static File extractToolkit(InputStream source,File staging,Progress progress) throws IOException {
        return extractArchive(source,staging,progress,false,false);
    }
    static File extractGame(InputStream source,File staging,Progress progress) throws IOException {
        return extractArchive(source,staging,progress,false,true);
    }
    private static File extractArchive(InputStream source, File staging, Progress progress, boolean windowsTree, boolean caseInsensitive) throws IOException {
        if (staging.exists() || !staging.mkdirs()) throw new IOException("Cannot create a new staging directory");
        String prefix = staging.getCanonicalPath() + File.separator;
        long total = 0;
        int count = 0;
        byte[] buf = new byte[65536];
        Set<String> entries = new HashSet<>();
        Map<String,String> spellings = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(source, 65536))) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (++count > MAX_ENTRIES) throw new IOException("ZIP has too many entries");
                String name = e.getName().replace('\\','/');
                if (name.endsWith("/")) name = name.substring(0, name.length()-1);
                if (name.isEmpty() || name.startsWith("/") || name.indexOf(':') >= 0 || name.indexOf('\0') >= 0)
                    throw new IOException("Unsafe ZIP path: " + name);
                String[] parts = name.split("/", -1);
                if (parts.length > 64 || name.length() > 2048) throw new IOException("ZIP path too deep");
                String partial = "";
                for (String part : parts) {
                    if (part.isEmpty() || part.equals(".") || part.equals("..") || part.length() > 255)
                        throw new IOException("Unsafe ZIP path: " + name);
                    partial = partial.isEmpty() ? part : partial + "/" + part;
                    String prior = spellings.putIfAbsent(caseInsensitive?partial.toLowerCase(Locale.ROOT):partial, partial);
                    if (prior != null && !prior.equals(partial)) throw new IOException("Case-conflicting ZIP path: " + name);
                }
                File dest = new File(staging, name);
                if (!dest.getCanonicalPath().startsWith(prefix)) throw new IOException("ZIP path escapes staging");
                if (!entries.add(caseInsensitive?name.toLowerCase(Locale.ROOT):name)) throw new IOException("Duplicate ZIP path: " + name);
                if (e.isDirectory()) {
                    if (zip.read() != -1) throw new IOException("ZIP directory contains data");
                    if (!dest.isDirectory() && !dest.mkdirs()) throw new IOException("Cannot create " + name);
                } else {
                    File parent = dest.getParentFile();
                    if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create " + parent.getName());
                    if (dest.exists()) throw new IOException("Conflicting ZIP path: " + name);
                    if (e.getSize() > MAX_FILE) throw new IOException("ZIP file too large: " + name);
                    long size = 0;
                    try (OutputStream out = new BufferedOutputStream(new FileOutputStream(dest))) {
                        int n;
                        while ((n = zip.read(buf)) != -1) {
                            size += n;
                            total += n;
                            if (size > MAX_FILE || total > MAX_BYTES) throw new IOException("ZIP exceeds extraction limit");
                            if (staging.getUsableSpace() < 256L*1024*1024) throw new IOException("Not enough free storage (256 MiB reserve)");
                            out.write(buf, 0, n);
                        }
                    }
                }
                zip.closeEntry();
                if (progress != null && count % 64 == 0) progress.update(count, total);
            }
        }
        if (count == 0) throw new IOException("ZIP is empty or invalid");
        File root = windowsTree ? findRoot(staging):staging;
        if (root == null) throw new IOException("ZIP must contain a Windows 98 drive C tree (WINDOWS directory at root or inside a single wrapper folder)");
        if (progress != null) progress.update(count, total);
        return root;
    }

    static boolean isPreparedTree(File root) {
        return root != null && root.isDirectory()
            && caseDir(root,"WINDOWS") != null
            && new File(root,".neo98-index").isFile();
    }

    static File findRoot(File staging) {
        if (caseDir(staging, "WINDOWS") != null) return staging;
        File[] children = staging.listFiles();
        if (children == null) return null;
        File found = null;
        for (File d : children) {
            if (d.isDirectory() && caseDir(d, "WINDOWS") != null) {
                if (found != null) return null;
                found = d;
            }
        }
        return found;
    }

    private static File caseDir(File dir, String name) {
        File[] children = dir.listFiles();
        if (children == null) return null;
        for (File f: children) if (f.isDirectory() && f.getName().equalsIgnoreCase(name)) return f;
        return null;
    }

    static void deleteTree(File f) throws IOException {
        if (!java.nio.file.Files.isSymbolicLink(f.toPath()) && f.isDirectory()) {
            File[] children = f.listFiles();
            if (children == null) throw new IOException("Cannot list previous staging directory");
            for (File c : children) deleteTree(c);
        }
        if ((f.exists() || java.nio.file.Files.isSymbolicLink(f.toPath())) && !f.delete()) throw new IOException("Cannot remove " + f.getName());
    }

    static List<String> listExecutables(File root) throws IOException {
        List<String> list = new ArrayList<>();
        Deque<File> queue = new ArrayDeque<>();
        queue.add(root);
        int count=0;
        String prefix = root.getCanonicalPath() + File.separator;
        while (!queue.isEmpty()) {
            File d = queue.removeFirst();
            File[] children = d.listFiles();
            if (children == null) continue;
            for (File f: children) {
                if (++count > MAX_ENTRIES) throw new IOException("Installed drive has too many entries");
                String canonical = f.getCanonicalPath();
                if (!canonical.startsWith(prefix)) continue;
                if (f.isDirectory()) queue.add(f);
                else if (f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".exe"))
                    list.add(canonical.substring(prefix.length()).replace(File.separatorChar, '/'));
            }
        }
        Collections.sort(list, String.CASE_INSENSITIVE_ORDER);
        return list;
    }
}





