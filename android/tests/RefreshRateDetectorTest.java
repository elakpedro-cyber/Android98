package org.neo98.android;

public final class RefreshRateDetectorTest {
    static int checks;
    static final class Feed {
        final RefreshRateDetector d=new RefreshRateDetector();
        long frame=1_000_000_000L, wall=1_002_000_000L;
        Feed(float reported){d.setReported(reported);d.frame(frame,wall);}
        void tick(double fHz,double wallHz){step(Math.round(1e9/fHz),Math.round(1e9/wallHz));}
        void step(long frameDelta,long wallDelta){frame+=frameDelta;wall+=wallDelta;d.frame(frame,wall);}
        void run(double hz,int count){for(int i=0;i<count;i++)tick(hz,hz);}
        void rates(float reported,float observed,float effective){
            near(d.reported(),reported,"reported");near(d.observed(),observed,"observed");near(d.effective(),effective,"effective");
        }
    }
    static void near(float actual,float expected,String label){
        if(Math.abs(actual-expected)>0.6f)throw new AssertionError(label+" = "+actual+" expected "+expected);
        ++checks;
    }
    static void yes(boolean value,String label){if(!value)throw new AssertionError(label);++checks;}
    public static void main(String[] args){
        for(int hz:new int[]{60,90,120,144,165}){
            Feed f=new Feed(hz); f.rates(hz,0,60);
            f.run(hz,10); near(f.d.effective(),60,"cannot upgrade early");
            f.run(hz,20); f.rates(hz,hz,hz);
        }
        Feed f=new Feed(165);f.run(60,35);f.rates(165,60,60);
        f.run(165,35);f.rates(165,165,165);
        f.run(60,36);f.rates(165,60,60);
        f.run(90,36);f.rates(165,90,90);
        f.run(144,36);f.rates(165,144,144);
        f.d.setReported(120);near(f.d.effective(),120,"drop immediately on active report");
        f.run(120,30);f.rates(120,120,120);
        f.d.setReported(165);near(f.d.effective(),120,"report alone cannot raise");
        f.run(165,30);f.rates(165,165,165);
        f.d.setReported(60);near(f.d.effective(),60,"Armer off immediately caps to 60");
        f.run(60,30);f.rates(60,60,60);
        f.d.setReported(165);near(f.d.effective(),60,"Armer on needs actual observation");
        f.run(165,30);f.rates(165,165,165);
        f.d.reset();f.rates(165,0,60);
        f.run(165,30);f.rates(165,165,165);

        f=new Feed(120.00001f);f.run(165,36);f.rates(120,165,120);
        f=new Feed(0);f.run(165,36);f.rates(0,165,60);
        f=new Feed(240);f.run(240,36);f.rates(240,240,165);
        f=new Feed(30);f.run(30,36);f.rates(30,30,30);
        f=new Feed(15);f.run(15,36);f.rates(0,15,30);
        f=new Feed(100);f.run(100,36);f.rates(100,100,100);
        f=new Feed(119.88f);f.run(119.88,40);f.rates(119.88f,120,119.88f);

        // A 60Hz stream with sporadic short timestamps must never certify
        // high rate; duplicate or non-monotonic timestamps cannot count.
        f=new Feed(165);
        for(int i=0;i<80;i++){if(i%8==0)f.step(6_060_606,6_060_606);else f.tick(60,60);}
        f.rates(165,60,60);
        for(int i=0;i<50;i++){f.wall+=10_000;f.d.frame(f.frame,f.wall);}
        near(f.d.effective(),60,"duplicates don't invent frames");
        f.step(-100,10_000);near(f.d.effective(),60,"timestamp discontinuity");
        f.run(60,35);f.rates(165,60,60);
        // The callback's wall arrival time does not corroborate purported
        // fast frame timestamps. A 60Hz process must stay capped at 60.
        f=new Feed(165);
        for(int i=0;i<40;i++)f.tick(165,60);
        f.rates(165,60,60);
        f=new Feed(60);
        for(int i=0;i<40;i++)f.tick(60,165);
        near(f.d.effective(),60,"faster arrival cannot override slower frame cadence");

        // Isolated missed frames and arrival jitter keep the measured mode.
        f=new Feed(144);f.run(144,30);
        for(int i=0;i<90;i++){
            long base=Math.round(1e9/144),jitter=(i%2==0?650_000:-650_000);
            long duration=(i%8==0?base*2:base);
            f.step(duration,duration+jitter);
            near(f.d.effective(),144,"jank must not downshift each missed frame");
        }
        f.rates(144,144,144);
        f.step(500_000_000,500_000_000);near(f.d.effective(),144,"single long stall is not a mode switch");
        f.run(144,30);f.rates(144,144,144);

        // A high measured mode with sustained alternating delivered 120/60
        // intervals settles around 80Hz rather than manufacturing 120.
        f=new Feed(120);f.run(120,30);
        for(int i=0;i<90;i++)f.tick(i%2==0?120:60,i%2==0?120:60);
        near(f.d.effective(),80,"sustained irregular lower delivered cadence");
        f.run(120,40);f.rates(120,120,120);

        // A brief false fast burst does not overcome the observation window.
        f=new Feed(165);f.run(60,30);f.run(165,5);f.run(60,20);f.rates(165,60,60);
        System.out.println("Passed "+checks+" active/measured refresh checks");
    }
}
