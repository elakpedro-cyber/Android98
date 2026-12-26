package org.neo98.android;

public final class ControlEditorStateTest {
    private static int n;
    private static void check(boolean condition,String why){n++;if(!condition)throw new AssertionError(why);}
    public static void main(String[] args){
        ControlLayout original=ControlLayout.defaults(InputProfile.WASD);
        ControlEditorState state=new ControlEditorState(original);
        check(!state.dirty(),"new draft unchanged");
        check(state.controls().size()==original.controls.size(),"all template controls");
        ControlLayout.Control first=original.controls.get(0);
        state.select(first.id);check(state.selected()==first,"selection");
        float x=ControlLayout.centerX(first,1000,500),y=ControlLayout.centerY(first,1000,500);
        check(state.hit(x,y,1000,500)!=null,"hit template");
        state.move(.5f,.4f);check(state.dirty(),"move marks edited");
        check(state.selected().x==.5f&&state.selected().y==.4f,"normalized coordinates");
        check(original.controls.get(0).x==first.x,"original unchanged");
        state.move(-10,2);check(state.selected().x==0&&state.selected().y==1,"clamped");
        state.move(Float.NaN,0);check(state.selected().y==1,"invalid drag ignored");
        state.deleteSelected();check(state.selected()==null&&state.controls().size()==original.controls.size()-1,"delete");
        check(state.add(ControlLayout.Kind.KEY,'X',"Jump",false),"add key");
        String id=state.selected().id;check(state.selected().code=='X',"key identity");
        ControlLayout.Control old=state.selected();
        state.replace(new ControlLayout.Control(id,old.kind,"Fire",'F',old.x,old.y,.20f,55,0,0,0,0));
        check(state.selected().label.equals("Fire")&&state.selected().opacity==55&&state.selected().size==.2f,"properties");
        check(state.add(ControlLayout.Kind.MOUSE,2,"RMB",false),"add mouse");
        check(state.selected().code==2,"mouse assignment");
        check(state.add(ControlLayout.Kind.STICK,0,"WASD",false),"add stick");
        check(state.selected().up=='W'&&state.selected().left=='A',"WASD mapping");
        check(state.add(ControlLayout.Kind.STICK,0,"Arrows",true),"add arrows");
        ControlLayout.Control stick=state.selected();
        check(stick.up==38&&stick.left==37&&stick.down==40&&stick.right==39,"arrows mapping");
        float cx=ControlLayout.centerX(stick,1000,500),cy=ControlLayout.centerY(stick,1000,500),
            half=ControlLayout.pixelSize(stick,1000,500)/2;
        check(state.hit(cx,cy,1000,500).id.equals(stick.id),"topmost stick hit");
        check(state.hit(cx+half*.95f,cy+half*.95f,1000,500)==null,"stick corner transparent");
        ControlLayout saved=state.snapshot();
        check(ControlLayout.parse(saved.serialize()).equals(saved),"save round trip");
        state.reset(original);check(!state.dirty()&&state.selected()==null,"reset original");
        state.reset(ControlLayout.defaults(InputProfile.DIRECT));check(state.controls().isEmpty(),"empty template");
        for(int i=0;i<ControlLayout.MAX_CONTROLS;i++)check(state.add(ControlLayout.Kind.KEY,'A',"A",false),"bounded addition");
        check(!state.add(ControlLayout.Kind.KEY,'B',"B",false),"cap controls");
        check(state.snapshot().controls.size()==32,"snapshot max");
        check(InputProfile.CUSTOM.overlay()&&InputProfile.parse("CUSTOM",InputProfile.DESKTOP)==InputProfile.CUSTOM,"custom profile");
        System.out.println("Passed "+n+" control editor draft/geometry/persistence checks.");
    }
}
