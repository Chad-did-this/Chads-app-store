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
stage = "/data/local/tmp/live-txt-stage"
tmp = tempfile.TemporaryDirectory()
local = pathlib.Path(tmp.name) / probe

def adb(*args):
    return subprocess.check_output(["adb", "-e", *map(str,args)], encoding="utf-8",timeout=25).strip()

def shell(*args):
    return adb("shell",*args)

assert shell("getprop", "ro.kernel.qemu") == "1" or shell("getprop","ro.boot.qemu") == "1"

def write(value, replace=False):
    local.write_text(value,encoding="utf-8")
    # Pushing directly over an existing document can unlink it, revoking a
    # picker grant. First stage the bytes; model in-place writes and renames separately.
    if replace:
        adb("push",local,path+".new")
        shell("mv",path+".new",path)
    else:
        adb("push",local,stage)
        shell("cat "+stage+" > "+path)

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
                if label == probe and (key != "text" or v != probe):
                    continue
                if label.lower() in v.lower():
                    return node
    if optional: return None
    raise AssertionError("Did not see " + label + "; visible: " + repr(seen[:30]))

def tap(node):
    x,y,r,b=map(int,re.findall(r"\d+",node.get("bounds")))
    shell("input","tap",(x+r)//2,(y+b)//2)

def bounds(node):
    return tuple(map(int,re.findall(r"-?\d+",node.get("bounds"))))

def height(node):
    x,y,r,b = bounds(node)
    return b-y

def has_wide_page():
    tree = ET.fromstring(shell("cat","/data/local/tmp/ui.xml"))
    print([(n.get("class"), n.get("scrollable"), n.get("bounds"))
           for n in tree.iter("node") if n.get("scrollable")=="true" or
           n.get("class","").endswith(("HorizontalScrollView","PageScroller"))],flush=True)
    return any(n.get("scrollable")=="true" and
               n.get("class","").endswith(("HorizontalScrollView","PageScroller"))
               for n in tree.iter("node"))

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
    one_row = height(find("Original line"))
    print("PASS: system file picker -> text reader",flush=True)
    write("Modified line")
    find("Modified line")
    print("PASS: same-length rewrite while open",flush=True)
    write("Modified line\nSecond line")
    find("Second line")
    print("PASS: new line without reopening",flush=True)
    divider = "-"*95
    write(divider)
    line = find(divider[:40])
    assert height(line) == one_row, ("divider must stay full size",height(line),one_row)
    assert has_wide_page(), "95 columns should pan rather than wrap or shrink"
    x,y,r,b = bounds(line)
    shell("input","swipe",x+(r-x)//5,(y+b)//2,x+4*(r-x)//5,(y+b)//2,450)
    find("Follow edits, off")
    print("PASS: 95-column banner, full text height, horizontal swipe",flush=True)
    write("Second line " + "word "*22)
    long_row = height(find("Second line"))
    assert long_row == one_row and has_wide_page(), "normal text must also stay full size"
    tap(find("Wrap, off"))
    wrapped = height(find("Second line"))
    assert wrapped > long_row and not has_wide_page(), ("wrap failed",wrapped,long_row)
    tap(find("Larger text"))
    assert height(find("Second line")) > wrapped, "A+ must work with Wrap"
    print("PASS: Wrap reflows lines, no horizontal overflow, A+ grows text",flush=True)
    shell("am","force-stop",pkg)
    launch()
    find("Second line")
    tap(find("Wrap, on"))
    tap(find("Follow edits, off"))
    find("Follow edits, on")
    print("PASS: persisted access and relaunch",flush=True)
    write("")
    find("This file is empty")
    write("Ready again")
    find("Ready again")
    print("PASS: empty file and recovery",flush=True)
    tap(find("Follow edits"))
    write("Ready again\n" + "Row\n"*44 + "New bottom line")
    tap(find("Go to latest edit"))
    find("New bottom line")
    print("PASS: jump to latest edit",flush=True)
    write("Replacement document",replace=True)
    if find("Replacement document", 3, True) is not None:
        print("PASS: replacement kept the permission",flush=True)
    else:
        # SAF providers are allowed to invalidate a deleted document's grant.
        # The reader must not silently present the stale contents as current.
        if find("Access lost",1,True) is None:
            find("File unavailable",2)
        print("Provider invalidated replaced document; verified stale-file warning",flush=True)
except Exception:
    print(shell("logcat","-d","-s","AndroidRuntime:E")[-2200:])
    raise
