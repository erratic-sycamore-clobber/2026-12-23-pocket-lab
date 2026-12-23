#!/usr/bin/env python3
"""Focused source checks; no claim about actual layouts or OS behavior."""
from pathlib import Path
import re
source=(Path(__file__).resolve().parents[1]/"src/app/pocketlab/MainActivity.java").read_text()
checks=0
def check(condition,label):
    global checks
    checks+=1
    if not condition:raise SystemExit("FAIL "+label)
check(source.count("manager.registerListener(")==1,"single registration entry")
check(source.count("startReading()")==2,"start only explicit control and definition")
check("if(!resumed||!focused||!supported()||live!=null)return;" in source,"default-deny start")
check("if(!owns(this)||event==null||event.sensor==null)return;" in source,"callback ownership first")
check(source.index("SampleGate.admit")<source.index("event.values"),"gate before data access")
check(source.index("card.addView(startStop)")<source.index("card.addView(reading)") and source.index("card.addView(clear)")<source.index("card.addView(reading)"),"controls precede expanding results")
check("FLAG_SECURE" in source and "setSaveFromParentEnabled(false)" in source,"screen and state protection")
check("SDK_INT>=28" in source and "SDK_INT>=30" in source,"new API guards")
check("registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED))" in source,"sticky snapshot only")
check("else {rotationSeen=false;heading=Double.NaN;fallbackHeading();}" in source,"unreliable rotation fallback")
check("recent(Sensor.TYPE_GYROSCOPE)?gyro:Double.NaN" in source,"stale continuous reading masked")
check("card.addView(startStop)" in source and "setMinHeight(dp(48))" in source,"48dp source minimum target")
def lum(hexval):
    rgb=[int(hexval[n:n+2],16)/255 for n in (2,4,6)]
    return sum(c*w for c,w in zip(([v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4 for v in rgb]),(.2126,.7152,.0722)))
def ratio(a,b):
    low,high=sorted((lum(a),lum(b)));return (high+.05)/(low+.05)
names=("paper","panel","ink","muted","accent","onAccent","border")
palette={}
for n in names:
    m=re.search(n+r"=dark\?0x([a-f0-9]{8}):(0x([a-f0-9]{8})|Color.WHITE)",source)
    check(bool(m),"palette has "+n)
    palette[n]=(m.group(1),m.group(3) or "ffffffff")
for theme in range(2):
    for fg,bg in (("ink","paper"),("ink","panel"),("muted","paper"),("muted","panel"),("accent","paper"),("accent","panel"),("onAccent","accent")):
        r=ratio(palette[fg][theme],palette[bg][theme]);check(r>=4.5,f"palette {fg}/{bg} contrast {r:.2f}")
# Accessibility status and control affordances. Source and independent color
# arithmetic only; actual Android state drawing and announcements need a device.
failures=[]
def accessibility(condition,label):
    global checks
    checks+=1
    if not condition:failures.append(label)
accessibility(source.count("setAccessibilityLiveRegion(")==1 and
    "status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE)" in source,
    "only session status is a polite live region")
ticker=source[source.index("private final Runnable ticker="):source.index("@Override protected void onCreate(")]
reading=source[source.index("private void renderReading("):source.index("private String number(")]
accessibility("announceForAccessibility(" not in source and "status." not in ticker+reading,
    "periodic rendering never announces or updates session status")
paint=source[source.index("private void paintButton("):source.index("private void buildUi(")]
focused="states.addState(new int[]{android.R.attr.state_focused},rounded(fill,highlighted?onAccent:accent,3))"
normal="states.addState(new int[0],rounded(fill,highlighted?0:border))"
accessibility(focused in paint and normal in paint and paint.index(focused)<paint.index(normal) and
    "ColorStateList.valueOf(0x33888888),states,null" in paint,
    "explicit thicker focus border before ordinary fallback, inside button ripple")
for theme,theme_name in enumerate(("dark","light")):
    for fg,bg in (("border","panel"),("border","paper"),("accent","panel"),("accent","paper"),("onAccent","accent")):
        r=ratio(palette[fg][theme],palette[bg][theme])
        accessibility(r>=3,f"{theme_name} control {fg}/{bg} contrast {r:.2f}:1 below 3:1")
if failures:raise SystemExit("FAIL "+"; ".join(failures))
print(f"PASS {checks} focused source checks including text/control contrast and status/focus intent. Physical UI NOT RUN.")
