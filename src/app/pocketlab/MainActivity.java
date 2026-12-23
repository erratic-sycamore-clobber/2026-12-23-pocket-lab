package app.pocketlab;

import android.app.Activity;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.HashMap;
import java.util.Locale;

public final class MainActivity extends Activity {
    private enum Tool {
        MOTION("Movement"), ORIENTATION("Orientation"), ENVIRONMENT("Environment"), POWER("Battery");
        final String label;
        Tool(String label){this.label=label;}
    }
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final HashMap<Integer,Sensor> available=new HashMap<>();
    private SensorManager manager;
    private BatteryManager battery;
    private boolean resumed, focused;
    private long revision;
    private Session live, summary;
    private Tool selected=Tool.MOTION;
    private double stepLength=.72;
    private TextView status, reading, details, stride, title, capability;
    private Button startStop, clear, shorter, longer;
    private Button[] selectors;
    private LinearLayout page, card, calibration;
    private int paper, panel, ink, muted, accent, onAccent, border;
    private final Runnable ticker=new Runnable(){
        @Override public void run(){
            if(!owns(live)) return;
            if(selected==Tool.POWER) live.readBattery();
            renderReading();
            if(owns(live))ui.postDelayed(this,selected==Tool.POWER?1000:250);
        }
    };

    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        manager=(SensorManager)getSystemService(SENSOR_SERVICE);
        battery=(BatteryManager)getSystemService(BATTERY_SERVICE);
        // Query only specific supported hardware types; discovery itself acquires no samples.
        int[] types={Sensor.TYPE_ACCELEROMETER,Sensor.TYPE_GRAVITY,Sensor.TYPE_MAGNETIC_FIELD,
            Sensor.TYPE_ROTATION_VECTOR,Sensor.TYPE_GYROSCOPE,Sensor.TYPE_LIGHT,Sensor.TYPE_PRESSURE,
            Sensor.TYPE_PROXIMITY,Sensor.TYPE_AMBIENT_TEMPERATURE,Sensor.TYPE_RELATIVE_HUMIDITY};
        if(manager!=null) for(int t: types){
            Sensor s=manager.getDefaultSensor(t);
            if(s!=null)available.put(t,s);
        }
        buildUi();
        switchTool(Tool.MOTION);
    }
    @Override protected void onResume(){super.onResume();resumed=true;focused=hasWindowFocus();refreshActions();}
    @Override public void onWindowFocusChanged(boolean has){
        super.onWindowFocusChanged(has);
        focused=has;
        if(!has)discardSession("Session cleared when focus left");
        refreshActions();
    }
    @Override protected void onPause(){
        resumed=false;discardSession("Session cleared when paused");super.onPause();
    }
    @Override protected void onStop(){discardSession("Session cleared");super.onStop();}
    @Override protected void onDestroy(){discardSession("Session cleared");super.onDestroy();}
    private boolean owns(Session s){return s!=null&&live==s&&resumed&&focused;}

    private void palette(){
        boolean dark=(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        paper=dark?0xff101b1c:0xfff5f7f3; panel=dark?0xff213133:0xffe6eee8;
        ink=dark?0xfff1f8f5:0xff172c2a; muted=dark?0xffb8cdc5:0xff465f59;
        accent=dark?0xffb9f3dc:0xff215e4c; onAccent=dark?0xff10251f:Color.WHITE;
        border=dark?0xff78958c:0xff607f73;
        getWindow().setStatusBarColor(paper);getWindow().setNavigationBarColor(paper);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(String value,float size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        t.setSaveEnabled(false);t.setIncludeFontPadding(true);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);
        return t;
    }
    private GradientDrawable rounded(int fill,int stroke){return rounded(fill,stroke,1);}
    private GradientDrawable rounded(int fill,int stroke,int strokeDp){
        GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(14));
        if(stroke!=0)d.setStroke(dp(strokeDp),stroke);return d;
    }
    private LinearLayout column(){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;
    }
    private void space(LinearLayout box,int px){View v=new View(this);box.addView(v,new LinearLayout.LayoutParams(1,dp(px)));}
    private Button button(String caption,Runnable fn){
        Button b=new Button(this);b.setText(caption);b.setAllCaps(false);b.setTextSize(15);
        b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setSingleLine(false);b.setGravity(Gravity.CENTER);b.setSaveEnabled(false);
        b.setOnClickListener(v->fn.run());paintButton(b,false);return b;
    }
    private void paintButton(Button b,boolean highlighted){
        if(b==null)return;
        int fill=highlighted?accent:panel, foreground=highlighted?onAccent:ink;
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused},rounded(fill,highlighted?onAccent:accent,3));
        states.addState(new int[0],rounded(fill,highlighted?0:border));
        android.graphics.drawable.RippleDrawable ripple=new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x33888888),states,null);
        b.setBackground(ripple);b.setTextColor(foreground);b.setAlpha(b.isEnabled()?1f:.6f);
        b.setPadding(dp(12),dp(12),dp(12),dp(12));
    }
    private void buildUi(){
        palette();
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(paper);
        page=column();page.setPadding(dp(20),dp(18),dp(20),dp(24));page.setSaveFromParentEnabled(false);
        // Android View API: NO_EXCLUDE_DESCENDANTS means neither this view nor its children
        // are traversed for ordinary autofill/content capture V1. FLAG_SECURE above also
        // excludes this window from V2 content capture; neither replaces OS trust.
        page.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        if(android.os.Build.VERSION.SDK_INT>=30)
            page.setImportantForContentCapture(View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS);
        // Edge-to-edge on target API 35: system inset padding protects the native controls.
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;
        });
        scroll.addView(page,new ScrollView.LayoutParams(-1,-2));setContentView(scroll);
        page.addView(text("POCKET LAB",15,accent,true));space(page,4);
        page.addView(text("Measure your world",30,ink,true));
        page.addView(text("Local only · no permissions · session memory only",14,muted,false));space(page,20);
        selectors=new Button[Tool.values().length];
        for(int row=0;row<2;row++){
            LinearLayout pair=new LinearLayout(this);pair.setOrientation(LinearLayout.HORIZONTAL);
            for(int c=0;c<2;c++){
                final Tool tool=Tool.values()[row*2+c];
                Button b=button(tool.label,()->switchTool(tool));selectors[tool.ordinal()]=b;
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
                if(c==0)lp.setMarginEnd(dp(8));pair.addView(b,lp);
            }
            page.addView(pair);if(row==0)space(page,8);
        }
        space(page,16);card=column();card.setPadding(dp(18),dp(18),dp(18),dp(18));card.setBackground(rounded(panel,0));page.addView(card);
        title=text("",23,ink,true);if(android.os.Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);card.addView(title);space(card,8);
        status=text("",15,accent,true);
        // Announce explicit session transitions, never the periodically refreshed readings.
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);card.addView(status);
        capability=text("",14,muted,false);card.addView(capability);space(card,14);
        // Controls precede the expanding metric list: stopping never depends on scrolling past results.
        startStop=button("Start session",()->{if(live!=null)stopReading();else startReading();});card.addView(startStop);
        space(card,8);clear=button("Clear results",()->discardSession("Results cleared"));card.addView(clear);
        space(card,16);
        reading=text("",20,ink,false);reading.setTypeface(Typeface.create("sans-serif-monospace",Typeface.NORMAL));card.addView(reading);space(card,16);
        calibration=column();card.addView(calibration);
        stride=text("",15,ink,true);calibration.addView(stride);space(calibration,4);
        LinearLayout adjust=new LinearLayout(this);adjust.setOrientation(LinearLayout.HORIZONTAL);
        shorter=button("− 5 cm",()->changeStride(-.05));shorter.setContentDescription("Decrease estimated step length by five centimetres");
        longer=button("+ 5 cm",()->changeStride(.05));longer.setContentDescription("Increase estimated step length by five centimetres");
        LinearLayout.LayoutParams l1=new LinearLayout.LayoutParams(0,-2,1);l1.setMarginEnd(dp(8));adjust.addView(shorter,l1);
        adjust.addView(longer,new LinearLayout.LayoutParams(0,-2,1));calibration.addView(adjust);space(calibration,14);
        details=text("",14,muted,false);card.addView(details);
        space(page,14);page.addView(text("Readings are device-dependent, approximate and not medical or safety instruments.",14,muted,false));
    }
    private boolean has(int type){return available.containsKey(type);}
    private int orientationSource(){
        if(has(Sensor.TYPE_GRAVITY))return Sensor.TYPE_GRAVITY;
        if(has(Sensor.TYPE_ACCELEROMETER))return Sensor.TYPE_ACCELEROMETER;
        return 0;
    }
    private int[] sensorTypes(){
        switch(selected){
            case MOTION:return has(Sensor.TYPE_ACCELEROMETER)?new int[]{Sensor.TYPE_ACCELEROMETER}:new int[0];
            case ORIENTATION:return new int[]{orientationSource(),Sensor.TYPE_ROTATION_VECTOR,Sensor.TYPE_MAGNETIC_FIELD,Sensor.TYPE_GYROSCOPE};
            case ENVIRONMENT:return new int[]{Sensor.TYPE_LIGHT,Sensor.TYPE_PRESSURE,Sensor.TYPE_PROXIMITY,Sensor.TYPE_AMBIENT_TEMPERATURE,Sensor.TYPE_RELATIVE_HUMIDITY};
            default:return new int[0];
        }
    }
    private int countAvailable(){
        int n=0;for(int t:sensorTypes())if(has(t))n++;return n;
    }
    private boolean supported(){return selected==Tool.POWER?battery!=null:countAvailable()>0;}
    private void switchTool(Tool tool){
        if(tool==selected&&title!=null&&title.length()>0)return;
        discardSession("Ready");stepLength=.72;selected=tool;
        if(title==null)return;
        title.setText(tool.label);
        calibration.setVisibility(tool==Tool.MOTION?View.VISIBLE:View.GONE);
        capability.setText(tool==Tool.POWER?(battery!=null?"Battery service available":"Battery service unavailable"):
            countAvailable()+" supported sensor types");
        String description;
        switch(tool){
            case MOTION:description="Estimated steps use rhythmic acceleration, not Android activity recognition. Hand shaking and vehicles can fool it. Distance = steps × the step length you set. Movement bouts are sustained acceleration episodes, not confirmed pickups.";break;
            case ORIENTATION:description="Tilt is the phone face’s angle from level. Heading is magnetic north, measured along the phone’s top edge; keep the phone near horizontal and away from magnets. Rotate gently if heading is unavailable.";break;
            case ENVIRONMENT:description="Only available hardware is read. Relative height is estimated against the session’s first pressure. Weather, ventilation and pressurisation also change pressure. Proximity is near/far, not a distance ruler.";break;
            default:description="Battery temperature is not ambient temperature. Current is measured at the battery, not charger power. Hardware may omit measurements.";break;
        }
        details.setText(description+" Displayed values are the most recent accepted measurements, not guaranteed to update continuously.");status.setText(supported()?"Ready":"No supported hardware");renderReading();refreshActions();
    }
    private void changeStride(double delta){
        stepLength=Math.max(.2,Math.min(2,Math.round((stepLength+delta)*100)/100d));
        renderReading();refreshActions();
    }
    private void refreshActions(){
        if(startStop==null)return;
        startStop.setEnabled(resumed&&focused&&supported());startStop.setText(live!=null?"Stop session":"Start session");
        paintButton(startStop,true);clear.setEnabled(summary!=null||live!=null);paintButton(clear,false);
        if(selectors!=null)for(Tool t:Tool.values()){
            Button b=selectors[t.ordinal()];b.setSelected(t==selected);paintButton(b,t==selected);
        }
        if(shorter!=null){
            shorter.setEnabled(stepLength>.20001);longer.setEnabled(stepLength<1.99999);
            paintButton(shorter,false);paintButton(longer,false);
        }
    }
    private void startReading(){
        if(!resumed||!focused||!supported()||live!=null)return;
        summary=null;Session next=new Session(++revision,selected);live=next;
        int attached=0;
        try{
            if(selected==Tool.POWER){next.readBattery();attached=1;}
            else for(int t:sensorTypes()){
                Sensor s=available.get(t);if(s==null)continue;
                int period=selected==Tool.ENVIRONMENT?200_000:20_000;
                while(s!=null){
                    if(manager.registerListener(next,s,period,0)){
                        next.registered.put(t,s);attached++;
                        if(selected==Tool.ORIENTATION&&(t==Sensor.TYPE_GRAVITY||t==Sensor.TYPE_ACCELEROMETER))
                            next.tiltSource=t;
                        break;
                    }
                    next.unavailable++;
                    // Gravity is preferred, but an explicit refusal need not disable tilt.
                    // Never register both sources; exceptions still revoke the entire session.
                    if(selected!=Tool.ORIENTATION||t!=Sensor.TYPE_GRAVITY)break;
                    t=Sensor.TYPE_ACCELEROMETER;s=available.get(t);
                }
            }
        }catch(RuntimeException e){
            discardSession("Unable to start safely");return;
        }
        if(attached==0){discardSession("No sensor could be started");return;}
        status.setText(next.unavailable>0?"Measuring · some sensors unavailable":"Measuring");
        renderReading();refreshActions();ui.postDelayed(ticker,250);
    }
    private void stopReading(){
        if(live==null)return;
        Session old=live;live=null;revision++;ui.removeCallbacks(ticker);
        // A framework exception must not be swallowed or presented as a successful stop.
        try{if(manager!=null)manager.unregisterListener(old);}
        finally{old.discardLiveInputs();}
        summary=old;status.setText("Stopped · results in memory");renderReading();refreshActions();
    }
    private void discardSession(String notice){
        Session old=live;live=null;summary=null;revision++;ui.removeCallbacks(ticker);
        try{if(manager!=null&&old!=null)manager.unregisterListener(old);}
        finally{if(old!=null)old.discardLiveInputs();}
        // Clear the only optional numeric setting as well.
        stepLength=.72;
        if(status!=null){status.setText(notice);renderReading();refreshActions();}
    }
    private void renderReading(){
        if(reading==null)return;
        if(stride!=null)stride.setText(String.format(Locale.getDefault(),"Estimated step length: %.0f cm",stepLength*100));
        Session s=live!=null?live:summary;
        String next=s==null?"No measurements yet":s.results();
        if(!next.contentEquals(reading.getText()))reading.setText(next);
    }
    private String number(double n,String units,int places){
        if(!Double.isFinite(n))return "Unavailable";
        return String.format(Locale.getDefault(),"%."+places+"f %s",n,units).trim();
    }
    private void line(StringBuilder b,String label,double n,String u,int places){
        if(b.length()>0)b.append('\n');b.append(label).append("\n").append(number(n,u,places)).append('\n');
    }
    private final class Session implements SensorEventListener {
        final long id,start=SystemClock.elapsedRealtimeNanos();
        final Tool tool;
        final Motion motion=new Motion();
        final HashMap<Integer,Sensor> registered=new HashMap<>();
        final HashMap<Integer,Long> stamps=new HashMap<>();
        int unavailable,tiltSource;
        double lux=Double.NaN,pressure=Double.NaN,pressure0=Double.NaN,humidity=Double.NaN,temp=Double.NaN,
            proximity=Double.NaN,range=Double.NaN,gyro=Double.NaN,field=Double.NaN,tilt=Double.NaN,heading=Double.NaN,
            level=Double.NaN,voltage=Double.NaN,batteryTemp=Double.NaN,current=Double.NaN;
        float[] gravity,magnetic;
        int magneticAccuracy=SensorManager.SENSOR_STATUS_UNRELIABLE,rotationAccuracy=SensorManager.SENSOR_STATUS_UNRELIABLE;
        boolean rotationSeen;
        Session(long id,Tool tool){this.id=id;this.tool=tool;}
        void discardLiveInputs(){
            // Do not turn stale live orientation values into apparently valid stopped results.
            long now=SystemClock.elapsedRealtimeNanos();
            if(tool==Tool.ORIENTATION){
                refreshHeadingSource(now);
                if(!recentAt(tiltSource,now))tilt=Double.NaN;
                if(!recentAt(Sensor.TYPE_MAGNETIC_FIELD,now))field=Double.NaN;
                if(!recentAt(Sensor.TYPE_GYROSCOPE,now))gyro=Double.NaN;
                if(!(rotationSeen?recentAt(Sensor.TYPE_ROTATION_VECTOR,now):
                    recentAt(tiltSource,now)&&recentAt(Sensor.TYPE_MAGNETIC_FIELD,now)))heading=Double.NaN;
            }
            registered.clear();stamps.clear();gravity=null;magnetic=null;motion.freeze(now);
        }
        private void invalidate(int t){
            switch(t){
                case Sensor.TYPE_LIGHT:lux=Double.NaN;break;
                case Sensor.TYPE_PRESSURE:pressure=Double.NaN;break;
                case Sensor.TYPE_RELATIVE_HUMIDITY:humidity=Double.NaN;break;
                case Sensor.TYPE_AMBIENT_TEMPERATURE:temp=Double.NaN;break;
                case Sensor.TYPE_PROXIMITY:proximity=range=Double.NaN;break;
                case Sensor.TYPE_GYROSCOPE:gyro=Double.NaN;break;
                case Sensor.TYPE_GRAVITY:case Sensor.TYPE_ACCELEROMETER:
                    gravity=null;tilt=Double.NaN;if(!rotationSeen)heading=Double.NaN;break;
                case Sensor.TYPE_MAGNETIC_FIELD:magnetic=null;field=Double.NaN;if(!rotationSeen)heading=Double.NaN;break;
                case Sensor.TYPE_ROTATION_VECTOR:rotationSeen=false;heading=Double.NaN;fallbackHeading();break;
                default:break;
            }
        }
        @Override public void onSensorChanged(SensorEvent event){
            if(!owns(this)||event==null||event.sensor==null)return;
            int t=event.sensor.getType();
            if(!SampleGate.admit(id,live.id,start,event.timestamp,SystemClock.elapsedRealtimeNanos())||registered.get(t)!=event.sensor)return;
            Long prev=stamps.get(t);
            // Enforce 100Hz maximum accepted callback rate even if the driver exceeds the request.
            if(prev!=null&&event.timestamp-prev<10_000_000L)return;
            float[] v=event.values;
            boolean vector=t==Sensor.TYPE_ACCELEROMETER||t==Sensor.TYPE_GRAVITY||t==Sensor.TYPE_GYROSCOPE||
                t==Sensor.TYPE_ROTATION_VECTOR||t==Sensor.TYPE_MAGNETIC_FIELD;
            int required=vector?3:1;
            stamps.put(t,event.timestamp);
            if(v==null||v.length<required){invalidate(t);return;}
            for(int i=0;i<required;i++)if(!Float.isFinite(v[i])){invalidate(t);return;}
            double a=v[0];
            if(tool==Tool.MOTION&&t==Sensor.TYPE_ACCELEROMETER){motion.accept(event.timestamp,a,v[1],v[2]);return;}
            switch(t){
                case Sensor.TYPE_LIGHT: lux=a>=0&&a<=1_000_000?a:Double.NaN;break;
                case Sensor.TYPE_PRESSURE: if(a>=100&&a<=1200){pressure=a;if(!Double.isFinite(pressure0))pressure0=a;}else pressure=Double.NaN;break;
                case Sensor.TYPE_RELATIVE_HUMIDITY:humidity=a>=0&&a<=100?a:Double.NaN;break;
                case Sensor.TYPE_AMBIENT_TEMPERATURE:temp=a>=-100&&a<=150?a:Double.NaN;break;
                case Sensor.TYPE_PROXIMITY:
                    double max=event.sensor.getMaximumRange();
                    if(Double.isFinite(max)&&max>0&&a>=0&&a<=max){proximity=a;range=max;}else proximity=range=Double.NaN;break;
                case Sensor.TYPE_GYROSCOPE:
                    double angular=Measurements.magnitude(a,v[1],v[2]);
                    gyro=angular<=100?Math.toDegrees(angular):Double.NaN;break;
                case Sensor.TYPE_GRAVITY: case Sensor.TYPE_ACCELEROMETER:
                    double magnitude=Measurements.magnitude(a,v[1],v[2]);
                    if(magnitude>=4&&magnitude<=16){
                        gravity=new float[]{v[0],v[1],v[2]};tilt=Measurements.tilt(a,v[1],v[2]);fallbackHeading();
                    }else {gravity=null;tilt=Double.NaN;if(!rotationSeen)heading=Double.NaN;}
                    break;
                case Sensor.TYPE_MAGNETIC_FIELD:
                    double magneticNorm=Measurements.magnitude(a,v[1],v[2]);
                    if(magneticNorm<=2000){
                        magnetic=new float[]{v[0],v[1],v[2]};field=magneticNorm;magneticAccuracy=event.accuracy;fallbackHeading();
                    }else {magnetic=null;field=Double.NaN;if(!rotationSeen)heading=Double.NaN;}
                    break;
                case Sensor.TYPE_ROTATION_VECTOR:
                    double norm=Measurements.magnitude(a,v[1],v[2]);
                    if(norm>1.001||v.length>3&&(!Float.isFinite(v[3])||Math.abs(Math.hypot(norm,v[3])-1)>.05)){
                        rotationSeen=false;heading=Double.NaN;fallbackHeading();break;
                    }
                    rotationAccuracy=event.accuracy;rotationSeen=true;
                    float[] matrix=new float[9];
                    float[] rotation=v.length>=4?new float[]{v[0],v[1],v[2],v[3]}:new float[]{v[0],v[1],v[2]};
                    SensorManager.getRotationMatrixFromVector(matrix,rotation);
                    if(rotationAccuracy>=SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM) updateHeading(matrix);
                    else {rotationSeen=false;heading=Double.NaN;fallbackHeading();}
                    break;
                default:break;
            }
        }
        private void refreshHeadingSource(long now){
            // A vanished preferred stream must not suppress a fresh calibrated fallback.
            if(rotationSeen&&!recentAt(Sensor.TYPE_ROTATION_VECTOR,now)){
                rotationSeen=false;heading=Double.NaN;
                if(recentAt(tiltSource,now)&&recentAt(Sensor.TYPE_MAGNETIC_FIELD,now))
                    fallbackHeading();
            }
        }
        private void fallbackHeading(){
            if(rotationSeen)return;
            heading=Double.NaN;
            Long g=stamps.get(tiltSource),m=stamps.get(Sensor.TYPE_MAGNETIC_FIELD);
            if(gravity==null||magnetic==null||g==null||m==null||Math.abs(g-m)>500_000_000L||
                magneticAccuracy<SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM)return;
            float[] matrix=new float[9];
            if(SensorManager.getRotationMatrix(matrix,null,gravity,magnetic))updateHeading(matrix);
        }
        private void updateHeading(float[] matrix){
            float[] angles=new float[3];SensorManager.getOrientation(matrix,angles);
            if(Math.abs(Math.toDegrees(angles[1]))>65){heading=Double.NaN;return;}
            heading=Measurements.wrapHeading(Math.toDegrees(angles[0]));
        }
        @Override public void onAccuracyChanged(Sensor sensor,int accuracy){
            if(!owns(this)||sensor==null||registered.get(sensor.getType())!=sensor)return;
            if(sensor.getType()==Sensor.TYPE_MAGNETIC_FIELD){
                // A status change can invalidate a stored vector, not calibrate it retroactively.
                // Only a newly admitted sensor event can restore its accuracy.
                magneticAccuracy=Math.min(magneticAccuracy,accuracy);fallbackHeading();
            }
            if(sensor.getType()==Sensor.TYPE_ROTATION_VECTOR){
                rotationAccuracy=accuracy;
                if(accuracy<SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM){rotationSeen=false;fallbackHeading();}
            }
        }
        void readBattery(){
            if(!owns(this))return;
            level=voltage=batteryTemp=current=Double.NaN;
            try{
                Intent i=registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if(i!=null){
                    int l=i.getIntExtra(BatteryManager.EXTRA_LEVEL,-1), scale=i.getIntExtra(BatteryManager.EXTRA_SCALE,0);
                    int mv=i.getIntExtra(BatteryManager.EXTRA_VOLTAGE,-1),tenths=i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE,Integer.MIN_VALUE);
                    if(scale>0&&l>=0&&l<=scale)level=100d*l/scale;
                    if(mv>0&&mv<=20_000)voltage=mv/1000d;
                    if(tenths>=-500&&tenths<=1500)batteryTemp=tenths/10d;
                }
                if(battery!=null){
                    int microA=battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
                    if(microA!=Integer.MIN_VALUE&&Math.abs((long)microA)<=30_000_000)current=microA/1000d;
                }
            }catch(RuntimeException ignored){level=voltage=batteryTemp=current=Double.NaN;}
        }
        private boolean recent(int type){
            return live!=this||recentAt(type,SystemClock.elapsedRealtimeNanos());
        }
        private boolean recentAt(int type,long now){
            Long t=stamps.get(type);
            return t!=null&&now>=t&&now-t<=2_000_000_000L;
        }
        String results(){
            StringBuilder b=new StringBuilder();
            switch(tool){
                case MOTION:
                    if(motion.observedSeconds()==0)return live==this?"Waiting for valid samples…":"No valid movement samples";
                    line(b,"Estimated steps",motion.steps(),"",0);
                    line(b,"Estimated distance",motion.distance(stepLength),"m",1);
                    line(b,"Cadence",motion.cadence(SystemClock.elapsedRealtimeNanos()),"steps/min",0);
                    line(b,"Movement bouts",motion.bouts(),"",0);
                    line(b,"Observed time",motion.observedSeconds(),"s",1);
                    line(b,"Moving time (estimate)",motion.movingSeconds(),"s",1);
                    line(b,"Stationary time (estimate)",Math.max(0,motion.observedSeconds()-motion.movingSeconds()),"s",1);
                    line(b,"Estimated motion RMS",motion.rms(),"m/s²",2);
                    line(b,"Estimated peak motion",motion.peak(),"m/s²",2);
                    break;
                case ORIENTATION:
                    if(live==this)refreshHeadingSource(SystemClock.elapsedRealtimeNanos());
                    if(orientationSource()!=0)line(b,"Tilt",recent(tiltSource)?tilt:Double.NaN,"°",1);
                    if(has(Sensor.TYPE_ROTATION_VECTOR)||orientationSource()!=0&&has(Sensor.TYPE_MAGNETIC_FIELD))line(b,"Magnetic heading",(rotationSeen?recent(Sensor.TYPE_ROTATION_VECTOR):recent(tiltSource)&&recent(Sensor.TYPE_MAGNETIC_FIELD))?heading:Double.NaN,"°",0);
                    if(has(Sensor.TYPE_MAGNETIC_FIELD))line(b,"Magnetic field",recent(Sensor.TYPE_MAGNETIC_FIELD)?field:Double.NaN,"µT",1);
                    if(has(Sensor.TYPE_GYROSCOPE))line(b,"Rotation speed",recent(Sensor.TYPE_GYROSCOPE)?gyro:Double.NaN,"°/s",1);
                    break;
                case ENVIRONMENT:
                    if(has(Sensor.TYPE_LIGHT))line(b,"Illuminance",lux,"lx",1);
                    if(has(Sensor.TYPE_PRESSURE)){
                        line(b,"Air pressure",pressure,"hPa",1);
                        line(b,"Relative height estimate",Measurements.relativeHeight(pressure0,pressure),"m",1);
                    }
                    if(has(Sensor.TYPE_PROXIMITY))b.append("\nProximity\n").append(Double.isFinite(proximity)?(proximity<range?"Near":"Far"):"Unavailable").append('\n');
                    if(has(Sensor.TYPE_AMBIENT_TEMPERATURE))line(b,"Ambient temperature",temp,"°C",1);
                    if(has(Sensor.TYPE_RELATIVE_HUMIDITY))line(b,"Relative humidity",humidity,"%",1);
                    break;
                case POWER:
                    line(b,"Battery level",level,"%",0);
                    line(b,"Battery temperature",batteryTemp,"°C",1);
                    line(b,"Battery voltage",voltage,"V",2);
                    line(b,"Battery current (+ charging)",current,"mA",0);
                    break;
            }
            return b.toString().trim();
        }
    }
}
