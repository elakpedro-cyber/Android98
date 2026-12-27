package org.neo98.android;

final class NativeBridge {
    private static Throwable loadError;
    static {
        try { System.loadLibrary("neo98_android"); }
        catch (Throwable e) { loadError = e; }
    }
    static boolean available() { return loadError == null; }
    static String failure() { return loadError == null ? "" : loadError.toString(); }
    static boolean installerAvailable() {
        if (!available()) return false;
        try { return nativeInstallerAvailable(); } catch (LinkageError e) { return false; }
    }
    static native boolean nativeInstallerAvailable();
    static native boolean nativeConfigureInstaller(String toolkitRoot,String nativeLibraryDir);
    static native int nativeInstall(String isoPath,String destinationDrive,String productKey,String outputDir);
    static native String nativeInstallStatus();
    static native void nativeCancelInstall();
    static native String nativeStatus();
    static native boolean nativeFexAvailable();
    static native boolean nativeSelectCpu(boolean fex);
    static native int nativeCpuSmoke();
    static native int nativeGpuSmoke();
    static native long nativeFrameInfo();
    static native long nativeCopyFrame(android.graphics.Bitmap bitmap,long last);
    static native long nativeCopyPixels(int[] pixels,int width,int height,long last);
    static native void nativeResetFrame();
    static native void nativeSetRefreshRate(float hz);
    static native long[] nativePerformanceStats();
    static native void nativeSetFastCursorEnabled(boolean enabled);
    static native long nativeCopyCursor(int[] argb,int[] state,long lastSerial);
    static native String nativeLanInfo();
    static native int nativeRunInteractive(String driveC, String guestExe, String outputDir,int width,int height,String sharedFolder,boolean wanEnabled,long lanNetworkHandle,boolean safeMode);
    static native void nativeStop();
    static native void nativePointer(int x, int y, int buttons);
    static native void nativeRelativePointer(int dx, int dy, int buttons);
    static native void nativeWheel(int units);
    static native void nativeKey(int vk, int character, boolean down);
    static native int nativeRun(String driveC, String guestExe, String outputDir);
}
