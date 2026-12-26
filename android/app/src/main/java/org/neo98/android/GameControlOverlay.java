package org.neo98.android;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.SparseArray;
import android.view.MotionEvent;
import android.view.InputDevice;
import android.view.View;
import android.widget.FrameLayout;
import java.util.ArrayList;
import java.util.Objects;

/** Own the entire touch stream; explicitly route each finger to a pad or relative mouse. */
final class GameControlOverlay extends FrameLayout {
    interface Sink extends ControlInputState.Sink {
        void pointerDown(int id,float x,float y);
        void pointerMove(int id,float x,float y);
        void pointerUp(int id);
    }
    private final ControlInputState input;
    private final GameTouchRouter router;
    private final ArrayList<Pad> pads=new ArrayList<>();
    GameControlOverlay(Context context,InputProfile profile,Sink sink){
        this(context,ControlLayout.defaults(profile),sink);
    }
    GameControlOverlay(Context context,ControlLayout layout,Sink sink){
        super(context);
        input=new ControlInputState(sink);
        // The default ViewGroup splitter assigns an unmatched POINTER_DOWN
        // to an existing child target. That steals camera gestures whenever a
        // pad was pressed first; take ownership before child dispatch instead.
        setClickable(true);setFocusable(false);
        router=new GameTouchRouter(new GameTouchRouter.Sink(){
            public void controlDown(int c,int id,float x,float y){Pad p=pads.get(c);p.press(id,x-p.getLeft(),y-p.getTop());}
            public void controlMove(int c,int id,float x,float y){Pad p=pads.get(c);p.move(id,x-p.getLeft(),y-p.getTop());}
            public void controlUp(int c,int id){pads.get(c).release(id);}
            public void pointerDown(int id,float x,float y){sink.pointerDown(id,x,y);}
            public void pointerMove(int id,float x,float y){sink.pointerMove(id,x,y);}
            public void pointerUp(int id){sink.pointerUp(id);}
        });
        for(ControlLayout.Control control:Objects.requireNonNull(layout).controls){
            Pad pad=new Pad(control);pads.add(pad);
            addView(pad,new LayoutParams(1,1));
        }
    }
    @Override protected void onMeasure(int widthSpec,int heightSpec){
        super.onMeasure(widthSpec,heightSpec);
        final int w=getMeasuredWidth(),h=getMeasuredHeight();
        for(Pad pad:pads){
            int side=side(pad.control,w,h);
            int spec=MeasureSpec.makeMeasureSpec(side,MeasureSpec.EXACTLY);
            pad.measure(spec,spec);
        }
    }
    private static int side(ControlLayout.Control c,int w,int h){
        return Math.max(0,Math.round(ControlLayout.pixelSize(c,w,h)));
    }
    @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
        int w=r-l,h=b-t;
        for(Pad pad:pads){
            int size=side(pad.control,w,h);
            int left=Math.max(0,Math.min(Math.max(0,w-size),Math.round(ControlLayout.centerX(pad.control,w,h)-size*.5f)));
            int top=Math.max(0,Math.min(Math.max(0,h-size),Math.round(ControlLayout.centerY(pad.control,w,h)-size*.5f)));
            pad.layout(left,top,left+size,top+size);
        }
    }
    private int hitControl(float x,float y){
        for(int i=pads.size()-1;i>=0;--i){
            Pad p=pads.get(i);
            if(x>=p.getLeft()&&x<p.getRight()&&y>=p.getTop()&&y<p.getBottom()
                    &&p.hit(x-p.getLeft(),y-p.getTop()))return i;
        }
        return GameTouchRouter.MOUSE;
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        // A real hardware mouse belongs to the underlying Win32 pointer.
        if(e.isFromSource(InputDevice.SOURCE_MOUSE))return false;
        int action=e.getActionMasked(),index=e.getActionIndex();
        switch(action){
        case MotionEvent.ACTION_DOWN:
            releaseAll();
            // Fall through: each down chooses its own stable owner.
        case MotionEvent.ACTION_POINTER_DOWN:
            router.down(e.getPointerId(index),hitControl(e.getX(index),e.getY(index)),e.getX(index),e.getY(index));break;
        case MotionEvent.ACTION_MOVE:
            for(int i=0;i<e.getPointerCount();++i)
                router.move(e.getPointerId(i),e.getX(i),e.getY(i));
            break;
        case MotionEvent.ACTION_UP:
        case MotionEvent.ACTION_POINTER_UP:
            router.up(e.getPointerId(index));break;
        case MotionEvent.ACTION_CANCEL:
            releaseAll();break;
        default:break;
        }
        return true;
    }
    void releaseAll(){
        if(router!=null)router.cancel();
        if(input==null)return;
        input.releaseAll();
        for(Pad pad:pads)pad.clearVisual();
    }
    @Override protected void onDetachedFromWindow(){releaseAll();super.onDetachedFromWindow();}
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!focused)releaseAll();
    }
    @Override protected void onVisibilityChanged(View changedView,int visibility){
        super.onVisibilityChanged(changedView,visibility);
        if(visibility!=View.VISIBLE&&input!=null)releaseAll();
    }

    private final class Pad extends View {
        final ControlLayout.Control control;
        final SparseArray<float[]> fingers=new SparseArray<>();
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF rect=new RectF();
        Pad(ControlLayout.Control c){
            super(GameControlOverlay.this.getContext());
            control=c;
            setClickable(true);setFocusable(false);
            setContentDescription(c.label);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));
            paint.setTextAlign(Paint.Align.CENTER);
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float w=getWidth(),h=getHeight(),radius=Math.min(w,h)*.5f;
            if(radius<=0)return;
            boolean pressed=fingers.size()>0;
            paint.setStyle(Paint.Style.FILL);
            int alpha=Math.round(control.opacity*255f/100f);
            paint.setColor(pressed?Color.argb(alpha,255,255,255):Color.argb(alpha,68,68,68));
            rect.set(1,1,w-1,h-1);
            if(control.kind==ControlLayout.Kind.STICK){
                canvas.drawCircle(w*.5f,h*.5f,radius-1,paint);
                // Four-way marks plus a joystick knob. Input is still digital.
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,radius*.025f));
                paint.setColor(pressed?0xaa111111:0xaaeeeeee);
                canvas.drawCircle(w*.5f,h*.5f,radius*.77f,paint);
                float dx=0,dy=0;
                if(pressed){
                    float[] p=fingers.valueAt(0);dx=p[0];dy=p[1];
                    float distance=(float)Math.hypot(dx,dy);
                    if(distance>1){dx/=distance;dy/=distance;}
                }
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(pressed?0xdd111111:0xddffffff);
                canvas.drawCircle(w*.5f+dx*radius*.52f,h*.5f+dy*radius*.52f,radius*.24f,paint);
                paint.setColor(pressed?Color.BLACK:Color.WHITE);
                paint.setTextSize(Math.max(1,radius*.23f));
                canvas.drawText(control.label,w*.5f,h*.84f,paint);
            }else{
                canvas.drawRoundRect(rect,radius*.25f,radius*.25f,paint);
                paint.setStyle(Paint.Style.STROKE);paint.setColor(0xbbffffff);
                paint.setStrokeWidth(Math.max(1,radius*.035f));
                canvas.drawRoundRect(rect,radius*.25f,radius*.25f,paint);
                paint.setStyle(Paint.Style.FILL);paint.setColor(pressed?Color.BLACK:Color.WHITE);
                paint.setTextSize(radius*.48f);
                float textWidth=paint.measureText(control.label);
                if(textWidth>w*.85f&&textWidth>0)paint.setTextSize(paint.getTextSize()*w*.85f/textWidth);
                Paint.FontMetrics fm=paint.getFontMetrics();
                canvas.drawText(control.label,w*.5f,h*.5f-(fm.ascent+fm.descent)*.5f,paint);
            }
        }
        private float dx(float x){return getWidth()>0?(x-getWidth()*.5f)/(getWidth()*.5f):0;}
        private float dy(float y){return getHeight()>0?(y-getHeight()*.5f)/(getHeight()*.5f):0;}
        private boolean hit(float x,float y){
            if(control.kind!=ControlLayout.Kind.STICK)return true;
            float xx=dx(x),yy=dy(y);
            return xx*xx+yy*yy<=1;
        }
        private void press(int id,float localX,float localY){
            float x=dx(localX),y=dy(localY);
            if(input.down(id,control,x,y)){
                fingers.put(id,new float[]{x,y});invalidate();
            }
        }
        private void move(int id,float localX,float localY){
            if(control.kind!=ControlLayout.Kind.STICK)return;
            float[] p=fingers.get(id);
            if(p!=null){p[0]=dx(localX);p[1]=dy(localY);input.move(id,p[0],p[1]);invalidate();}
        }
        private void release(int id){
            if(fingers.get(id)==null)return;
            input.up(id);fingers.remove(id);invalidate();
        }
        void clearVisual(){if(fingers.size()>0){fingers.clear();invalidate();}}
    }
}
