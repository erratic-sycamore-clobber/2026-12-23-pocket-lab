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
names=("paper","panel","ink","muted","accent","onAccent")
palette={}
for n in names:
    m=re.search(n+r"=dark\?0x([a-f0-9]{8}):(0x([a-f0-9]{8})|Color.WHITE)",source)
    check(bool(m),"palette has "+n)
    palette[n]=(m.group(1),m.group(3) or "ffffffff")
for theme in range(2):
    for fg,bg in (("ink","paper"),("ink","panel"),("muted","paper"),("muted","panel"),("accent","paper"),("accent","panel"),("onAccent","accent")):
        r=ratio(palette[fg][theme],palette[bg][theme]);check(r>=4.5,f"palette {fg}/{bg} contrast {r:.2f}")
print(f"PASS {checks} focused source checks including WCAG palette contrast. Physical UI NOT RUN.")
