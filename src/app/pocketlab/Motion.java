package app.pocketlab;

/**
 * Bounded streaming movement and experimental rhythmic step estimates.
 * No position integration, sample history, sensors or platform access here.
 */
final class Motion {
    private long previous,epoch,lastPeak;
    private double gx,gy,gz,magBase,energy,observed,moving,peak,envelope,above,below,cadence=Double.NaN;
    private int steps,bouts,chain;
    private boolean active,abovePeak,frozen;
    private static final double NS=1e9;
    private static final long MAX_GAP=250_000_000L;
    private static final long MAX_BEAT_INTERVAL=1_300_000_000L;
    boolean accept(long t,double x,double y,double z) {
        double mag=Measurements.magnitude(x,y,z);
        if(frozen || t<=0 || t<=previous || !Measurements.finite(mag) || mag>80) return false;
        if(previous==0 || t-previous>MAX_GAP) {
            previous=epoch=t;
            gx=x;gy=y;gz=z;magBase=mag;envelope=above=below=0;
            active=abovePeak=false; chain=0;lastPeak=0;cadence=Double.NaN;
            return true;
        }
        double dt=(t-previous)/NS;
        previous=t;
        double alpha=1-Math.exp(-dt/.8);
        gx+=alpha*(x-gx);gy+=alpha*(y-gy);gz+=alpha*(z-gz);
        double linear=Measurements.magnitude(x-gx,y-gy,z-gz);
        magBase+=(1-Math.exp(-dt/.6))*(mag-magBase);
        if(t-epoch<=1_000_000_000L) return true;
        observed+=dt; energy+=linear*linear*dt;peak=Math.max(peak,linear);
        envelope+=(1-Math.exp(-dt/.14))*(linear-envelope);
        if(active) {
            if(envelope<.35) below+=dt; else below=0;
            if(below>=.5) {active=false;above=below=0;}
        } else {
            if(envelope>.75) above+=dt; else above=0;
            if(above>=.2) {active=true; bouts++;above=below=0;}
        }
        if(active) moving+=dt;
        double pulse=mag-magBase;
        if(lastPeak>0 && t-lastPeak>MAX_BEAT_INTERVAL){
            chain=0;lastPeak=0;cadence=Double.NaN;
        }
        if(!abovePeak && pulse>=1.05) {
            abovePeak=true;
            if(lastPeak==0) {
                chain=1;lastPeak=t;
            } else {
                long interval=t-lastPeak;
                if(interval>=280_000_000L) {
                    if(interval<=MAX_BEAT_INTERVAL) {
                        int next=chain+1;
                        double instant=60*NS/interval;
                        if(chain>=2 && Measurements.finite(cadence) &&
                                Math.abs(instant-cadence)>.40*cadence){
                            chain=1;cadence=Double.NaN;
                        } else {
                            cadence=Measurements.finite(cadence)?(cadence*.7+instant*.3):instant;
                            chain=Math.min(next,3);
                            if(next==3&&chain==3) steps+=3;
                            else if(next>3) steps++;
                        }
                    } else {
                        chain=1;cadence=Double.NaN;
                    }
                    lastPeak=t;
                }
            }
        } else if(pulse<.25) abovePeak=false;
        return true;
    }
    void freeze(long now){
        cadence=cadence(now); // snapshot before pruning timing inputs
        frozen=true;previous=epoch=lastPeak=0;gx=gy=gz=magBase=envelope=above=below=0;
        active=abovePeak=false;
    }
    int steps(){ return steps; }
    int bouts(){ return bouts; }
    double observedSeconds(){ return observed; }
    double movingSeconds(){ return moving; }
    double rms(){ return observed>0?Math.sqrt(energy/observed):Double.NaN; }
    double peak(){ return observed>0?peak:Double.NaN; }
    double cadence(long now){
        if(chain<3)return Double.NaN;
        if(frozen)return cadence;
        // Both observation continuity and rhythmic peak freshness matter.
        // Check positive ordered timestamps before subtracting.
        if(previous<=0||lastPeak<=0||now<previous||now<lastPeak||
                now-previous>MAX_GAP||now-lastPeak>MAX_BEAT_INTERVAL)return Double.NaN;
        return cadence;
    }
    double distance(double stepLength){ return Measurements.finite(stepLength)&&stepLength>=.2&&stepLength<=2?stepLength*steps:Double.NaN; }
}
