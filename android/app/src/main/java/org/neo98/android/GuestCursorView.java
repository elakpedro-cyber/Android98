package org.neo98.android;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.widget.ImageView;

/** Draw the shape over the same matrix as the guest; no second full-frame upload. */
final class GuestCursorView extends ImageView {
    private final CursorOverlayState cursor=new CursorOverlayState();
    private final int[] pixels=new int[CursorOverlayState.PIXELS], state=new int[CursorOverlayState.FIELDS];
    private final float[] bounds=new float[4];
    private final Paint cursorPaint=new Paint();
    private final RectF guestRect=new RectF(), cursorRect=new RectF();
    private final Rect sourceRect=new Rect();
    private Bitmap shape;
    private boolean permitted=true;
    private long positions,draws,logStart,lastMove,maxMoveGap;
    private long guestDraws;
    long guestDrawCount(){return guestDraws;}

    GuestCursorView(Context context){
        super(context);
        cursorPaint.setFilterBitmap(false);
        cursorPaint.setAntiAlias(false);
    }

    void clearCursor(){
        if(cursor.clear())invalidate();
        shape=null;
        positions=draws=logStart=lastMove=maxMoveGap=0;
    }

    void setCursorPermitted(boolean value){
        if(permitted==value)return;
        permitted=value;
        if(cursor.drawable())invalidate();
    }

    void pollCursor(int width,int height,long now){
        long next=NativeBridge.nativeCopyCursor(pixels,state,cursor.serial);
        final boolean valid=cursor.valid(next,state);
        // Ignore a snapshot belonging to a different size/publication.
        if(!valid||state[8]!=width||state[9]!=height){
            if(cursor.clear())invalidate();
            shape=null;
        }else{
            boolean moved=cursor.serial>0&&state[7]!=0&&(cursor.x!=state[0]||cursor.y!=state[1]);
            if(next!=cursor.serial||shape==null||shape.getWidth()!=state[2]||shape.getHeight()!=state[3]){
                if(shape==null||shape.getWidth()!=state[2]||shape.getHeight()!=state[3]){
                    shape=Bitmap.createBitmap(state[2],state[3],Bitmap.Config.ARGB_8888);
                    shape.setDensity(Bitmap.DENSITY_NONE);
                }
                shape.setPixels(pixels,0,state[2],0,0,state[2],state[3]);
            }
            if(cursor.update(next,state)&&permitted)invalidate();
            if(moved){
                positions++;
                // Ignore idle pauses; the metric is only adjacent updates within 250 ms.
                if(lastMove!=0&&now-lastMove<=250000000L)maxMoveGap=Math.max(maxMoveGap,now-lastMove);
                lastMove=now;
            }
        }
        if(logStart==0)logStart=now;
        if(now-logStart>=5000000000L){
            double seconds=(now-logStart)/1e9;
            android.util.Log.i("Neo98Cursor",String.format(java.util.Locale.ROOT,
                "positions=%.1f/s draws=%.1f/s count=%d/%d separate=%b visible=%b maxMoveGap=%.1fms",
                positions/seconds,draws/seconds,positions,draws,cursor.separate,
                permitted&&cursor.drawable()&&isShown(),maxMoveGap/1e6));
            logStart=now;positions=draws=maxMoveGap=0;
        }
    }

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        Drawable drawable=getDrawable();
        if(drawable!=null)guestDraws++; // actual onDraw, not VSync or panel scanout
        if(!permitted||!cursor.drawable()||shape==null||drawable==null)return;
        // ImageView may round FIT_CENTER translations and scale BitmapDrawable
        // by density. Use its actual drawable bounds and matrix, not an estimate.
        guestRect.set(drawable.getBounds());
        getImageMatrix().mapRect(guestRect);
        guestRect.offset(getPaddingLeft(),getPaddingTop());
        if(guestRect.isEmpty())return;
        cursor.bounds(guestRect.left,guestRect.top,guestRect.right,guestRect.bottom,bounds);
        cursorRect.set(bounds[0],bounds[1],bounds[2],bounds[3]);
        sourceRect.set(0,0,cursor.w,cursor.h);
        int save=canvas.save();
        if(canvas.clipRect(guestRect)&&RectF.intersects(guestRect,cursorRect)){
            canvas.drawBitmap(shape,sourceRect,cursorRect,cursorPaint);
            draws++;
        }
        canvas.restoreToCount(save);
    }
}
