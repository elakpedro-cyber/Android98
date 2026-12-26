package org.neo98.android;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class ControlLayoutTest {
    static int checks;
    static void yes(boolean okay){if(!okay)throw new AssertionError("check "+checks);++checks;}
    static void invalid(Runnable f){try{f.run();throw new AssertionError("accepted invalid model");}catch(IllegalArgumentException expected){++checks;}}
    static ControlLayout.Control button(String id,ControlLayout.Kind kind,String label,int code,float x,float y,float size,int opacity){
        return new ControlLayout.Control(id,kind,label,code,x,y,size,opacity,0,0,0,0);
    }
    static ControlLayout.Control key(String id,int code){return button(id,ControlLayout.Kind.KEY,"Key",code,.1f,.2f,.1f,60);}
    static ControlLayout.Control stick(String id){return new ControlLayout.Control(id,ControlLayout.Kind.STICK,"Move",0,.2f,.8f,.25f,50,'W','S','A','D');}
    static void near(float a,float b){yes(Math.abs(a-b)<.01f);}
    static void geometry(ControlLayout layout,float w,float h){
        for(ControlLayout.Control c:layout.controls()){
            float side=ControlLayout.pixelSize(c,w,h);
            float x=ControlLayout.centerX(c,w,h),y=ControlLayout.centerY(c,w,h);
            yes(x-side/2>=-.01f&&y-side/2>=-.01f&&x+side/2<=w+.01f&&y+side/2<=h+.01f);
        }
        for(int i=0;i<layout.controls().size();i++)for(int j=i+1;j<layout.controls().size();j++){
            ControlLayout.Control a=layout.controls().get(i),b=layout.controls().get(j);
            float sum=(ControlLayout.pixelSize(a,w,h)+ControlLayout.pixelSize(b,w,h))/2;
            float dx=Math.abs(ControlLayout.centerX(a,w,h)-ControlLayout.centerX(b,w,h));
            float dy=Math.abs(ControlLayout.centerY(a,w,h)-ControlLayout.centerY(b,w,h));
            yes(dx+.01f>=sum||dy+.01f>=sum);
        }
    }
    public static void main(String[] args){
        ControlLayout w=ControlLayout.defaults(InputProfile.WASD),a=ControlLayout.defaults(InputProfile.ARROWS);
        yes(w.controls.size()==13&&a.controls.size()==13);
        yes(w.controls.get(0).code=='W'&&a.controls.get(0).code==38);
        yes(w.controls.get(8).code==1&&w.controls.get(8).kind==ControlLayout.Kind.MOUSE);
        yes(ControlLayout.defaults(InputProfile.CURSOR).controls.isEmpty());
        geometry(w,2800,1272);geometry(w,800,600);
        geometry(a,2800,1272);geometry(a,800,600);
        for(ControlLayout.Control c:w.controls)yes(ControlLayout.parse(w.serialize()).controls.contains(c));

        ControlLayout.Control edge=button("edge",ControlLayout.Kind.KEY,"A|\u0411\ud83d\ude80",'A',0,1,.35f,10);
        near(ControlLayout.pixelSize(edge,1000,600),210);
        near(ControlLayout.centerX(edge,1000,600),105);near(ControlLayout.centerY(edge,1000,600),495);
        List<ControlLayout.Control> mutable=new ArrayList<>();
        mutable.add(edge);mutable.add(stick("stick"));
        ControlLayout layout=new ControlLayout(mutable);mutable.clear();
        yes(layout.controls.size()==2&&layout.controls.get(0).equals(edge));
        try{layout.controls.clear();throw new AssertionError("mutable layout");}catch(UnsupportedOperationException expected){++checks;}
        yes(layout.equals(ControlLayout.parse(layout.serialize())));
        yes(layout.hashCode()==ControlLayout.parse(layout.serialize()).hashCode());
        yes(ControlLayout.parse("N98CTRL1").controls.isEmpty());
        invalid(()->button("x|y",ControlLayout.Kind.KEY,"x",1,.3f,.7f,.1f,20));
        invalid(()->button("x",ControlLayout.Kind.KEY,"\n",1,.3f,.7f,.1f,20));
        invalid(()->button("x",ControlLayout.Kind.KEY,"\ud800",1,.3f,.7f,.1f,20));
        invalid(()->button("x",ControlLayout.Kind.KEY,"x",0,.3f,.7f,.1f,20));
        invalid(()->button("x",ControlLayout.Kind.KEY,"x",256,.3f,.7f,.1f,20));
        invalid(()->button("x",ControlLayout.Kind.MOUSE,"x",3,.3f,.7f,.1f,20));
        invalid(()->button("x",ControlLayout.Kind.KEY,"x",1,Float.NaN,.7f,.1f,20));
        invalid(()->button("x",ControlLayout.Kind.KEY,"x",1,.3f,Float.POSITIVE_INFINITY,.1f,20));
        invalid(()->button("x",ControlLayout.Kind.KEY,"x",1,-.1f,.7f,.1f,20));
        invalid(()->button("x",ControlLayout.Kind.KEY,"x",1,.3f,.7f,.069f,20));
        invalid(()->button("x",ControlLayout.Kind.KEY,"x",1,.3f,.7f,.351f,20));
        invalid(()->button("x",ControlLayout.Kind.KEY,"x",1,.3f,.7f,.1f,9));
        invalid(()->button("x",ControlLayout.Kind.KEY,"x",1,.3f,.7f,.1f,101));
        invalid(()->new ControlLayout.Control("stick",ControlLayout.Kind.STICK,"s",0,.1f,.1f,.2f,50,1,2,1,3));
        invalid(()->new ControlLayout.Control("stick",ControlLayout.Kind.STICK,"s",1,.1f,.1f,.2f,50,1,2,3,4));
        invalid(()->new ControlLayout(Arrays.asList(edge,edge)));
        invalid(()->new ControlLayout(Collections.singletonList(null)));
        invalid(()->new ControlLayout(Collections.nCopies(33,edge)));
        List<ControlLayout.Control> full=new ArrayList<>();
        for(int i=0;i<32;i++)full.add(key("k"+i,i+1));
        yes(new ControlLayout(full).equals(ControlLayout.parse(new ControlLayout(full).serialize())));
        for(String invalid:new String[]{null,"","N98CTRL2","N98CTRL1\n",layout.serialize()+"\n",
                "N98CTRL1\na|KEY|_w|1|0|0|.1|80|0|0|0|0",
                "N98CTRL1\na|KEY|YQ|1|NaN|0|.1|80|0|0|0|0",
                layout.serialize()+"\n"+layout.serialize().split("\\n")[1],
                new String(new char[16385])})
            yes(ControlLayout.parse(invalid)==null);
        System.out.println("Passed "+checks+" layout/serialization/geometry checks");
    }
}
