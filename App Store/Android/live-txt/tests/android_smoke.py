"""Black box test. Only run on a disposable Android emulator."""
import pathlib
import re
import struct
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
            if "error:" in shell("uiautomator", "dump", "/data/local/tmp/ui.xml").lower():
                continue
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

def ink_in_reader(area, check_mark=False, first_row=False):
    # Android exposes off-screen text in a TextView to accessibility. Measure
    # actual pixels in this emulator's page (never the toolbar) to prove scrolling.
    raw = subprocess.check_output(["adb","-e","exec-out","screencap"],timeout=25)
    w,h,fmt = struct.unpack_from("<III",raw)
    header = len(raw)-w*h*4
    assert header in (12,16) and fmt in (1,2), (header,w,h,fmt)
    l,t,r,b=area
    if first_row:
        for y in range(max(0,t)+5,min(h,b)-5):
            row=raw[header+4*(w*y+l+20):header+4*(w*y+min(w,r)-20):4]
            if sum(p>180 for p in row)>5:
                return y
        raise AssertionError("last line is offscreen")
    if check_mark:
        # Look for the teal background, not the white glyphs or the Live indicator.
        return sum(1 for y in range(max(0,t)+4,min(h,b)-4,4)
                   for i in range(header+4*(w*y+l+8),header+4*(w*y+min(w,r)-8),16)
                   if 18<=raw[i]<=42 and 62<=raw[i+1]<=96 and 55<=raw[i+2]<=92)
    return sum(1 for y in range(max(0,t)+5,min(h,b)-5,2)
               for p in raw[header+4*(w*y+l+20):header+4*(w*y+min(w,r)-20):8] if p>180)

def measure_grid(area):
    # Compare the rightmost lit pixel of the border with those of the side walls.
    raw = subprocess.check_output(["adb","-e","exec-out","screencap"],timeout=25)
    w,h,fmt=struct.unpack_from("<III",raw)
    offset=len(raw)-w*h*4
    assert fmt in (1,2) and offset in (12,16)
    l,t,r,b=area
    scans=[]
    for y in range(max(0,t)+3,min(b,h)-3):
        line=raw[offset+4*(w*y+max(0,l)):offset+4*(w*y+min(r,w)):4]
        xs=[x for x,v in enumerate(line) if v>115]
        if len(xs)>=2:
            scans.append((len(xs),xs[0],xs[-1]))
    full=[row for row in scans if row[0]>w*.2]
    assert full, ('missing horizontal box borders',area,scans[:5])
    sides=[x for pixels,_,x in scans if pixels < w*.18]
    assert len(sides)>10, ('missing walls',area)
    sides.sort()
    edge=sides[len(sides)//2]
    borders=[e for _,_,e in full]
    assert max(abs(x-edge) for x in borders)<=4, ('misaligned walls',edge,borders)
    return edge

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

def pick_file():
    # A newly booted image may still be finishing setup. Only advance after
    # observing the next screen; a lost first tap must not skip the picker.
    for attempt in range(4):
        start=find("Open TXT file",1,True)
        if start is not None:
            tap(start)
            time.sleep(.7)
        entry=find(probe,2,True)
        if entry is None:
            drawer=find("Show roots",1,True)
            if drawer is not None:
                tap(drawer)
            downloads=find("Downloads",1,True)
            if downloads is not None:
                tap(downloads)
            entry=find(probe,2,True)
        if entry is not None:
            tap(entry)
            line=find("Original line",3,True)
            if line is not None: return line
        print("Waiting for picker on boot; attempt",attempt+1,flush=True)
    return find("Original line",1)

shell("input","keyevent","KEYCODE_WAKEUP")
shell("wm","dismiss-keyguard")
shell("input","keyevent","KEYCODE_HOME")
shell("mkdir","-p","/sdcard/Download")
write("Original line")
shell("am","broadcast","-a","android.intent.action.MEDIA_SCANNER_SCAN_FILE","-d","file://"+path)
try:
    launch()
    original = pick_file()
    one_row = height(original)
    area = bounds(original)
    print("PASS: system file picker -> text reader",flush=True)
    assert ink_in_reader(area,True) < 15
    write("Modified line")
    start = time.monotonic()
    while ink_in_reader(area,True) < 60:
        assert time.monotonic()-start < 4, "no visible edit highlight"
        time.sleep(.12)
    seen = time.monotonic()
    time.sleep(2.18)
    assert ink_in_reader(area,True) < 15, "edit stayed highlighted without touch input"
    print("PASS: edit appeared and cleared without a tap; checked %.2fs after first seeing it" %
          (time.monotonic()-seen),flush=True)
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
    assert find("Follow edits",1,True) is None
    print("PASS: 95-column banner, full text height, horizontal swipe",flush=True)
    write("Second line " + "word "*22)
    long_row = height(find("Second line"))
    assert long_row == one_row and has_wide_page(), "normal text must also stay full size"
    assert find("Wrap",1,True) is None, "wrap must not be present"
    tap(find("Larger text"))
    bigger=height(find("Second line"))
    assert bigger>long_row and has_wide_page(), (long_row,bigger)
    tap(find("Smaller text"))
    assert abs(height(find("Second line"))-long_row)<=1
    print("PASS: no wrap and stable height after zoom cycle",flush=True)
    shell("am","force-stop",pkg)
    launch()
    find("Second line")
    assert find("Wrap",1,True) is None
    print("PASS: persisted access and relaunch",flush=True)
    # Use the same full-height walls with standard and shortened borders.
    for strokes in (22,19):
        wall="│"+" "*22+"│"
        label="│"+" Grid test".ljust(22)+"│"
        write("\n".join(["┌"+"─"*strokes+"┐",label,"├"+"─"*strokes+"┤",wall,
                         "└"+"─"*strokes+"┘"]))
        grid=bounds(find("Grid test"))
        time.sleep(2.15)
        left,top,right,bottom=grid
        shell("input","swipe",left+40,(top+bottom)//2,right-40,(top+bottom)//2,240)
        x0=measure_grid(bounds(find("Grid test")))
        tap(find("Larger text"))
        x1=measure_grid(bounds(find("Grid test")))
        tap(find("Smaller text"))
        x2=measure_grid(bounds(find("Grid test")))
        assert x1>x0 and abs(x0-x2)<=2, (x0,x1,x2)
        print("PASS: box edges align at two scales and restore",strokes,x0,x1,x2,flush=True)
    write("")
    find("This file is empty")
    assert has_wide_page(), "empty save collapsed the page"
    write("Ready again")
    find("Ready again")
    print("PASS: empty file and recovery",flush=True)
    space="\n"*85
    write(space+"New bottom line")
    area=bounds(find("New bottom line"))
    assert ink_in_reader(area)>40, ("bottom line not visible",area)
    l,t,r,b=area
    def scroll_away():
        shell("input","swipe",(l+r)//2,t+(b-t)//5,(l+r)//2,b-(b-t)//5,500)
        time.sleep(1.2)
        assert ink_in_reader(area)<20, "swipe did not move away from the only visible line"
    scroll_away()
    write(space+"New bottom line\nSecond save visible")
    find("Second save visible")
    assert ink_in_reader(area)>40, "did not follow the save after a vertical swipe"
    print("PASS: after scrolling away, the next save came into view with zero taps",flush=True)
    scroll_away()
    shell("input","keyevent","KEYCODE_HOME")
    time.sleep(.9)
    write(space+"Back from background")
    launch()
    find("Back from background")
    assert ink_in_reader(area)>40, "missed an edit while switched to another app"
    print("PASS: saved while hidden, visible on return with no refresh",flush=True)
    # Focus the selectable text. A reset selection must not pull the viewport to
    # line one on a save. Leave all earlier rows blank so only the tail has ink.
    tap_y=ink_in_reader(area,first_row=True)
    shell("input","tap",l+90,tap_y+10)
    tail="1. Account settings"
    write(space+tail)
    find(tail)
    base_row=ink_in_reader(area,first_row=True)
    assert base_row>t+(b-t)//2, "document ended away from the bottom"
    for row in ("2. Save the details","3. Access granted"):
        tail+="\n"+row
        write(space+tail)
        find(row)
        now = ink_in_reader(area,first_row=True)
        assert base_row-one_row <= now <= base_row+5, ("unexpected shift",base_row,now)
        base_row=now
    write(space+tail.replace("granted","enabled"))
    find("Access enabled")
    final_row=ink_in_reader(area,first_row=True)
    assert abs(final_row-base_row)<=3, ("visible edit moved the page",base_row,final_row)
    print("PASS: focused reader, two appends at bottom and an in-view edit without jumping",flush=True)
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
