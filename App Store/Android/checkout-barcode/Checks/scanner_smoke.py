import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "com.chaddidthis.checkout"
REPORT = pathlib.Path("checkout-runtime")
REPORT.mkdir(exist_ok=True)


def adb(*arguments, timeout=25):
    return subprocess.run(
        ["adb", *arguments], check=True, capture_output=True, text=True, timeout=timeout
    ).stdout


def screen():
    adb("shell", "uiautomator", "dump", "/sdcard/checkout-smoke.xml", timeout=12)
    xml = adb("shell", "cat", "/sdcard/checkout-smoke.xml")
    return ET.fromstring(xml)


def wait_for(match, seconds=60):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        try:
            tree = screen()
            for node in tree.iter("node"):
                if match(node):
                    return node
        except (subprocess.SubprocessError, ET.ParseError):
            pass
        time.sleep(1)
    raise AssertionError("Expected scanner UI did not appear")


def tap(node):
    positions = [int(number) for number in re.findall(r"\d+", node.get("bounds", ""))]
    x = (positions[0] + positions[2]) // 2
    y = (positions[1] + positions[3]) // 2
    adb("shell", "input", "tap", str(x), str(y))


try:
    adb("install", "-r", sys.argv[1], timeout=90)
    adb("logcat", "-c")
    adb("shell", "am", "start", "-W", "-n", PACKAGE + "/.app.MainActivity")
    tap(wait_for(lambda node: node.get("text") == "Scan a barcode"))
    permission = wait_for(
        lambda node: node.get("resource-id", "").endswith("permission_allow_foreground_only_button")
        or node.get("text") == "Point camera at the barcode",
        seconds=45,
    )
    if permission.get("text") != "Point camera at the barcode":
        tap(permission)

    wait_for(lambda node: node.get("text") == "Point camera at the barcode", seconds=65)
    time.sleep(3)
    wait_for(lambda node: node.get("text") == "Point camera at the barcode", seconds=15)
    assert adb("shell", "pidof", PACKAGE).strip(), "App process exited during camera preview"
    (REPORT / "scanner-screen.xml").write_text(ET.tostring(screen(), encoding="unicode"))
    adb("shell", "input", "keyevent", "4")
    wait_for(lambda node: node.get("text") == "Scan a barcode", seconds=30)
    (REPORT / "result.txt").write_text("PASS: first launch, camera permission, live camera preview, and return to setup.\n")
    print("PASS: signed APK opened camera preview and returned to setup.")
finally:
    try:
        (REPORT / "android-crash-log.txt").write_text(adb("logcat", "-d", "-b", "crash"))
        (REPORT / "activities.txt").write_text(adb("shell", "dumpsys", "activity", "activities"))
    except subprocess.SubprocessError:
        pass
