#!/usr/bin/env python3
"""Static evidence only. Exact merged manifest, backup domains, payload inventory and sensitive API denylist."""
import argparse,pathlib,re,subprocess,tempfile,zipfile,hashlib
p=argparse.ArgumentParser()
p.add_argument("apk",type=pathlib.Path);p.add_argument("--tools",type=pathlib.Path,required=True)
a=p.parse_args()
def require(condition,description):
    if not condition: raise SystemExit("FAIL "+description)
def run(name,*args):
    return subprocess.check_output([str(a.tools/name),*map(str,args)],text=True)
permissions=run("aapt2","dump","permissions",a.apk)
require(permissions.strip()=="package: app.pocketlab","zero exact merged permission inventory")
manifest=run("aapt2","dump","xmltree",a.apk,"--file","AndroidManifest.xml")
elements=re.findall(r"(?m)^\s*E: ([^ ]+) ",manifest)
require(elements==["manifest","uses-sdk","application","activity","intent-filter","action","category"],"only launcher, no service/provider/receiver/permission/features")
for marker in ("versionCode(0x0101021b)=6",'versionName(0x0101021c)="0.1.5"',"allowBackup(0x01010280)=false",
    "debuggable(0x0101000f)=false","fullBackupContent(0x010104eb)=false","usesCleartextTraffic(0x010104ec)=false",
    "dataExtractionRules",'name(0x01010003)=".MainActivity"','name(0x01010003)="android.intent.action.MAIN"',
    'name(0x01010003)="android.intent.category.LAUNCHER"',"exported(0x01010010)=true"):
    require(marker in manifest,"manifest marker "+marker)
backup=run("aapt2","dump","xmltree",a.apk,"--file","res/xml/transfer.xml")
expected={"root","file","database","sharedpref","external","device_root","device_file","device_database","device_sharedpref"}
for section in ("cloud-backup","device-transfer"):
    block=backup.split("E: "+section,1)[1].split("E: device-transfer",1)[0]
    require(set(re.findall(r'A: domain="([^"]+)"',block))==expected,section+" all domains")
    require(block.count('A: path="."')==9,section+" exact root exclusions")
with zipfile.ZipFile(a.apk) as z,tempfile.TemporaryDirectory() as tmp:
    require(z.testzip() is None,"ZIP CRC")
    names=z.namelist()
    required={"AndroidManifest.xml","res/drawable/icon.xml","res/xml/transfer.xml","resources.arsc","classes.dex","assets/NOTICE.txt"}
    require(set(names)==required and len(names)==len(required),"exact payload, no native libraries or opaque assets")
    dex=pathlib.Path(tmp)/"classes.dex";dex.write_bytes(z.read("classes.dex"))
    disassembly=run("dexdump","-d",dex)
    # Inspect both external and inherited method symbols; inherited Android APIs
    # may be encoded under app.pocketlab.MainActivity, not the Android superclass.
    for forbidden in ("Ljava/net/","Ljava/io/","Ljava/nio/file/","Landroid/net/","Landroid/webkit/",
        "Landroid/location/","Landroid/media/","Landroid/hardware/camera","Landroid/content/ContentResolver;",
        "Landroid/content/SharedPreferences;","Landroid/database/","Landroid/app/Service;",
        "Landroid/telephony/","Landroid/bluetooth/","Landroid/util/Log;","Ldalvik/system/","Ljava/lang/reflect/",
        "Landroid/content/ClipboardManager;","Ljava/lang/Runtime;","Ljava/lang/ProcessBuilder;",
        ".getSharedPreferences:",".getFilesDir:",".getCacheDir:",".openFileOutput:",".startActivity:",
        ".startService:",".sendBroadcast:",".getContentResolver:",".requestPermissions:",".getIntent:",
        ".getExternalFilesDir:",".getDeviceId:",".loadLibrary:"):
        require(forbidden not in disassembly,"no sensitive DEX reference "+forbidden)
    print("External and relevant inherited call sites (manual source review needed):")
    calls=sorted(set(re.findall(r"invoke-[^\n]*? (L[^ ;]+;\.[^: ]+):",disassembly)))
    for call in calls:
        if not call.startswith("Lapp/pocketlab/") or any(x in call for x in ("registerReceiver","getSystemService","getWindow","getResources","setContentView","hasWindowFocus")):print(call)
print("PASS exact static APK permission, launcher, backup, payload and API checks")
print("SHA256",hashlib.sha256(a.apk.read_bytes()).hexdigest())
print("Runtime egress, Android lifecycle, device/UI quality: NOT RUN")
