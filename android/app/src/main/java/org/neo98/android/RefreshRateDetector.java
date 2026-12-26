package org.neo98.android;

import java.util.Arrays;

/**
 * Conservative active-display ceiling plus measured frame delivery.
 * Pure JVM class: feed Choreographer's frame timestamp and a monotonic
 * callback-arrival timestamp. Never infers active mode from supported modes.
 */
final class RefreshRateDetector {
    static final float MAX_HZ=165f, START_HZ=60f;
    private static final int WINDOW=24, MIN_SAMPLES=16, STABLE_WINDOWS=4, IRREGULAR_WINDOWS=24;
    private static final long MIN_NS=3_000_000L, GAP_NS=250_000_000L;
    private static final float[] NOMINAL={20,24,25,30,36,40,45,48,50,55,60,72,75,80,85,90,96,100,105,110,120,125,135,144,150,160,165,180,200,240,300};
    private final long[] frames=new long[WINDOW], arrivals=new long[WINDOW], sortedFrames=new long[WINDOW], sortedArrivals=new long[WINDOW];
    private int count, cursor, confirmations, irregular;
    private long lastFrame=Long.MIN_VALUE,lastArrival=Long.MIN_VALUE;
    private float reported,observed,effective=START_HZ,pending;

    float reported(){return reported;}
    /** Zero until the current measurement is confirmed. */
    float observed(){return observed;}
    float effective(){return effective;}

    /** Resets measurement across Activity pause/resume or display migration. */
    void reset() {
        observed=0;
        effective=ceiling(START_HZ);
        clearEvidence();
    }

    void setReported(float hz) {
        hz=Float.isFinite(hz)&&hz>=30&&hz<=1000?hz:0;
        boolean changed=(reported==0)!=(hz==0)||Math.abs(reported-hz)>1f;
        reported=hz;
        if(changed){
            // A lower active mode is authoritative immediately; a higher one
            // is not sufficient evidence to increase our producer rate.
            observed=0;
            effective=ceiling(effective);
            clearEvidence();
        } else if(observed>0)effective=ceiling(observed);
        else effective=ceiling(effective);
    }

    void frame(long frameTimeNanos,long arrivalNanos) {
        if(lastFrame==Long.MIN_VALUE){
            lastFrame=frameTimeNanos;lastArrival=arrivalNanos;return;
        }
        long f=frameTimeNanos-lastFrame,a=arrivalNanos-lastArrival;
        if(f==0)return; // duplicate callbacks are not new display frames
        if(f<0||a<=0||f>GAP_NS||a>GAP_NS){
            // A single stall or discontinuity does not itself prove a lower
            // refresh mode, but it cannot supply evidence for an upgrade.
            clearEvidence();lastFrame=frameTimeNanos;lastArrival=arrivalNanos;return;
        }
        if(f<MIN_NS)return; // unsupported/implausibly short interval
        lastFrame=frameTimeNanos;lastArrival=arrivalNanos;
        frames[cursor]=f;arrivals[cursor]=a;
        cursor=(cursor+1)%WINDOW;if(count<WINDOW)count++;
        if(count<MIN_SAMPLES)return;

        long[] fs=sortedFrames,as=sortedArrivals; System.arraycopy(frames,0,fs,0,count); System.arraycopy(arrivals,0,as,0,count);
        long sumF=0,sumA=0;
        for(int i=0;i<count;i++){sumF+=fs[i];sumA+=as[i];}
        Arrays.sort(fs,0,count);Arrays.sort(as,0,count);
        double fm=median(fs,count),am=median(as,count);
        boolean frameStable=cluster(fs,count,fm),arrivalStable=cluster(as,count,am);
        // Arrival spans corroborate the vsync timestamps without demanding
        // that every callback arrives at an exactly regular instant.
        boolean clocksAgree=sumA>=sumF*0.85&&sumA<=sumF*1.15;
        float candidate=normalized(1e9/fm);
        boolean stable=frameStable;
        if(!clocksAgree){
            // On contradictory clocks never use the faster estimate.
            // Require a stable slower clock for an upgrade attempt.
            float delivered=normalized(Math.min(1e9/am,1e9*count/sumA));
            candidate=Math.min(candidate,delivered);
            stable=frameStable&&arrivalStable;
        }
        if(stable){
            irregular=0;
            if(Math.abs(pending-candidate)>1f){pending=candidate;confirmations=1;}
            else if(confirmations<STABLE_WINDOWS)confirmations++;
            if(confirmations>=STABLE_WINDOWS){observed=candidate;effective=ceiling(candidate);}
            return;
        }
        pending=0;confirmations=0;
        if(irregular<IRREGULAR_WINDOWS)irregular++;
        if(irregular<IRREGULAR_WINDOWS)return;
        // Sustained uneven delivery cannot justify raising the target.
        // The trimmed mean ignores isolated long/short outliers but includes
        // persistent dropped frames (e.g. alternate missed VSyncs).
        float delivered=normalized(Math.min(1e9/trimmedMean(fs,count),1e9/trimmedMean(as,count)));
        if(delivered<effective-3f){
            observed=delivered;
            effective=ceiling(delivered);
        }
    }

    private float ceiling(float hz){
        // A missing report is not proof of a high active display mode.
        return Math.min(MAX_HZ,Math.min(reported>0?reported:START_HZ,Math.max(30f,hz)));
    }
    private void clearEvidence(){
        count=cursor=confirmations=irregular=0;pending=0;
        lastFrame=lastArrival=Long.MIN_VALUE;
    }
    private static double median(long[] sorted,int n){
        return n%2==0?(sorted[n/2-1]+(double)sorted[n/2])*0.5:sorted[n/2];
    }
    private static boolean cluster(long[] sorted,int n,double mid){
        double tolerance=Math.max(450_000,mid*0.075);
        int matches=0;for(int i=0;i<n;i++)if(Math.abs(sorted[i]-mid)<=tolerance)matches++;
        return matches*3>=n*2; // at least 2/3 coherent intervals
    }
    private static double trimmedMean(long[] sorted,int size){
        int trim=size/10, n=0;long total=0;
        for(int i=trim;i<size-trim;i++){total+=sorted[i];n++;}
        return total/(double)Math.max(1,n);
    }
    private static float normalized(double hz){
        if(!Double.isFinite(hz)||hz<1)return 1f;
        float best=0;double distance=Double.POSITIVE_INFINITY;
        for(float n:NOMINAL){double d=Math.abs(hz-n);if(d<distance){best=n;distance=d;}}
        // Snap timing noise around established display rates; retain arbitrary
        // real rates instead of assuming every device uses the same modes.
        return distance<=Math.max(0.8,best*0.025)?best:(float)Math.round(hz);
    }
}
