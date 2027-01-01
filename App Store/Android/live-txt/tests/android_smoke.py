"""Black box test. Only run on a disposable Android emulator."""
import pathlib
import re
import subprocess
import tempfile
import time
import xml.etree.ElementTree as ET

pkg = 'com.sett.livetxt'
activity = pkg + '/.ReaderActivity'
probe = "LiveTxtProbe.txt"
path = "/sdcard/Download/" + probe
tmp = tempfile.TemporaryDirectory()
local = pathlib.Path(tmp.name) / probe

def adb(*args):
    return subprocess.check_output(["adb", "-e", *map(str,args)], encoding="utf-8",timeout=25).strip()

def shell(*args):
    return adb("shell",*args)

assert shell("getprop", "ro.kernel.qemu") == "1" or shell("getprop","ro.boot.qemu") == "1"

def write(value, replace=False):
    local.write_text(value,encoding="utf-8")
    if replace:
        adb("push",local,path+".new")
        shell("mv",path+".new",path)
    else:
        adb("push",local,path)

def find(label, count=5, optional=False):
    seen = []
    for _ in range(count):
        time.sleep(.55)
        try:
            shell("uiautomator", "dump", "/data/local/tmp/ui.xml")
            tree = ET.fromstring(shell("cat","/data/local/tmp/ui.xml"))
        except (ET.ParseError,subprocess.SubprocessError):
            continue
        seen = []
        for node in tree.iter("node"):
            for key in ("text","content-desc"):
                v = node.get(key,"")
                if v: seen.append(v[:110])
                if label.lower() in v.lower():
                    return node
    if optional: return None
    raise AssertionError("Did not see " + label + "; visible: " + repr(seen[:30]))

def tap(node):
    x,y,r,b=map(int,re.findall(r"\d+",node.get("bounds")))
    shell("input","tap",(x+r)//2,(y+b)//2)

def launch():
    shell("am","start","-W","-a","android.intent.action.MAIN","-c",
          "android.intent.category.LAUNCHER","-n",activity)

shell("input","keyevent","KEYCODE_WAKEUP")
shell("wm","dismiss-keyguard")
shell("input","keyevent","KEYCODE_HOME")
shell("mkdir","-p","/sdcard/Download")
write("Original line")
shell("am","broadcast","-a","android.intent.action.MEDIA_SCANNER_SCAN_FILE","-d","file://"+path)
try:
    launch()
    tap(find("Open TXT file"))
    entry=find(probe,2,True)
    if entry is None:
        drawer=find("Show roots",1,True)
        if drawer is not None: tap(drawer)
        elif not find("Downloads",1,True): shell("input","keyevent",82)
        tap(find("Downloads"))
        entry=find(probe)
    tap(entry)
    find("Original line")
    print("PASS: system file picker -> text reader",flush=True)
    write("Modified line")
    find("Modified line")
    print("PASS: same-length rewrite while open",flush=True)
    write("Modified line\nSecond line",replace=True)
    find("Second line")
    print("PASS: atomic file replacement",flush=True)
    tap(find("Larger text"))
    tap(find("Fit"))
    find("Second line")
    shell("am","force-stop",pkg)
    launch()
    find("Second line")
    print("PASS: persisted access and relaunch",flush=True)
    write("")
    find("This file is empty")
    write("Ready again")
    find("Ready again")
    print("PASS: empty file and recovery",flush=True)
except Exception:
    print(shell("logcat","-d","-s","AndroidRuntime:E")[-2200:])
    raise
