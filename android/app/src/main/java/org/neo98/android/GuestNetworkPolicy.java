package org.neo98.android;

import java.util.Locale;

/** WAN permission is a per-launch snapshot. Native LAN policy is independent and enabled automatically. */
final class GuestNetworkPolicy {
    static final boolean DEFAULT_ENABLED=false;
    private GuestNetworkPolicy(){}
    static boolean wanAllowedForRun(boolean preferred,boolean diagnostic,String exe){
        return preferred&&!diagnostic&&exe!=null&&!exe.isEmpty()&&!isBuiltInProbe(exe);
    }
    static boolean isBuiltInProbe(String exe){
        if(exe==null)return false;
        String path=exe.replace('\\','/').toUpperCase(Locale.ROOT);
        if(!path.startsWith("NEO98GPU/"))return false;
        switch(path.substring("NEO98GPU/".length())){
            case "DDRAWVID.EXE":case "D3D5HAL.EXE":case "D3D6HAL.EXE":
            case "D3D7HAL.EXE":case "D3D8HAL.EXE":case "D3D9HAL.EXE":
            case "GL11ICD.EXE":case "GDIHAL.EXE":case "INPUTPAD.EXE":case "LANCHECK.EXE":case "LANCHK15.EXE":case "LANCHK16.EXE":return true;
            default:return false;
        }
    }
}
