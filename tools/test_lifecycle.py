#!/usr/bin/env python3
"""Exact activity lifecycle/session methods with small synthetic Android doubles.
No Android dispatch, actual sensors or Views tested."""
from pathlib import Path
import subprocess,tempfile
src=(Path(__file__).resolve().parents[1]/"src/app/pocketlab/MainActivity.java").read_text()
def get(signature):
    first=src.index(signature)
    brace=src.index("{",first)
    depth=1
    end=brace+1
    while depth:
        depth += (src[end]=="{")-(src[end]=="}")
        end+=1
    return src[first:end]
methods="\n".join(get(k) for k in (
    "@Override protected void onResume()","@Override public void onWindowFocusChanged(boolean has)",
    "@Override protected void onPause()","@Override protected void onStop()","@Override protected void onDestroy()",
    "private boolean owns(Session s)","private void startReading()","private void stopReading()","private void discardSession(String notice)"
))
stub=r'''
import java.util.*;
class Parent {
    boolean focus;
    protected void onResume(){}
    public void onWindowFocusChanged(boolean f){focus=f;}
    protected void onPause(){}
    protected void onStop(){}
    protected void onDestroy(){}
    boolean hasWindowFocus(){return focus;}
}
public class Lifecycle extends Parent {
    enum Tool{MOTION, ORIENTATION, ENVIRONMENT, POWER}
    class Sensor{static final int TYPE_GRAVITY=3,TYPE_ACCELEROMETER=4;}
    class Session {
        final long id; final Tool tool; boolean cleared;
        final HashMap<Integer, Sensor> registered=new HashMap<>();
        int unavailable,batteryReads,tiltSource;
        Session(long id,Tool tool){this.id=id;this.tool=tool;}
        void readBattery(){batteryReads++;}
        void discardLiveInputs(){cleared=true;registered.clear();}
    }
    class Manager {
        HashSet<Session> open=new HashSet<>();
        int calls,throwAt=-1,falseAt=-1; boolean revokeThrows,refuseAll;
        boolean registerListener(Session s,Sensor sensor,int period,int batch) {
            calls++;
            if(calls==throwAt)throw new IllegalStateException("simulated driver error");
            if(refuseAll||calls==falseAt)return false;
            if(batch!=0||period<20000)throw new AssertionError("unapproved acquisition mode");
            open.add(s);return true;
        }
        void unregisterListener(Session s){if(revokeThrows)throw new IllegalStateException("unregister failed");open.remove(s);}
    }
    class Handler {
        int outstanding;
        void removeCallbacks(Runnable r){outstanding=0;}
        void postDelayed(Runnable r,long delay){outstanding++;}
    }
    class Text {
        String value;
        void setText(String s){value=s;}
    }
    final Manager manager=new Manager();
    final Handler ui=new Handler(); final Runnable ticker=()->{};
    final Map<Integer,Sensor> available=new HashMap<>();
    final Text status=new Text();
    boolean resumed,focused,allow=true;
    Session live,summary;
    Tool selected=Tool.MOTION;
    long revision;
    double stepLength=.72;
    void refreshActions(){} void renderReading(){}
    int[] sensorTypes(){return selected==Tool.ENVIRONMENT?new int[]{1,2}:
        selected==Tool.ORIENTATION?new int[]{orientationSource()}:new int[]{1};}
    boolean has(int t){return available.containsKey(t);}
    int orientationSource(){return has(Sensor.TYPE_GRAVITY)?Sensor.TYPE_GRAVITY:has(Sensor.TYPE_ACCELEROMETER)?Sensor.TYPE_ACCELEROMETER:0;}
    boolean supported(){return allow;}
    static int checks;
    static void check(boolean result,String label){checks++;if(!result)throw new AssertionError(label);}
    public static void main(String[] args){
        Lifecycle a=new Lifecycle();
        a.available.put(1,a.new Sensor()); a.available.put(2,a.new Sensor());
        a.startReading();check(a.live==null&&a.manager.calls==0,"idle cannot acquire");
        a.onResume();a.startReading();check(a.live==null,"no focus cannot acquire");
        a.onWindowFocusChanged(true);check(a.manager.calls==0,"focus gain does not auto-start");
        a.startReading();Session first=a.live;
        check(a.owns(first)&&a.manager.open.contains(first),"explicit start acquires");
        check(a.manager.calls==1&&first.registered.size()==1,"only selected tool");
        a.startReading();check(a.live==first&&a.manager.calls==1,"duplicate start no duplicate listener");
        a.stopReading();check(a.live==null&&a.summary==first&&first.cleared,"stop keeps summary without live inputs");
        check(a.manager.open.isEmpty()&&a.ui.outstanding==0&&!a.owns(first),"stop releases and revokes");
        a.stopReading();check(a.summary==first,"double stop stable");
        a.startReading();Session second=a.live;
        check(second!=first&&a.owns(second)&&!a.owns(first)&&a.summary==null,"restart revokes old session");
        a.stepLength=1.0;a.onWindowFocusChanged(false);
        check(a.live==null&&a.summary==null&&a.manager.open.isEmpty()&&a.ui.outstanding==0,"focus loss discards and releases");
        check(a.stepLength==.72&&second.cleared,"focus loss discards calibration");
        a.onWindowFocusChanged(true);check(a.live==null,"focus return requires explicit start");
        a.selected=Tool.ENVIRONMENT;a.manager.throwAt=a.manager.calls+2;
        a.startReading();check(a.live==null&&a.summary==null&&a.manager.open.isEmpty(),"partial registration exception closes all");
        a.manager.throwAt=-1;a.manager.falseAt=a.manager.calls+1;a.startReading();
        check(a.live!=null&&a.live.unavailable==1&&a.live.registered.size()==1,"partial refusal is reported");
        Session third=a.live;a.onPause();
        check(a.live==null&&a.summary==null&&!a.owns(third)&&a.manager.open.isEmpty()&&third.cleared,"pause revokes");
        a.onResume();check(a.live==null,"resume no auto-start");
        a.selected=Tool.POWER;a.startReading();
        check(a.live!=null&&a.live.batteryReads==1&&a.manager.open.isEmpty(),"battery mode does not register sensors");
        a.onStop();check(a.live==null&&a.summary==null&&a.ui.outstanding==0,"stop lifecycle revokes battery readings");
        a.onResume();a.selected=Tool.MOTION;a.allow=false;a.startReading();
        check(a.live==null&&a.manager.open.isEmpty(),"unsupported no registration");
        a.allow=true;a.startReading();a.onDestroy();
        check(a.live==null&&a.summary==null&&a.manager.open.isEmpty()&&a.ui.outstanding==0,"destroy clears");
        Lifecycle b=new Lifecycle();b.available.put(1,b.new Sensor());b.onResume();b.onWindowFocusChanged(true);b.startReading();
        Session failedClose=b.live;b.manager.revokeThrows=true;
        boolean rejected=false;try{b.stopReading();}catch(IllegalStateException expected){rejected=true;}
        check(rejected&&b.live==null&&b.summary==null&&!b.owns(failedClose)&&failedClose.cleared&&b.ui.outstanding==0,
            "framework release failure fails closed, no success summary");
        Lifecycle c=new Lifecycle();c.selected=Tool.ORIENTATION;
        c.available.put(Sensor.TYPE_GRAVITY,c.new Sensor());c.available.put(Sensor.TYPE_ACCELEROMETER,c.new Sensor());
        c.onResume();c.onWindowFocusChanged(true);c.startReading();
        check(c.live!=null&&c.live.registered.size()==1&&c.live.registered.containsKey(Sensor.TYPE_GRAVITY)
            &&c.manager.calls==1,"prefer gravity without redundant accelerometer");
        c.stopReading();c.manager.falseAt=c.manager.calls+1;c.startReading();
        check(c.live!=null&&c.live.registered.size()==1&&c.live.registered.containsKey(Sensor.TYPE_ACCELEROMETER)
            &&c.live.unavailable==1,"gravity registration refusal must try available accelerometer");
        check(c.live.tiltSource==Sensor.TYPE_ACCELEROMETER,"actual fallback source pinned");
        Session fallback=c.live;c.stopReading();c.available.remove(Sensor.TYPE_GRAVITY);c.startReading();
        check(c.live!=null&&c.live.tiltSource==Sensor.TYPE_ACCELEROMETER&&c.live.registered.size()==1,
            "accelerometer-only orientation remains supported");
        check(!c.owns(fallback)&&fallback.registered.isEmpty(),"fallback stop revokes all registrations and old session identity");
        c.discardSession("Cleared");c.available.put(Sensor.TYPE_GRAVITY,c.new Sensor());
        c.manager.refuseAll=true;int attempts=c.manager.calls;c.startReading();
        check(c.live==null&&c.manager.calls==attempts+2&&c.manager.open.isEmpty()&&c.ui.outstanding==0,
            "both candidate sensors refused, no falsely measuring session");
        c.manager.refuseAll=false;c.available.remove(Sensor.TYPE_ACCELEROMETER);c.manager.falseAt=c.manager.calls+1;
        attempts=c.manager.calls;c.startReading();
        check(c.live==null&&c.manager.calls==attempts+1,"no nonexistent accelerometer register after gravity refusal");
        c.available.put(Sensor.TYPE_ACCELEROMETER,c.new Sensor());c.manager.throwAt=c.manager.calls+1;
        int before=c.manager.calls;c.startReading();
        check(c.live==null&&c.manager.open.isEmpty()&&c.manager.calls==before+1,
            "exception does not try more acquisitions");
        System.out.println("PASS "+checks+" exact-source lifecycle seam checks; Android dispatch NOT RUN.");
    }
}
'''
with tempfile.TemporaryDirectory() as tmp:
    f=Path(tmp)/"Lifecycle.java"
    f.write_text(stub.rstrip().removesuffix("}")+methods+"\n}")
    subprocess.run(["java","-m","jdk.compiler/com.sun.tools.javac.Main","-encoding","UTF-8","-d",tmp,str(f)],check=True)
    subprocess.run(["java","-cp",tmp,"Lifecycle"],check=True)
