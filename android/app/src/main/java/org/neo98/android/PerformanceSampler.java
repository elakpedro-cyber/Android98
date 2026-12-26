package org.neo98.android;

/** Windowed rates from cumulative counters, independent of refresh-mode guesses. */
final class PerformanceSampler {
    static final long WINDOW_NS=750_000_000L;
    static final double UNKNOWN=Double.NaN;
    private long lastUi=-1,lastCallbacks,lastCopies,lastDraws;
    private long lastNative=-1,lastGuest,lastProduced,lastCpu;

    static final class Sample {
        double guest=UNKNOWN,producer=UNKNOWN,draws=UNKNOWN,copies=UNKNOWN,callbacks=UNKNOWN,
               producerIntervalMs=UNKNOWN,cpuPercent=UNKNOWN,gpuPercent=UNKNOWN;
    }
    void reset(){lastUi=lastNative=-1;}
    boolean due(long now){return lastUi<0||now<lastUi||now-lastUi>=WINDOW_NS;}

    private static double rate(long newer,long older,long elapsed){
        if(newer<0||older<0||newer<older||elapsed<=0)return UNKNOWN;
        return (newer-older)*1e9/elapsed;
    }
    Sample sample(long now,long callbacks,long copies,long draws,long[] stats){
        Sample out=new Sample();
        if(lastUi>=0&&now>lastUi){
            long span=now-lastUi;
            out.callbacks=rate(callbacks,lastCallbacks,span);
            out.copies=rate(copies,lastCopies,span);
            out.draws=rate(draws,lastDraws,span);
        }
        lastUi=now;lastCallbacks=callbacks;lastCopies=copies;lastDraws=draws;
        if(stats==null||stats.length<6||stats[5]<0){lastNative=-1;return out;}
        long guest=stats[0],produced=stats[1],cpu=stats[3],stamp=stats[5];
        // Runs reset producer/guest counters but not process CPU or the clock.
        // Never combine two runs, even when the CPU and timestamp are monotonic.
        boolean reset=lastNative<0||stamp<=lastNative
            ||(guest>=0&&lastGuest>=0&&guest<lastGuest)
            ||(produced>=0&&lastProduced>=0&&produced<lastProduced);
        if(!reset){
            long span=stamp-lastNative;
            out.guest=rate(guest,lastGuest,span);
            out.producer=rate(produced,lastProduced,span);
            if(cpu>=0&&lastCpu>=0&&cpu>=lastCpu)
                out.cpuPercent=(cpu-lastCpu)*100.0/span; // 100% = one core
        }
        if(stats[2]>0)out.producerIntervalMs=stats[2]/1000.0;
        if(stats[4]>=0&&stats[4]<=10000)out.gpuPercent=stats[4]/100.0;
        lastNative=stamp;lastGuest=guest;lastProduced=produced;lastCpu=cpu;
        return out;
    }
}
