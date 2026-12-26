package org.neo98.android;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;

/** Full-screen, input-isolated layout editing surface. */
final class GameControlEditorView extends FrameLayout {
    interface Listener { void save(ControlLayout layout); void cancel(); }
    private final ControlEditorState draft;
    private final Listener listener;
    private final Surface canvas;
    private final LinearLayout tools;
    private final Button edit,delete,toggle;
    private final TextView hint;

    GameControlEditorView(Context context,ControlLayout initial,Listener listener){
        super(context);this.listener=listener;draft=new ControlEditorState(initial);
        setClickable(true);setFocusable(true);setBackgroundColor(0x16000000);
        canvas=new Surface(context);addView(canvas,new LayoutParams(-1,-1));
        tools=new LinearLayout(context);tools.setOrientation(LinearLayout.VERTICAL);
        tools.setPadding(dp(4),dp(2),dp(4),dp(2));tools.setBackgroundColor(0xd022272c);
        LinearLayout first=new LinearLayout(context);
        addButton(first,R.string.editor_add_button,()->addButtonType());
        addButton(first,R.string.editor_add_stick,()->addStickType());
        edit=addButton(first,R.string.editor_properties,()->properties());
        delete=addButton(first,R.string.editor_delete,()->{draft.deleteSelected();changed();});
        tools.addView(first,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout second=new LinearLayout(context);
        addButton(second,R.string.editor_reset,()->resetTemplate());
        addButton(second,R.string.editor_save,()->listener.save(draft.snapshot()));
        addButton(second,R.string.cancel,()->requestCancel());
        tools.addView(second,new LinearLayout.LayoutParams(-1,-2));
        hint=new TextView(context);hint.setTextColor(Color.WHITE);hint.setTextSize(11);
        hint.setGravity(Gravity.CENTER);hint.setPadding(0,0,0,dp(3));
        tools.addView(hint,new LinearLayout.LayoutParams(-1,-2));
        LayoutParams panel=new LayoutParams(-1,-2,Gravity.TOP);
        panel.setMargins(dp(42),dp(3),dp(42),0);addView(tools,panel);
        toggle=new Button(context);toggle.setText("≡");toggle.setTextSize(16);
        toggle.setContentDescription(getResources().getString(R.string.editor_toggle_tools));
        toggle.setPadding(0,0,0,0);toggle.setMinWidth(0);toggle.setMinimumWidth(0);
        toggle.setOnClickListener(v->tools.setVisibility(tools.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        LayoutParams t=new LayoutParams(dp(40),dp(38),Gravity.TOP|Gravity.RIGHT);t.setMargins(0,dp(3),dp(2),0);addView(toggle,t);
        setOnApplyWindowInsetsListener((v,insets)->{
            if(android.os.Build.VERSION.SDK_INT>=30){
                android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.displayCutout());
                LayoutParams pp=(LayoutParams)tools.getLayoutParams(),tt=(LayoutParams)toggle.getLayoutParams();
                int l=dp(42)+bars.left,r=dp(42)+bars.right,top=dp(3)+bars.top;
                if(pp.leftMargin!=l||pp.rightMargin!=r||pp.topMargin!=top){
                    pp.setMargins(l,top,r,0);tools.setLayoutParams(pp);
                    tt.setMargins(0,top,dp(2)+bars.right,0);toggle.setLayoutParams(tt);
                }
            }
            return insets;
        });
        changed();
    }
    private String str(int id){return getResources().getString(id);}
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private Button addButton(LinearLayout row,int res,Runnable action){
        Button b=new Button(getContext());b.setText(str(res));b.setAllCaps(false);b.setTextSize(12);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(2),0,dp(2),0);
        b.setOnClickListener(v->action.run());
        row.addView(b,new LinearLayout.LayoutParams(0,dp(37),1));return b;
    }
    private void changed(){
        ControlLayout.Control c=draft.selected();
        edit.setEnabled(c!=null);delete.setEnabled(c!=null);
        hint.setText(c==null?str(R.string.editor_hint):getResources().getString(R.string.editor_selected,c.label));
        canvas.invalidate();
    }
    void requestCancel(){
        if(!draft.dirty()){listener.cancel();return;}
        new AlertDialog.Builder(getContext()).setTitle(R.string.editor_discard)
            .setMessage(R.string.editor_discard_message).setPositiveButton(R.string.editor_discard,(d,w)->listener.cancel())
            .setNegativeButton(R.string.cancel,null).show();
    }
    private void addButtonType(){
        String[] labels={str(R.string.editor_keyboard_key),str(R.string.mouse_lmb),str(R.string.mouse_rmb),str(R.string.editor_mmb)};
        new AlertDialog.Builder(getContext()).setTitle(R.string.editor_add_button).setItems(labels,(d,w)->{
            boolean ok=draft.add(w==0?ControlLayout.Kind.KEY:ControlLayout.Kind.MOUSE,w==0?'A':1<<(w-1),
                w==0?"A":labels[w],false);
            if(ok){changed();properties();}else limit();
        }).setNegativeButton(R.string.cancel,null).show();
    }
    private void addStickType(){
        new AlertDialog.Builder(getContext()).setTitle(R.string.editor_add_stick)
            .setItems(new String[]{str(R.string.profile_wasd),str(R.string.profile_arrows)},(d,w)->{
                if(draft.add(ControlLayout.Kind.STICK,0,w==0?"WASD":"↑↓←→",w==1)){changed();properties();}else limit();
            }).setNegativeButton(R.string.cancel,null).show();
    }
    private void limit(){Toast.makeText(getContext(),R.string.editor_limit,Toast.LENGTH_SHORT).show();}
    private void resetTemplate(){
        new AlertDialog.Builder(getContext()).setTitle(R.string.editor_reset)
            .setItems(new String[]{str(R.string.profile_wasd),str(R.string.profile_arrows),str(R.string.editor_empty)},(d,w)->{
                draft.reset(ControlLayout.defaults(w==0?InputProfile.WASD:w==1?InputProfile.ARROWS:InputProfile.DIRECT));changed();
            }).setNegativeButton(R.string.cancel,null).show();
    }
    private String keyName(int k){
        if(k>=32&&k<=90&&(k>=48&&k<=57||k>=65&&k<=90))return String.valueOf((char)k);
        if(k>=112&&k<=135)return "F"+(k-111);
        switch(k){case 8:return "Backspace";case 9:return "Tab";case 13:return "Enter";case 16:return "Shift";case 17:return "Ctrl";case 18:return "Alt";
            case 19:return "Pause";case 20:return "Caps Lock";case 27:return "Esc";case 32:return str(R.string.key_space);
            case 33:return "Page Up";case 34:return "Page Down";case 35:return "End";case 36:return "Home";
            case 37:return "←";case 38:return "↑";case 39:return "→";case 40:return "↓";
            case 44:return "Print Screen";case 45:return "Insert";case 46:return "Delete";case 91:return "Win";case 92:return "Win (R)";case 93:return "Menu";
            case 96:return "Num 0";case 97:return "Num 1";case 98:return "Num 2";case 99:return "Num 3";
            case 100:return "Num 4";case 101:return "Num 5";case 102:return "Num 6";case 103:return "Num 7";case 104:return "Num 8";case 105:return "Num 9";
            case 106:return "Num *";case 107:return "Num +";case 109:return "Num -";case 110:return "Num .";case 111:return "Num /";case 144:return "Num Lock";case 145:return "Scroll Lock";
            case 160:return "Shift (L)";case 161:return "Shift (R)";case 162:return "Ctrl (L)";case 163:return "Ctrl (R)";case 164:return "Alt (L)";case 165:return "Alt (R)";
            case 186:return ";";case 187:return "=";case 188:return ",";case 189:return "-";case 190:return ".";case 191:return "/";case 192:return "`";
            case 219:return "[";case 220:return "\\";case 221:return "]";case 222:return "'";
            default:return getResources().getString(R.string.editor_key_raw_label,GuestKeyCatalog.hex(k));}
    }
    private void keyPicker(Button button,int[] values,int slot){
        String[] groups={str(R.string.editor_keys_letters),str(R.string.editor_keys_numbers),
            str(R.string.editor_keys_navigation),str(R.string.editor_keys_function),
            str(R.string.editor_keys_numpad),str(R.string.editor_keys_advanced)};
        new AlertDialog.Builder(getContext()).setTitle(R.string.editor_keyboard_key)
            .setItems(groups,(d,w)->{
                if(w==GuestKeyCatalog.groupCount()){advancedKeyPicker(button,values,slot);return;}
                int[] keys=GuestKeyCatalog.group(w);String[] names=new String[keys.length];int chosen=-1;
                for(int i=0;i<keys.length;i++){names[i]=keyName(keys[i]);if(keys[i]==values[slot])chosen=i;}
                new AlertDialog.Builder(getContext()).setTitle(groups[w])
                    .setSingleChoiceItems(names,chosen,(list,index)->{
                        values[slot]=keys[index];button.setText(keyName(values[slot]));list.dismiss();
                    }).setNegativeButton(R.string.cancel,null).show();
            }).setNegativeButton(R.string.cancel,null).show();
    }
    private void advancedKeyPicker(Button button,int[] values,int slot){
        LinearLayout box=new LinearLayout(getContext());box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20),dp(8),dp(20),dp(8));
        TextView hint=new TextView(getContext());hint.setText(R.string.editor_key_advanced_hint);box.addView(hint);
        EditText code=new EditText(getContext());code.setSingleLine(true);
        code.setText(GuestKeyCatalog.hex(values[slot]));code.setSelectAllOnFocus(true);
        box.addView(code,new LinearLayout.LayoutParams(-1,-2));
        AlertDialog dlg=new AlertDialog.Builder(getContext()).setTitle(R.string.editor_keys_advanced)
            .setView(box).setPositiveButton(R.string.editor_apply,null).setNegativeButton(R.string.cancel,null).create();
        dlg.setOnShowListener(d->dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int key=GuestKeyCatalog.parseAdvanced(code.getText().toString());
            if(key<0){code.setError(str(R.string.editor_key_advanced_invalid));return;}
            values[slot]=key;button.setText(keyName(key));dlg.dismiss();
        }));
        dlg.show();
    }

    private void header(LinearLayout box,String text){
        TextView t=new TextView(getContext());t.setText(text);t.setTextSize(14);
        t.setPadding(0,dp(8),0,dp(2));box.addView(t);
    }
    private void keyRow(LinearLayout box,String label,int[] keys,int slot){
        header(box,label);Button b=new Button(getContext());b.setText(keyName(keys[slot]));b.setAllCaps(false);
        b.setOnClickListener(v->keyPicker(b,keys,slot));box.addView(b,new LinearLayout.LayoutParams(-1,-2));
    }
    private SeekBar slider(LinearLayout box,int title,int low,int high,int initial){
        TextView caption=new TextView(getContext());
        caption.setText(str(title)+": "+initial+"%");box.addView(caption);
        SeekBar bar=new SeekBar(getContext());bar.setMax(high-low);bar.setProgress(initial-low);
        box.addView(bar,new LinearLayout.LayoutParams(-1,-2));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int p,boolean u){caption.setText(str(title)+": "+(p+low)+"%");}
            public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}
        });return bar;
    }
    private void properties(){
        final ControlLayout.Control c=draft.selected();if(c==null)return;
        ScrollView scroll=new ScrollView(getContext());LinearLayout box=new LinearLayout(getContext());
        box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(18),dp(5),dp(18),dp(8));scroll.addView(box);
        header(box,str(R.string.editor_label));EditText label=new EditText(getContext());label.setSingleLine(true);
        label.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
        label.setText(c.label);box.addView(label,new LinearLayout.LayoutParams(-1,-2));
        final int[] keys={c.code,c.up,c.down,c.left,c.right};
        if(c.kind==ControlLayout.Kind.KEY)keyRow(box,str(R.string.editor_keyboard_key),keys,0);
        else if(c.kind==ControlLayout.Kind.MOUSE){
            header(box,str(R.string.editor_mouse_button));Button b=new Button(getContext());
            String[] labels={str(R.string.mouse_lmb),str(R.string.mouse_rmb),str(R.string.editor_mmb)};
            int index=keys[0]==1?0:keys[0]==2?1:2;b.setText(labels[index]);
            b.setOnClickListener(v->new AlertDialog.Builder(getContext()).setTitle(R.string.editor_mouse_button).setItems(labels,(d,w)->{keys[0]=1<<w;b.setText(labels[w]);}).show());box.addView(b);
        }else{
            keyRow(box,str(R.string.up_key),keys,1);keyRow(box,str(R.string.down_key),keys,2);
            keyRow(box,str(R.string.left_key),keys,3);keyRow(box,str(R.string.right_key),keys,4);
        }
        SeekBar size=slider(box,R.string.editor_size,7,35,Math.round(c.size*100));
        SeekBar opacity=slider(box,R.string.editor_opacity,10,100,c.opacity);
        AlertDialog dlg=new AlertDialog.Builder(getContext()).setTitle(R.string.editor_properties).setView(scroll)
            .setPositiveButton(R.string.editor_apply,null).setNegativeButton(R.string.cancel,null).create();
        dlg.setOnShowListener(d->{
            dlg.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                try{
                    ControlLayout.Control next=new ControlLayout.Control(c.id,c.kind,label.getText().toString(),keys[0],c.x,c.y,
                        (size.getProgress()+7)/100f,opacity.getProgress()+10,keys[1],keys[2],keys[3],keys[4]);
                    draft.replace(next);changed();dlg.dismiss();
                }catch(IllegalArgumentException e){Toast.makeText(getContext(),R.string.editor_invalid,Toast.LENGTH_LONG).show();}
            });
        });dlg.show();
    }

    private final class Surface extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect=new RectF();
        private int pointer=-1;private float offsetX,offsetY;
        Surface(Context context){super(context);setClickable(true);setFocusable(false);}
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);ControlLayout.Control selected=draft.selected();
            for(ControlLayout.Control item:draft.controls()){
                float side=ControlLayout.pixelSize(item,getWidth(),getHeight());
                float x=ControlLayout.centerX(item,getWidth(),getHeight()),y=ControlLayout.centerY(item,getWidth(),getHeight()),half=side/2;
                rect.set(x-half,y-half,x+half,y+half);
                paint.setStyle(Paint.Style.FILL);paint.setColor(Color.argb(Math.round(item.opacity*2.55f),35,42,48));
                if(item.kind==ControlLayout.Kind.STICK)c.drawCircle(x,y,half,paint);else c.drawRoundRect(rect,dp(7),dp(7),paint);
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(item==selected?3:1));
                paint.setColor(item==selected?0xff80d6ff:0xbbffffff);
                if(item.kind==ControlLayout.Kind.STICK){
                    c.drawCircle(x,y,half,paint);c.drawCircle(x,y,half*.36f,paint);
                    c.drawLine(x-half*.75f,y,x+half*.75f,y,paint);c.drawLine(x,y-half*.75f,x,y+half*.75f,paint);
                }else c.drawRoundRect(rect,dp(7),dp(7),paint);
                paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);paint.setTypeface(Typeface.DEFAULT_BOLD);
                paint.setTextSize(Math.min(dp(15),side*.26f));paint.setTextAlign(Paint.Align.CENTER);
                String text=item.label;while(text.length()>1&&paint.measureText(text)>side-dp(4))text=text.substring(0,text.length()-1);
                c.drawText(text,x,y-(paint.ascent()+paint.descent())/2,paint);
            }
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            int action=e.getActionMasked(),index=e.getActionIndex();
            if(action==MotionEvent.ACTION_DOWN){
                pointer=e.getPointerId(index);ControlLayout.Control hit=draft.hit(e.getX(index),e.getY(index),getWidth(),getHeight());
                draft.select(hit==null?null:hit.id);
                if(hit!=null){offsetX=ControlLayout.centerX(hit,getWidth(),getHeight())-e.getX(index);offsetY=ControlLayout.centerY(hit,getWidth(),getHeight())-e.getY(index);}
                changed();return true;
            }
            if(action==MotionEvent.ACTION_MOVE){
                int i=e.findPointerIndex(pointer);ControlLayout.Control item=draft.selected();
                if(i>=0&&item!=null&&getWidth()>0&&getHeight()>0){
                    float half=ControlLayout.pixelSize(item,getWidth(),getHeight())/2f;
                    float x=Math.max(half,Math.min(getWidth()-half,e.getX(i)+offsetX));
                    float y=Math.max(half,Math.min(getHeight()-half,e.getY(i)+offsetY));
                    draft.move(x/getWidth(),y/getHeight());invalidate();
                }return true;
            }
            if(action==MotionEvent.ACTION_CANCEL||
                (action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP)&&e.getPointerId(index)==pointer){
                pointer=-1;if(action==MotionEvent.ACTION_UP)super.performClick();return true;
            }
            return true;
        }
        @Override public boolean performClick(){super.performClick();return true;}
    }
}
