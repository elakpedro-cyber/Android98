package org.neo98.android;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** A portable, immutable per-game touch control layout. No Android dependencies. */
final class ControlLayout {
    enum Kind {KEY,MOUSE,STICK}
    static final int MAX_CONTROLS=32, MIN_OPACITY=10, MAX_OPACITY=100;
    static final float MIN_SIZE=.07f, MAX_SIZE=.35f;
    private static final int MAX_ENCODED=16384;
    private static final String MAGIC="N98CTRL1";
    static final class Control {
        final String id,label;
        final Kind kind;
        final int code,opacity,up,down,left,right;
        final float x,y,size;
        Control(String id,Kind kind,String label,int code,float x,float y,float size,int opacity,
                int up,int down,int left,int right) {
            if(id==null||!id.matches("[A-Za-z0-9_-]{1,48}")||kind==null||!validLabel(label)
                    ||!unit(x)||!unit(y)||!Float.isFinite(size)||size<MIN_SIZE||size>MAX_SIZE
                    ||opacity<MIN_OPACITY||opacity>MAX_OPACITY)
                throw new IllegalArgumentException("Invalid control");
            if(kind==Kind.STICK) {
                if(code!=0||!key(up)||!key(down)||!key(left)||!key(right)
                        ||up==down||up==left||up==right||down==left||down==right||left==right)
                    throw new IllegalArgumentException("Invalid stick bindings");
            } else if((kind==Kind.KEY?!key(code):code!=1&&code!=2&&code!=4)
                    ||up!=0||down!=0||left!=0||right!=0)
                throw new IllegalArgumentException("Invalid button binding");
            this.id=id;this.kind=kind;this.label=label;this.code=code;
            this.x=x;this.y=y;this.size=size;this.opacity=opacity;
            this.up=up;this.down=down;this.left=left;this.right=right;
        }
        @Override public boolean equals(Object value) {
            if(!(value instanceof Control))return false;
            Control o=(Control)value;
            return id.equals(o.id)&&kind==o.kind&&label.equals(o.label)&&code==o.code
                &&Float.compare(x,o.x)==0&&Float.compare(y,o.y)==0&&Float.compare(size,o.size)==0
                &&opacity==o.opacity&&up==o.up&&down==o.down&&left==o.left&&right==o.right;
        }
        @Override public int hashCode(){return Objects.hash(id,kind,label,code,x,y,size,opacity,up,down,left,right);}
    }
    final List<Control> controls;
    ControlLayout(List<Control> controls) {
        if(controls==null||controls.size()>MAX_CONTROLS)throw new IllegalArgumentException("Too many controls");
        final ArrayList<Control> copy=new ArrayList<>(controls.size());
        final Set<String> ids=new HashSet<>();
        for(Control c:controls) {
            if(c==null||!ids.add(c.id))throw new IllegalArgumentException("Missing or duplicate control ID");
            copy.add(c);
        }
        this.controls=Collections.unmodifiableList(copy);
    }
    List<Control> controls(){return controls;}
    @Override public boolean equals(Object value){return value instanceof ControlLayout&&controls.equals(((ControlLayout)value).controls);}
    @Override public int hashCode(){return controls.hashCode();}
    private static boolean unit(float n){return Float.isFinite(n)&&n>=0&&n<=1;}
    private static boolean key(int code){return code>=1&&code<=255;}
    private static boolean validLabel(String label){
        if(label==null||label.isEmpty()||label.length()>32||label.trim().isEmpty())return false;
        for(int i=0;i<label.length();){
            char c=label.charAt(i);
            if(Character.isHighSurrogate(c)){
                if(i+1>=label.length()||!Character.isLowSurrogate(label.charAt(i+1)))return false;
            }else if(Character.isLowSurrogate(c))return false;
            int cp=label.codePointAt(i);
            if(Character.isISOControl(cp)||Character.getType(cp)==Character.LINE_SEPARATOR
                    ||Character.getType(cp)==Character.PARAGRAPH_SEPARATOR)return false;
            i+=Character.charCount(cp);
        }
        return true;
    }
    private static String encodeLabel(String label){
        return Base64.getUrlEncoder().withoutPadding().encodeToString(label.getBytes(StandardCharsets.UTF_8));
    }
    private static String decodeLabel(String encoded) throws CharacterCodingException {
        // 32 UTF-16 units require at most 96 UTF-8 bytes / 128 base64 chars.
        if(encoded.isEmpty()||encoded.length()>128)throw new IllegalArgumentException("Label size");
        return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(Base64.getUrlDecoder().decode(encoded))).toString();
    }
    String serialize(){
        StringBuilder out=new StringBuilder(MAGIC);
        for(Control c:controls){
            out.append('\n').append(c.id).append('|').append(c.kind).append('|').append(encodeLabel(c.label))
               .append('|').append(c.code).append('|').append(c.x).append('|').append(c.y).append('|')
               .append(c.size).append('|').append(c.opacity).append('|').append(c.up).append('|')
               .append(c.down).append('|').append(c.left).append('|').append(c.right);
        }
        return out.toString();
    }
    /** Invalid, oversized or unknown-version records never produce a partial layout. */
    static ControlLayout parse(String encoded){
        if(encoded==null||encoded.length()>MAX_ENCODED)return null;
        String[] rows=encoded.split("\\n",-1);
        if(rows.length<1||rows.length>MAX_CONTROLS+1||!MAGIC.equals(rows[0]))return null;
        try{
            ArrayList<Control> out=new ArrayList<>();
            for(int i=1;i<rows.length;++i){
                String[] a=rows[i].split("\\|",-1);
                if(a.length!=12)return null;
                out.add(new Control(a[0],Kind.valueOf(a[1]),decodeLabel(a[2]),Integer.parseInt(a[3]),
                    Float.parseFloat(a[4]),Float.parseFloat(a[5]),Float.parseFloat(a[6]),Integer.parseInt(a[7]),
                    Integer.parseInt(a[8]),Integer.parseInt(a[9]),Integer.parseInt(a[10]),Integer.parseInt(a[11])));
            }
            return new ControlLayout(out);
        }catch(IllegalArgumentException|CharacterCodingException invalid){return null;}
    }
    static float pixelSize(Control c,float width,float height){
        return Math.max(0,Math.min(width,height))*c.size;
    }
    static float centerX(Control c,float width,float height){
        float half=pixelSize(c,width,height)*.5f;
        return Math.max(half,Math.min(Math.max(half,width-half),c.x*width));
    }
    static float centerY(Control c,float width,float height){
        float half=pixelSize(c,width,height)*.5f;
        return Math.max(half,Math.min(Math.max(half,height-half),c.y*height));
    }
    private static Control button(String id,String label,Kind kind,int code,float x,float y,float size){
        return new Control(id,kind,label,code,x,y,size,75,0,0,0,0);
    }
    /** Existing game profiles keep all their former bindings. */
    static ControlLayout defaults(InputProfile profile){
        if(profile==null||!profile.overlay())return new ControlLayout(Collections.emptyList());
        boolean arrows=profile==InputProfile.ARROWS;
        List<Control> list=new ArrayList<>();
        list.add(button("up",arrows?"\u2191":"W",Kind.KEY,arrows?38:'W',.125f,.62f,.105f));
        list.add(button("left",arrows?"\u2190":"A",Kind.KEY,arrows?37:'A',.045f,.76f,.105f));
        list.add(button("down",arrows?"\u2193":"S",Kind.KEY,arrows?40:'S',.125f,.76f,.105f));
        list.add(button("right",arrows?"\u2192":"D",Kind.KEY,arrows?39:'D',.205f,.76f,.105f));
        list.add(button("shift","Shift",Kind.KEY,16,.045f,.90f,.105f));
        list.add(button("ctrl","Ctrl",Kind.KEY,17,.125f,.90f,.105f));
        list.add(button("space","Space",Kind.KEY,32,.84f,.76f,.12f));
        list.add(button("e","E",Kind.KEY,69,.93f,.76f,.12f));
        list.add(button("lmb","LMB",Kind.MOUSE,1,.84f,.90f,.12f));
        list.add(button("rmb","RMB",Kind.MOUSE,2,.93f,.90f,.12f));
        list.add(button("esc","Esc",Kind.KEY,27,.045f,.08f,.10f));
        list.add(button("enter","Enter",Kind.KEY,13,.125f,.08f,.10f));
        list.add(button("tab","Tab",Kind.KEY,9,.205f,.08f,.10f));
        return new ControlLayout(list);
    }
}
