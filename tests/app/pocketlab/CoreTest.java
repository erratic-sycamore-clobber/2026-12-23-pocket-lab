package app.pocketlab;

public final class CoreTest {
    static int checks;
    static void check(boolean b, String description) {
        checks++;
        if (!b) throw new AssertionError(description);
    }
    static void near(double expected, double actual, double tolerance, String message) {
        check(Double.isFinite(actual) && Math.abs(expected-actual)<=tolerance, message+": "+actual);
    }
    static final long NS=1_000_000_000L;
    static void feed(Motion m, int seconds, int hz, double rhythm, double amplitude, double x, double y, double z) {
        double norm=Math.sqrt(x*x+y*y+z*z);
        for(int i=0;i<seconds*hz;i++){
            double wave=amplitude*Math.sin(2*Math.PI*rhythm*i/hz);
            m.accept(NS+(long)((double)i*NS/hz),x+wave*x/norm,y+wave*y/norm,z+wave*z/norm);
        }
    }
    public static void main(String[] args) {
        Motion still=new Motion();
        feed(still,30,50,0,0,0,0,9.81);
        check(still.steps()==0,"stationary no footsteps");
        check(still.bouts()==0,"stationary no motion bouts");
        near(28.98,still.observedSeconds(),.1,"warm-up excluded from time");
        near(0,still.movingSeconds(),.001,"stationary not moving");
        near(0,still.rms(),.001,"no phantom acceleration");
        Motion side=new Motion();
        feed(side,30,25,0,0,9.81,0,0);
        check(side.steps()==0&&side.bouts()==0,"static side orientation");
        Motion walk=new Motion();
        feed(walk,30,50,2,2.6,0,0,9.81);
        check(walk.steps()>=54&&walk.steps()<=59,"known 2Hz synthetic step rhythm");
        check(walk.bouts()==1,"sustained movement one episode");
        check(walk.movingSeconds()>25,"sustained motion time");
        near(120,walk.cadence(31*NS-20_000_000L),2,"cadence");
        near(walk.steps()*.72,walk.distance(.72),1e-9,"distance multiplication");
        int counted=walk.steps();double observedBeforeFreeze=walk.observedSeconds();
        walk.freeze(31*NS-20_000_000L);
        check(!walk.accept(99*NS,0,0,9.81),"frozen summary refuses samples");
        check(walk.steps()==counted&&walk.observedSeconds()==observedBeforeFreeze,"freeze retains only derived summary");
        check(Double.isNaN(walk.distance(0))&&Double.isNaN(walk.distance(3)),"invalid step length is unavailable");
        Motion stalled=new Motion();
        feed(stalled,30,50,2,2.6,0,0,9.81);
        long last=31*NS-20_000_000L;
        check(Double.isFinite(stalled.cadence(last)),"cadence fresh after valid reading");
        check(!stalled.accept(last+300_000_000L,Double.NaN,0,0),"invalid input not accepted");
        check(Double.isNaN(stalled.cadence(last+300_000_000L)),"invalid input cannot refresh cadence");
        int oldSteps=stalled.steps();
        check(stalled.accept(last+400_000_000L,0,0,9.81)&&Double.isNaN(stalled.cadence(last+400_000_000L)),"valid gap resets rhythm");
        check(stalled.steps()==oldSteps,"gap preserves historical count");
        Motion walk25=new Motion();
        feed(walk25,30,25,2,2.6,9.81,0,0);
        check(Math.abs(walk.steps()-walk25.steps())<=1,"sample-rate and orientation stability");
        Motion pulse=new Motion();
        for(int i=0;i<200;i++) pulse.accept(NS+i*20_000_000L,0,0,9.81+(i>=80&&i<90?3:0));
        check(pulse.steps()==0,"single motion is not a step");
        Motion invalid=new Motion();
        check(!invalid.accept(-1,0,0,9.8),"negative timestamp");
        check(!invalid.accept(NS,Double.NaN,0,0),"NaN");
        check(!invalid.accept(NS,0,Double.POSITIVE_INFINITY,0),"infinity");
        check(!invalid.accept(NS,300,0,0),"extreme acceleration");
        check(invalid.accept(NS,0,0,9.8),"valid");
        check(!invalid.accept(NS,0,0,9.8),"duplicate timestamp");
        check(!invalid.accept(NS-1,0,0,9.8),"reversed timestamp");
        invalid.accept(100*NS,0,0,9.8);
        near(0,invalid.observedSeconds(),0,"gap is not measured time");
        check(invalid.steps()==0,"gap not step");
        Motion gap=new Motion();
        for(int i=0;i<100;i++)gap.accept(NS+i*20_000_000L,0,0,9.81);
        double observed=gap.observedSeconds();
        gap.accept(20*NS,0,0,9.81);
        near(observed,gap.observedSeconds(),0,"gap retains observed totals without inventing elapsed time");
        for(int i=1;i<25;i++)gap.accept(20*NS+i*20_000_000L,0,0,9.81+Math.sin(i*.25)*3);
        check(gap.steps()==0,"new warmup blocks false post-gap counts");
        near(0,Measurements.relativeHeight(1013.25,1013.25),0,"relative altitude baseline");
        check(Measurements.relativeHeight(1013.25,1000)>0,"lower pressure higher estimate");
        check(Measurements.relativeHeight(1013.25,1020)<0,"higher pressure lower estimate");
        check(Double.isNaN(Measurements.relativeHeight(0,1000)),"zero reference rejected");
        check(Double.isNaN(Measurements.relativeHeight(1000,Double.NaN)),"invalid pressure rejected");
        near(5,Measurements.wrapHeading(365),0,"heading wrap");
        near(359,Measurements.wrapHeading(-1),0,"negative heading wrap");
        near(0,Measurements.tilt(0,0,9.81),1e-8,"flat tilt");
        near(90,Measurements.tilt(0,9.81,0),1e-8,"upright tilt");
        near(0,Measurements.tilt(0,0,-9.81),1e-8,"face down flat tilt");
        check(Double.isNaN(Measurements.tilt(0,0,0)),"zero vector");
        check(Double.isNaN(Measurements.tilt(0,Double.NaN,0)),"bad tilt");
        near(57.2957795,Math.toDegrees(Measurements.magnitude(0,0,1)),.0001,"gyro radians conversion");
        check(SampleGate.admit(4,4,100L,100L,101L),"current session accepted");
        check(!SampleGate.admit(3,4,100L,100L,101L),"stale session rejected");
        check(!SampleGate.admit(4,4,100L,99L,101L),"stale hardware event rejected");
        check(!SampleGate.admit(4,4,100L,103L,101L),"future sensor event rejected");
        check(!SampleGate.admit(0,0,100L,100L,101L),"inactive session rejected");
        // Independent oracle: exact waveform cycle count, with warm-up/edge tolerance.
        // Not a human walking-accuracy measurement; synthetic periodic traces only.
        double[][] axes={{0,0,9.81},{9.81,0,0},{0,-9.81,0},{5.6638,5.6638,5.6638}};
        for(double[] axis:axes) for(int hz:new int[]{25,40,50}) for(double rhythm:new double[]{.8,1.25,1.5,2,2.5}){
            Motion periodic=new Motion();
            feed(periodic,30,hz,rhythm,2.6,axis[0],axis[1],axis[2]);
            check(Math.abs(periodic.steps()-29*rhythm)<=3,"oracle periodic steps "+hz+" Hz / "+rhythm+" cadence; got "+periodic.steps());
            check(Math.abs(periodic.cadence(NS+(long)((double)(30*hz-1)*NS/hz))-60*rhythm)<=5,"oracle periodic cadence");
            check(periodic.movingSeconds()>=0&&periodic.movingSeconds()<=periodic.observedSeconds(),"time partition");
        }
        Motion rotated=new Motion();
        for(int i=0;i<1500;i++){
            double phase=i*2*Math.PI/400;
            rotated.accept(NS+i*20_000_000L,9.81*Math.sin(phase),0,9.81*Math.cos(phase));
        }
        check(rotated.steps()==0,"rotation without magnitude change is not steps");
        check(!SampleGate.admit(4,4,100L,100L,2_000_000_000L),"old queued sample age capped");
        Motion endurance=new Motion();
        feed(endurance,600,50,0,0,0,0,9.81);
        check(endurance.steps()==0&&endurance.bouts()==0,"30,000 sample stationary endurance");
        near(598.98,endurance.observedSeconds(),.1,"endurance elapsed accounting");
        System.out.println("PASS "+checks+" synthetic computations and admission checks. Physical sensor quality not tested.");
    }
}
