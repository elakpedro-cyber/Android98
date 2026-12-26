package org.neo98.android;

public final class PerformanceSamplerTest {
    private static int count;
    private static void check(boolean ok,String why){count++;if(!ok)throw new AssertionError(why);}
    private static void near(double got,double expected,String why){check(Math.abs(got-expected)<0.00001,why+": "+got);}
    private static void unknown(double got,String why){check(Double.isNaN(got),why+": "+got);}
    private static long[] stats(long guest,long produced,long interval,long cpu,long gpu,long stamp){
        return new long[]{guest,produced,interval,cpu,gpu,stamp};
    }
    public static void main(String[] args){
        PerformanceSampler model=new PerformanceSampler();
        check(model.due(1_000_000_000L),"first sample");
        PerformanceSampler.Sample s=model.sample(1_000_000_000L,0,0,0,stats(10,20,0,100_000_000,0,10_000_000_000L));
        unknown(s.guest,"first native counter");unknown(s.callbacks,"first callbacks");
        unknown(s.producerIntervalMs,"no producer interval yet");near(s.gpuPercent,0,"valid 0 GPU");
        check(!model.due(1_749_999_999L),"cadence");check(model.due(1_750_000_000L),"750ms cadence");
        s=model.sample(2_000_000_000L,120,30,45,stats(40,80,16667,2_600_000_000L,4375,11_000_000_000L));
        near(s.guest,30,"guest changed pictures");near(s.producer,60,"producer FPS");
        near(s.callbacks,120,"real callbacks");near(s.copies,30,"changed frame transfers");near(s.draws,45,"draw callbacks");
        near(s.producerIntervalMs,16.667,"mean producer interval");near(s.cpuPercent,250,"process CPU multi-core");
        near(s.gpuPercent,43.75,"GPU device usage");
        s=model.sample(3_000_000_000L,285,30,45,stats(40,245,6061,2_700_000_000L,-1,12_000_000_000L));
        near(s.guest,0,"static desktop unchanged");near(s.producer,165,"actual producer 165");near(s.callbacks,165,"callbacks");
        near(s.draws,0,"no forced redraw count");near(s.copies,0,"no frame uploads");
        unknown(s.gpuPercent,"GPU denied");near(s.cpuPercent,10,"low CPU");
        // Rate windows use separate clocks, not a display refresh target.
        s=model.sample(4_000_000_000L,345,60,100,stats(100,365,6670,2_900_000_000L,10000,14_000_000_000L));
        near(s.guest,30,"native elapsed two sec");near(s.producer,60,"native timebase");
        near(s.callbacks,60,"UI elapsed one sec");near(s.copies,30,"UI copy timebase");near(s.draws,55,"UI draw timebase");
        near(s.gpuPercent,100,"100 GPU");
        s=model.sample(5_000_000_000L,400,65,105,stats(1,2,0,3_000_000_000L,10001,15_000_000_000L));
        unknown(s.guest,"guest reset");unknown(s.producer,"producer reset");unknown(s.cpuPercent,"session CPU reset baseline");
        unknown(s.gpuPercent,"invalid GPU range");near(s.callbacks,55,"UI continues across native counter reset");
        s=model.sample(6_000_000_000L,460,80,125,stats(31,62,16000,-1,-1,16_000_000_000L));
        near(s.guest,30,"rate after reset");near(s.producer,60,"producer after reset");unknown(s.cpuPercent,"CPU denied");
        s=model.sample(7_000_000_000L,520,80,130,null);
        unknown(s.guest,"JNI unavailable");unknown(s.producer,"no stale sample");near(s.callbacks,60,"Android independent of JNI");
        s=model.sample(8_000_000_000L,580,80,130,stats(40,80,10000,4_000_000_000L,5000,18_000_000_000L));
        unknown(s.guest,"native recovery needs baseline");near(s.gpuPercent,50,"GPU gauge immediate");
        s=model.sample(9_000_000_000L,640,95,145,stats(50,90,10000,4_100_000_000L,-1,18_000_000_000L));
        unknown(s.guest,"same timestamp");unknown(s.cpuPercent,"same timestamp CPU");
        model.reset();check(model.due(10_000_000_000L),"pause/resume");
        s=model.sample(10_000_000_000L,0,0,145,stats(50,90,0,4_100_000_000L,-1,20_000_000_000L));
        unknown(s.draws,"reset draw baseline");unknown(s.guest,"reset native baseline");
        s=model.sample(11_000_000_000L,60,10,170,new long[]{1,2,3});
        unknown(s.producer,"invalid JNI array");near(s.draws,25,"draw counter baseline");
        check(model.due(10_000_000_000L),"clock moved backwards");
        System.out.println("Passed "+count+" OSD sampling, clock, reset and availability checks.");
    }
}
