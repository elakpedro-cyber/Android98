package org.neo98.android;

enum InputProfile {
    DESKTOP("Desktop gestures"),
    DIRECT("Direct touch"),
    CURSOR("Cursor (trackpad)"),
    WASD("Game controls (WASD)"),
    ARROWS("Game controls (arrows)"),
    CUSTOM("Custom controls");
    final String label;
    InputProfile(String label){this.label=label;}
    boolean overlay(){return this==WASD||this==ARROWS||this==CUSTOM;}
    int up(){return this==ARROWS?38:'W';}
    int down(){return this==ARROWS?40:'S';}
    int left(){return this==ARROWS?37:'A';}
    int right(){return this==ARROWS?39:'D';}
    static InputProfile parse(String value,InputProfile fallback){
        if(value!=null)try{return valueOf(value);}catch(IllegalArgumentException ignored){}
        return fallback;
    }
}
