#!/usr/bin/env python3
"""Execute exact production session stop/render/freshness methods with synthetic clock.
No platform dispatch, sensors or UI claims."""
from pathlib import Path
import tempfile,subprocess
root=Path(__file__).resolve().parents[1]
src=(root/"src/app/pocketlab/MainActivity.java").read_text()
def get(signature):
    first=src.index(signature); brace=src.index("{",first); depth=1; end=brace+1
    while depth:
        depth+=(src[end]=="{")-(src[end]=="}");end+=1
    return src[first:end]
session="\n".join(get(k) for k in ("void discardLiveInputs()","private boolean recent(int type)","String results()","private void fallbackHeading()","private void updateHeading(","private void invalidate(","@Override public void onSensorChanged(","@Override public void onAccuracyChanged("))
if "private boolean recentAt(" in src:session+="\n"+get("private boolean recentAt(")
if "private void refreshHeadingSource(" in src:session+="\n"+get("private void refreshHeadingSource(")
activity="\n".join(get(k) for k in ("private void stopReading()","private void discardSession(String notice)"))
stub=r'''
package app.pocketlab;
import java.util.*;
public class OrientationStop {
 enum Tool {MOTION,ORIENTATION,ENVIRONMENT,POWER}
 static class Sensor {
  static final int TYPE_MAGNETIC_FIELD=1,TYPE_GRAVITY=2,TYPE_ROTATION_VECTOR=3,TYPE_GYROSCOPE=4,
    TYPE_LIGHT=5,TYPE_PRESSURE=6,TYPE_PROXIMITY=7,TYPE_AMBIENT_TEMPERATURE=8,TYPE_RELATIVE_HUMIDITY=9,TYPE_ACCELEROMETER=10;
  final int type;
  Sensor(int type){this.type=type;}
  int getType(){return type;}float getMaximumRange(){return 10;}
 }
 static class SensorEvent {
  final Sensor sensor;final long timestamp;final int accuracy;final float[] values;
  SensorEvent(Sensor s,long t,int a,float... v){sensor=s;timestamp=t;accuracy=a;values=v;}
 }
 static class SensorManager {
  static final int SENSOR_STATUS_ACCURACY_MEDIUM=2;
  static void getRotationMatrixFromVector(float[] matrix,float[] v){matrix[0]=(float)Math.PI/4;}
  static boolean getRotationMatrix(float[] matrix,float[] ignored,float[] gravity,float[] magnetic){
   matrix[0]=(float)Math.PI/2;return gravity.length==3&&magnetic.length==3;
  }
  static void getOrientation(float[] matrix,float[] a){a[0]=matrix[0];a[1]=0;a[2]=0;}
 }
 static class SystemClock {static long now=10_000_000_000L;static long elapsedRealtimeNanos(){return now;}}
 static class Handler {void removeCallbacks(Runnable r){}}
 static class Manager {void unregisterListener(Session s){}}
 static class Status {void setText(String s){}}
 final Handler ui=new Handler(); final Runnable ticker=()->{};final Manager manager=new Manager();final Status status=new Status();
 Session live,summary;long revision;
 boolean owns(Session s){return s!=null&&s==live;}double stepLength=.72;
 boolean has(int type){return true;}
 int orientationSource(){return Sensor.TYPE_GRAVITY;}
 void renderReading(){}void refreshActions(){}
 void line(StringBuilder b,String label,double value,String units,int places){b.append(label).append("=").append(Double.isFinite(value)?value:"Unavailable").append("\n");}
 class Session {
  final Tool tool;
  final long id=1,start=1;
  Session(Tool tool){this.tool=tool;}
  final Motion motion=new Motion();
  final HashMap<Integer,Sensor> registered=new HashMap<>();
  final HashMap<Integer,Long> stamps=new HashMap<>();
  float[] gravity,magnetic;
  boolean rotationSeen;
  int tiltSource=Sensor.TYPE_GRAVITY;
  int magneticAccuracy=SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM,rotationAccuracy;
  double tilt=10,field=20,heading=30,gyro=40;
  double lux,pressure,pressure0,humidity,temp,proximity,range,level,voltage,batteryTemp,current;
 SESSION
 }
 ACTIVITY
 static int checks;
 static void check(boolean ok,String label){checks++;if(!ok)throw new AssertionError(label);}
 static Session fill(OrientationStop a,boolean rotation,long age){
  Session s=a.new Session(Tool.ORIENTATION);a.live=s;s.rotationSeen=rotation;
  for(int t=1;t<=4;t++)s.stamps.put(t,SystemClock.now-age);
  s.gravity=new float[]{1};s.magnetic=new float[]{2};
  return s;
 }
 static Session fallbackPair(OrientationStop a,long rotationAge){
  Session s=fill(a,true,100_000_000L);
  s.stamps.put(Sensor.TYPE_ROTATION_VECTOR,SystemClock.now-rotationAge);
  s.gravity=new float[]{0,0,9.81f};s.magnetic=new float[]{15,30,0};
  return s;
 }
 static boolean fallbackVisible(Session s){
  return Double.isFinite(s.heading)&&Math.abs(s.heading-90)<.0001;
 }
 static Session walk(OrientationStop a){
  Session s=a.new Session(Tool.MOTION);a.live=s;
  for(int i=0;i<1500;i++)s.motion.accept(1_000_000_000L+i*20_000_000L,0,0,9.81+2.6*Math.sin(2*Math.PI*2*i/50));
  SystemClock.now=1_000_000_000L+1499*20_000_000L;
  return s;
 }
 public static void main(String[] args){
  OrientationStop a=new OrientationStop();
  for(boolean rotation:new boolean[]{true,false}){
   Session stale=fill(a,rotation,2_000_000_001L);
   String before=stale.results();
   check(!before.contains("10.0")&&!before.contains("20.0")&&!before.contains("30.0")&&!before.contains("40.0"),"live stale unavailable");
   a.stopReading();
   check(before.equals(stale.results()),"Stop must not resurrect stale orientation values, rotation="+rotation);
   check(stale.stamps.isEmpty()&&stale.gravity==null&&stale.magnetic==null,"Stop retains no timestamps or vectors");
   Session fresh=fill(a,rotation,2_000_000_000L);
   before=fresh.results();a.stopReading();
   check(before.equals(fresh.results())&&before.contains("30.0"),"boundary-fresh values retained");
   SystemClock.now+=3_000_000_000L;
   check(before.equals(fresh.results()),"stopped summary frozen");
  }
  Session mixed=fill(a,false,100_000_000L);mixed.stamps.remove(Sensor.TYPE_MAGNETIC_FIELD);
  String before=mixed.results();a.stopReading();
  check(before.equals(mixed.results())&&!before.contains("30.0")&&!before.contains("20.0")&&before.contains("10.0"),"missing fallback input cannot resurrect heading");
  a.discardSession("Cleared");check(a.live==null&&a.summary==null,"clear discards summary");
  Session preferred=fallbackPair(a,2_000_000_000L);
  check(preferred.results().contains("Magnetic heading=30.0")&&preferred.rotationSeen,
   "preferred rotation vector wins while fresh");
  SystemClock.now++;
  preferred.results();
  check(fallbackVisible(preferred)&&!preferred.rotationSeen,
   "expired preferred vector must yield to a fresh calibrated pair");
  Sensor preferredSensor=new Sensor(Sensor.TYPE_ROTATION_VECTOR);
  preferred.registered.put(Sensor.TYPE_ROTATION_VECTOR,preferredSensor);
  preferred.onSensorChanged(new SensorEvent(preferredSensor,SystemClock.now,2,0,0,0,1));
  check(preferred.rotationSeen&&Math.abs(preferred.heading-45)<.0001,
   "valid returning preferred stream restores preference");
  SystemClock.now+=2_000_000_001L;
  long freshTime=SystemClock.now;
  preferred.stamps.put(Sensor.TYPE_GRAVITY,freshTime);
  preferred.stamps.put(Sensor.TYPE_MAGNETIC_FIELD,freshTime);
  preferred.results();
  check(fallbackVisible(preferred),"fallback restored after another preferred stall");
  a.stopReading();
  check(fallbackVisible(preferred)&&preferred.results().contains("Magnetic heading=90."),
   "Stop freezes fresh fallback heading");
  Session immediate=fallbackPair(a,2_000_000_001L);
  a.stopReading();
  check(fallbackVisible(immediate)&&immediate.results().contains("Magnetic heading=90."),
   "Stop before render also snapshots fallback");
  Session stalePair=fallbackPair(a,2_000_000_001L);
  stalePair.stamps.put(Sensor.TYPE_MAGNETIC_FIELD,SystemClock.now-2_100_000_000L);
  check(stalePair.results().contains("Magnetic heading=Unavailable"),"stale fallback not displayed");
  a.stopReading();
  check(stalePair.results().contains("Magnetic heading=Unavailable"),"stale fallback not resurrected");
  Session uncalibrated=fallbackPair(a,2_000_000_001L);uncalibrated.magneticAccuracy=1;
  check(uncalibrated.results().contains("Magnetic heading=Unavailable"),"uncalibrated fallback refused");
  Session mismatch=fallbackPair(a,2_000_000_001L);
  mismatch.stamps.put(Sensor.TYPE_MAGNETIC_FIELD,SystemClock.now-700_000_000L);
  check(mismatch.results().contains("Magnetic heading=Unavailable"),"mismatched pair refused");
  Session alternate=fill(a,false,100_000_000L);
  alternate.tiltSource=Sensor.TYPE_ACCELEROMETER;
  alternate.stamps.remove(Sensor.TYPE_GRAVITY);
  alternate.stamps.put(Sensor.TYPE_ACCELEROMETER,SystemClock.now-100_000_000L);
  alternate.gravity=new float[]{0,0,9.81f};alternate.magnetic=new float[]{15,30,0};
  Sensor accelerometer=new Sensor(Sensor.TYPE_ACCELEROMETER);
  Sensor magnetometer=new Sensor(Sensor.TYPE_MAGNETIC_FIELD);
  alternate.registered.put(Sensor.TYPE_ACCELEROMETER,accelerometer);
  alternate.registered.put(Sensor.TYPE_MAGNETIC_FIELD,magnetometer);
  alternate.onSensorChanged(new SensorEvent(accelerometer,SystemClock.now,2,0,0,9.81f));
  alternate.onSensorChanged(new SensorEvent(magnetometer,SystemClock.now,2,15,30,0));
  check(alternate.results().contains("Tilt=0.0")&&fallbackVisible(alternate),
   "registered accelerometer and fresh magnetic vector give tilt and heading");
  String alternateBefore=alternate.results();a.stopReading();
  check(alternateBefore.equals(alternate.results()),"Stop preserves fresh alternate orientation");
  Session staleAlternate=fill(a,false,100_000_000L);
  staleAlternate.tiltSource=Sensor.TYPE_ACCELEROMETER;
  staleAlternate.stamps.put(Sensor.TYPE_ACCELEROMETER,SystemClock.now-2_000_000_001L);
  check(staleAlternate.results().contains("Tilt=Unavailable")&&staleAlternate.results().contains("Magnetic heading=Unavailable"),
   "stale alternate not masked by irrelevant fresh gravity timestamp");
  a.stopReading();check(staleAlternate.results().contains("Tilt=Unavailable")&&staleAlternate.results().contains("Magnetic heading=Unavailable"),
   "Stop cannot resurrect expired alternate values");
  // Accuracy notifications describe sensor state, not a fresh calibrated sample.
  Session calibration=a.new Session(Tool.ORIENTATION);a.live=calibration;
  Sensor gravitySensor=new Sensor(Sensor.TYPE_GRAVITY);
  Sensor magneticSensor=new Sensor(Sensor.TYPE_MAGNETIC_FIELD);
  calibration.registered.put(Sensor.TYPE_GRAVITY,gravitySensor);
  calibration.registered.put(Sensor.TYPE_MAGNETIC_FIELD,magneticSensor);
  calibration.onSensorChanged(new SensorEvent(gravitySensor,SystemClock.now,2,0,0,9.81f));
  calibration.onSensorChanged(new SensorEvent(magneticSensor,SystemClock.now,0,15,30,0));
  check(calibration.results().contains("Magnetic heading=Unavailable"),"unreliable sample not used");
  calibration.onAccuracyChanged(magneticSensor,2);
  check(calibration.results().contains("Magnetic heading=Unavailable"),
   "accuracy improvement without new sample must not retroactively calibrate unreliable vector");
  SystemClock.now+=20_000_000L;
  calibration.onSensorChanged(new SensorEvent(magneticSensor,SystemClock.now,2,15,30,0));
  check(fallbackVisible(calibration),"fresh medium sample establishes heading");
  calibration.onAccuracyChanged(magneticSensor,0);
  check(calibration.results().contains("Magnetic heading=Unavailable"),"accuracy downgrade immediately revokes heading");
  calibration.onAccuracyChanged(magneticSensor,3);
  check(calibration.results().contains("Magnetic heading=Unavailable"),"accuracy recovery alone cannot resurrect revoked heading");
  calibration.onAccuracyChanged(new Sensor(Sensor.TYPE_MAGNETIC_FIELD),3);
  check(calibration.results().contains("Magnetic heading=Unavailable"),"foreign sensor notification ignored");
  SystemClock.now+=20_000_000L;
  calibration.onSensorChanged(new SensorEvent(magneticSensor,SystemClock.now,3,15,30,0));
  check(fallbackVisible(calibration),"fresh calibrated sample restores heading");
  Sensor rotationSensor=new Sensor(Sensor.TYPE_ROTATION_VECTOR);
  calibration.registered.put(Sensor.TYPE_ROTATION_VECTOR,rotationSensor);
  calibration.onSensorChanged(new SensorEvent(rotationSensor,SystemClock.now,2,0,0,0,1));
  check(calibration.rotationSeen&&Math.abs(calibration.heading-45)<.0001,"fresh preferred rotation wins");
  calibration.onAccuracyChanged(rotationSensor,0);
  check(!calibration.rotationSeen&&fallbackVisible(calibration),"rotation downgrade falls back to calibrated magnetic pair");
  calibration.onAccuracyChanged(rotationSensor,3);
  check(!calibration.rotationSeen&&fallbackVisible(calibration),"rotation upgrade without event never reselects old vector");
  SystemClock.now+=20_000_000L;
  calibration.onSensorChanged(new SensorEvent(rotationSensor,SystemClock.now,3,0,0,0,1));
  check(calibration.rotationSeen&&Math.abs(calibration.heading-45)<.0001,"fresh rotation accuracy restores preference");
  calibration.onAccuracyChanged(magneticSensor,1);
  check(calibration.rotationSeen&&Math.abs(calibration.heading-45)<.0001,"magnetic downgrade does not replace valid preferred rotation");
  calibration.onAccuracyChanged(rotationSensor,0);
  check(calibration.results().contains("Magnetic heading=Unavailable"),"no fallback from revoked magnetic vector");
  calibration.onAccuracyChanged(magneticSensor,2);
  a.stopReading();
  check(calibration.results().contains("Magnetic heading=Unavailable"),"Stop cannot freeze re-promoted old vector");
  calibration.onAccuracyChanged(magneticSensor,3);
  check(calibration.results().contains("Magnetic heading=Unavailable"),"revoked session ignores accuracy notifications");
  Session rhythm=walk(a);
  long last=SystemClock.now;
  int steps=rhythm.motion.steps();double distance=rhythm.motion.distance(a.stepLength), observed=rhythm.motion.observedSeconds();
  check(rhythm.results().contains("Cadence=120.0"),"live cadence established");
  SystemClock.now=last+250_000_000L;
  check(!rhythm.results().contains("Cadence=Unavailable"),"cadence fresh at observation boundary");
  SystemClock.now++;
  check(rhythm.results().contains("Cadence=Unavailable"),"live cadence must expire if accepted samples stop");
  check(rhythm.motion.steps()==steps&&rhythm.motion.distance(a.stepLength)==distance&&rhythm.motion.observedSeconds()==observed,"historical totals unchanged during stall");
  a.stopReading();
  check(rhythm.results().contains("Cadence=Unavailable"),"stale cadence cannot reappear on stop");
  check(rhythm.motion.steps()==steps&&rhythm.motion.distance(a.stepLength)==distance,"stopped totals retained");
  rhythm=walk(a);last=SystemClock.now;
  SystemClock.now=last-1;
  check(rhythm.results().contains("Cadence=Unavailable"),"regressed clock unavailable");
  SystemClock.now=Long.MIN_VALUE;
  check(rhythm.results().contains("Cadence=Unavailable"),"overflow-range clock unavailable");
  SystemClock.now=Long.MAX_VALUE;
  check(rhythm.results().contains("Cadence=Unavailable"),"far-future clock unavailable");
  SystemClock.now=last;
  check(!rhythm.results().contains("Cadence=Unavailable"),"fresh cadence restored at valid clock");
  a.stopReading();String frozen=rhythm.results();SystemClock.now=Long.MAX_VALUE;
  check(frozen.equals(rhythm.results())&&!frozen.contains("Cadence=Unavailable"),"fresh cadence recorded in stopped summary, not refreshed");
  a.discardSession("Cleared");check(a.live==null&&a.summary==null,"movement clear discards all results");
  System.out.println("PASS "+checks+" exact-source orientation and movement stop/freshness checks; no Android runtime.");
 }
}
'''
with tempfile.TemporaryDirectory() as tmp:
 f=Path(tmp)/"OrientationStop.java";f.write_text(stub.replace("SESSION",session.replace("@Override public void onSensorChanged(","public void onSensorChanged(").replace("@Override public void onAccuracyChanged(","public void onAccuracyChanged(")).replace("ACTIVITY",activity))
 inputs=[str(root/"src/app/pocketlab"/n) for n in ("Motion.java","Measurements.java","SampleGate.java")]
 subprocess.run(["java","-m","jdk.compiler/com.sun.tools.javac.Main","-encoding","UTF-8","-d",tmp,str(f),*inputs],check=True)
 subprocess.run(["java","-cp",tmp,"app.pocketlab.OrientationStop"],check=True)
