package org.neo98.android;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;

/** Translucent guest keyboard, completely independent of Android's input method. */
final class GuestKeyboardView extends LinearLayout {
    private static final int LETTER=0, PRINTABLE=1, SPECIAL=2;
    private final GuestKeyboardState state;
    private final Runnable close;
    private final ArrayList<Pad> pads=new ArrayList<>();
    private TextView shiftKey,capsKey;
    private int nextToken=1;

    GuestKeyboardView(Context context,GuestKeyboardState.Sink sink,Runnable close){
        super(context);state=new GuestKeyboardState(sink);this.close=close;
        setOrientation(VERTICAL);setGravity(Gravity.CENTER);setClickable(true);
        setFocusable(false);setBackgroundColor(0x5522272c);
        setPadding(dp(4),dp(3),dp(4),dp(6));
        setOnApplyWindowInsetsListener((v,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets safe=insets.getInsets(android.view.WindowInsets.Type.navigationBars()|android.view.WindowInsets.Type.displayCutout());
                setPadding(dp(4)+safe.left,dp(3),dp(4)+safe.right,dp(6)+safe.bottom);
            }
            return insets;
        });
        rebuild();
    }
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private GradientDrawable style(boolean selected){
        GradientDrawable bg=new GradientDrawable();
        bg.setColor(selected?0xc0d6e3ef:0x66434a50);bg.setCornerRadius(dp(5));
        bg.setStroke(dp(1),0x885e6c76);return bg;
    }
    private LinearLayout row(){
        LinearLayout r=new LinearLayout(getContext());r.setGravity(Gravity.CENTER);
        r.setMotionEventSplittingEnabled(true);addView(r,new LayoutParams(-1,-2));return r;
    }
    private TextView keyStyle(String label){
        TextView v=new TextView(getContext());configure(v,label);return v;
    }
    private void configure(TextView v,String label){
        v.setText(label);v.setContentDescription(label);v.setGravity(Gravity.CENTER);
        v.setTextSize(16);v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);v.setTextColor(Color.WHITE);
        v.setSingleLine();v.setClickable(true);v.setBackground(style(false));v.setPadding(0,0,0,0);
    }
    private void add(LinearLayout row,View key,float weight){
        boolean landscape=getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        LayoutParams lp=new LayoutParams(0,dp(landscape?32:42),weight);
        lp.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(key,lp);
    }
    private void action(LinearLayout r,String label,float weight,Runnable action){
        TextView v=keyStyle(label);v.setOnClickListener(w->action.run());add(r,v,weight);
    }
    private void letters(LinearLayout row,String chars){
        for(int i=0;i<chars.length();i++)add(row,new Pad(LETTER,chars.charAt(i),0,""),1);
    }
    private void printable(LinearLayout row,String chars){
        for(int i=0;i<chars.length();i++)add(row,new Pad(PRINTABLE,chars.charAt(i),0,String.valueOf(chars.charAt(i))),1);
    }
    private void special(LinearLayout r,String text,int vk,int character,float weight){
        add(r,new Pad(SPECIAL,character,vk,text),weight);
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        int available=View.MeasureSpec.getSize(heightSpec);
        if(available>0){
            int keyHeight=Math.min(dp(42),Math.max(dp(28),available/10-dp(4)));
            for(int i=0;i<getChildCount();i++){
                LinearLayout r=(LinearLayout)getChildAt(i);
                for(int j=0;j<r.getChildCount();j++)r.getChildAt(j).getLayoutParams().height=keyHeight;
            }
        }
        super.onMeasure(widthSpec,heightSpec);
    }
    private void switchMode(int mode){state.setMode(mode);rebuild();}
    private void rebuild(){
        state.releaseAll();removeAllViews();pads.clear();shiftKey=capsKey=null;
        LinearLayout top=row();
        special(top,"Esc",27,27,1);special(top,"Tab",9,9,1);
        special(top,"←",37,0,1);special(top,"↑",38,0,1);special(top,"↓",40,0,1);special(top,"→",39,0,1);
        action(top,getResources().getString(R.string.keyboard_hide),1.6f,close);
        if(state.mode()==GuestKeyboardState.LETTERS){
            letters(row(),"qwertyuiop");letters(row(),"asdfghjkl");
            LinearLayout r=row();
            shiftKey=keyStyle("⇧");shiftKey.setContentDescription(getResources().getString(R.string.keyboard_shift));
            shiftKey.setOnClickListener(v->{state.toggleShift();refreshKeys();});add(r,shiftKey,1.3f);
            letters(r,"zxcvbnm");special(r,"⌫",8,8,1.3f);
        }else{
            printable(row(),"1234567890");
            printable(row(),state.mode()==GuestKeyboardState.SYMBOLS?"@#$%&-+()/":"[]{}<>^_|~");
            LinearLayout r=row();
            action(r,state.mode()==GuestKeyboardState.SYMBOLS?"=\\<":"?123",1.4f,
                ()->switchMode(state.mode()==GuestKeyboardState.SYMBOLS?GuestKeyboardState.MORE:GuestKeyboardState.SYMBOLS));
            printable(r,state.mode()==GuestKeyboardState.SYMBOLS?"!*'\":;?,":"\\=`!#*");
            special(r,"⌫",8,8,1.4f);
        }
        LinearLayout bottom=row();
        action(bottom,state.mode()==GuestKeyboardState.LETTERS?"?123":"ABC",1.3f,
            ()->switchMode(state.mode()==GuestKeyboardState.LETTERS?GuestKeyboardState.SYMBOLS:GuestKeyboardState.LETTERS));
        capsKey=keyStyle("Caps");capsKey.setContentDescription(getResources().getString(R.string.keyboard_caps));
        capsKey.setOnClickListener(v->{state.toggleCaps();refreshKeys();});add(bottom,capsKey,1.3f);
        printable(bottom,",");
        special(bottom,getResources().getString(R.string.key_space),32,32,4.3f);
        printable(bottom,".");
        special(bottom,"Enter",13,13,1.8f);
        refreshKeys();
    }
    private void refreshKeys(){
        for(Pad p:pads)p.refreshLabel();
        if(shiftKey!=null)mark(shiftKey,state.shift());
        if(capsKey!=null)mark(capsKey,state.caps());
    }
    private void mark(TextView v,boolean selected){v.setBackground(style(selected));v.setTextColor(selected?Color.BLACK:Color.WHITE);}
    void releaseAll(){
        state.releaseAll();
        for(Pad p:pads)p.resetTouch();
        refreshKeys();
    }
    void resetSession(){releaseAll();state.reset();rebuild();}
    private final class Pad extends TextView {
        final int kind,ch,vk,id=nextToken++;
        final String fixed;
        boolean pressed;
        Pad(int kind,int ch,int vk,String fixed){
            super(GuestKeyboardView.this.getContext());this.kind=kind;this.ch=ch;this.vk=vk;this.fixed=fixed;
            configure(this,fixed);pads.add(this);refreshLabel();
            if(vk==8)setContentDescription(getResources().getString(R.string.backspace));
        }
        void refreshLabel(){
            if(kind==LETTER){String text=String.valueOf(state.letter((char)ch));setText(text);setContentDescription(text);}
        }
        void down(){
            if(pressed)return;pressed=true;mark(this,true);
            if(kind==LETTER)state.pressLetter(id,(char)ch);
            else if(kind==PRINTABLE)state.pressPrintable(id,(char)ch);
            else state.pressSpecial(id,vk,ch);
        }
        void up(){
            if(!pressed)return;pressed=false;state.release(id);mark(this,false);refreshKeys();
        }
        void resetTouch(){pressed=false;mark(this,false);}
        @Override public boolean onTouchEvent(MotionEvent e){
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:down();return true;
                case MotionEvent.ACTION_UP:up();super.performClick();return true;
                case MotionEvent.ACTION_CANCEL:up();return true;
                default:return true;
            }
        }
        @Override public boolean performClick(){down();up();super.performClick();return true;}
    }
}
