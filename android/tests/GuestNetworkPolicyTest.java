package org.neo98.android;

public final class GuestNetworkPolicyTest {
    private static int count;
    private static void check(boolean pass,String what){count++;if(!pass)throw new AssertionError(what);}
    public static void main(String[] args){
        String game="GAMES/DOOM/DOOM.EXE";
        check(!GuestNetworkPolicy.DEFAULT_ENABLED,"default disabled");
        check(!GuestNetworkPolicy.wanAllowedForRun(false,false,game),"ordinary launch WAN blocked by default");
        check(GuestNetworkPolicy.wanAllowedForRun(true,false,game),"opted-in game");
        check(!GuestNetworkPolicy.wanAllowedForRun(true,true,game),"explicit diagnostic WAN blocked");
        check(!GuestNetworkPolicy.wanAllowedForRun(true,false,null),"missing EXE");
        check(!GuestNetworkPolicy.wanAllowedForRun(true,false,""),"empty EXE");
        String[] probes={"DDRAWVID.EXE","D3D5HAL.EXE","D3D6HAL.EXE","D3D7HAL.EXE","D3D8HAL.EXE","D3D9HAL.EXE","GL11ICD.EXE","GDIHAL.EXE","INPUTPAD.EXE","LANCHECK.EXE","LANCHK15.EXE","LANCHK16.EXE"};
        for(String p:probes){
            check(!GuestNetworkPolicy.wanAllowedForRun(true,false,"NEO98GPU/"+p),"direct built-in probe WAN blocked "+p);
            check(GuestNetworkPolicy.isBuiltInProbe("neo98gpu\\"+p.toLowerCase(java.util.Locale.ROOT)),"case/separator "+p);
        }
        check(GuestNetworkPolicy.wanAllowedForRun(true,false,"NEO98GPU/NETCHECK.EXE"),"opted-in network test");
        check(!GuestNetworkPolicy.wanAllowedForRun(false,false,"NEO98GPU/NETCHECK.EXE"),"direct WAN-blocked network test");
        check(!GuestNetworkPolicy.wanAllowedForRun(true,true,"NEO98GPU/NETCHECK.EXE"),"explicit diagnostic flag still denies");
        check(GuestNetworkPolicy.wanAllowedForRun(true,false,"D:/Downloads/INPUTPAD.EXE"),"unrelated EXE not blocked");
        boolean preference=true;
        final boolean snapshot=GuestNetworkPolicy.wanAllowedForRun(preference,false,game);
        preference=false;
        check(snapshot&&!GuestNetworkPolicy.wanAllowedForRun(preference,false,game),"setting only affects next launch");
        System.out.println("Passed "+count+" Windows network opt-in and diagnostic isolation checks.");
    }
}
