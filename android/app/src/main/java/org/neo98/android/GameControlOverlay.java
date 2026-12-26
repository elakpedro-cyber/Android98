package org.neo98.android;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;

/** A touch-through overlay: only control pads consume touches. */
final class GameControlOverlay extends FrameLayout {
    interface Sink { void key(int vk,boolean down); void mouse(int mask,boolean down); }
    private final Sink sink;
    private final ArrayList<Pad> held=new ArrayList<>();
    private final InputProfile profile;
    GameControlOverlay(Context context,InputProfile profile,Sink sink){
        super(context); this.profile=profile;this.sink=sink;
        setMotionEventSplittingEnabled(true);
        setClickable(false);setFocusable(false);
        LinearLayout left=column();
        LinearLayout top=row(Gravity.CENTER);
        top.addView(pad(profile==InputProfile.ARROWS?"↑":"W",profile.up(),false),box(49,45));
        left.addView(top);
        LinearLayout bottom=row(Gravity.CENTER);
        bottom.addView(pad(profile==InputProfile.ARROWS?"←":"A",profile.left(),false),box(49,45));
        bottom.addView(pad(profile==InputProfile.ARROWS?"↓":"S",profile.down(),false),box(49,45));
        bottom.addView(pad(profile==InputProfile.ARROWS?"→":"D",profile.right(),false),box(49,45));
        left.addView(bottom);
        LinearLayout modifiers=row(Gravity.CENTER);
        modifiers.addView(pad("Shift",16,false),box(71,40));
        modifiers.addView(pad("Ctrl",17,false),box(71,40));
        left.addView(modifiers);
        attach(left,Gravity.BOTTOM|Gravity.LEFT,10,0,0,14);

        LinearLayout right=column();
        LinearLayout actions=row(Gravity.CENTER);
        actions.addView(pad(context.getString(R.string.key_space),32,false),box(67,50));
        actions.addView(pad("E",69,false),box(55,50));
        right.addView(actions);
        LinearLayout mouse=row(Gravity.CENTER);
        mouse.addView(pad(context.getString(R.string.mouse_lmb),1,true),box(67,50));
        mouse.addView(pad(context.getString(R.string.mouse_rmb),2,true),box(67,50));
        right.addView(mouse);
        attach(right,Gravity.BOTTOM|Gravity.RIGHT,0,0,10,14);

        LinearLayout menu=row(Gravity.LEFT);
        menu.addView(pad("Esc",27,false),box(50,36));
        menu.addView(pad("Enter",13,false),box(60,36));
        menu.addView(pad("Tab",9,false),box(50,36));
        attach(menu,Gravity.TOP|Gravity.LEFT,10,8,0,0);
    }
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private LinearLayout column(){LinearLayout l=new LinearLayout(getContext());l.setOrientation(LinearLayout.VERTICAL);l.setMotionEventSplittingEnabled(true);return l;}
    private LinearLayout row(int gravity){LinearLayout l=new LinearLayout(getContext());l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(gravity);l.setMotionEventSplittingEnabled(true);return l;}
    private LinearLayout.LayoutParams box(int w,int h){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(w),dp(h));p.setMargins(dp(3),dp(3),dp(3),dp(3));return p;}
    private void attach(View v,int gravity,int left,int top,int right,int bottom){
        LayoutParams p=new LayoutParams(-2,-2,gravity);p.setMargins(dp(left),dp(top),dp(right),dp(bottom)); addView(v,p);
    }
    private GradientDrawable style(boolean pressed){
        GradientDrawable d=new GradientDrawable();d.setColor(pressed?0xc0ffffff:0x66333333);d.setCornerRadius(dp(12));d.setStroke(dp(1),0xaaeeeeee);return d;
    }
    private Pad pad(String label,int code,boolean mouse){return new Pad(label,code,mouse);}
    void releaseAll(){for(Pad p:new ArrayList<>(held))p.release();}
    private final class Pad extends TextView {
        final int code;final boolean mouse;int finger=-1;
        Pad(String label,int code,boolean mouse){
            super(GameControlOverlay.this.getContext());this.code=code;this.mouse=mouse;
            setText(label);setTextColor(Color.WHITE);setTextSize(13);setTypeface(Typeface.DEFAULT,Typeface.BOLD);
            setGravity(Gravity.CENTER);setBackground(style(false));setClickable(true);
            setContentDescription(label);
        }
        private void press(){held.add(this);setBackground(style(true));setTextColor(Color.BLACK);if(mouse)sink.mouse(code,true);else sink.key(code,true);}
        void release(){
            if(finger==-1)return;finger=-1;held.remove(this);setBackground(style(false));setTextColor(Color.WHITE);
            if(mouse)sink.mouse(code,false);else sink.key(code,false);
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            int action=e.getActionMasked(),idx=e.getActionIndex();
            if(action==MotionEvent.ACTION_DOWN){
                if(finger==-1){finger=e.getPointerId(idx);press();}
                return true;
            }
            if(action==MotionEvent.ACTION_CANCEL){release();return true;}
            if((action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP)&&e.getPointerId(idx)==finger){release();if(action==MotionEvent.ACTION_UP)performClick();}
            return true;
        }
        @Override public boolean performClick(){super.performClick();return true;}
    }
}