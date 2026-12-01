from html.parser import HTMLParser
import json
from pathlib import Path
from pathlib import PurePosixPath
import sys
from zipfile import ZipFile


ASSETS = Path(__file__).resolve().parents[3] / "Actual Android App/Source Code/Game Screens and Logic"


class ScreenIds(HTMLParser):
    def __init__(self):
        super().__init__()
        self.ids = set()

    def handle_starttag(self, tag, attributes):
        value = dict(attributes).get("id")
        if value:
            if value in self.ids:
                raise ValueError("Duplicate screen element ID: " + value)
            self.ids.add(value)


def check_source():
    bundle = json.loads((ASSETS / "App Startup and Navigation/bundle.json").read_text())
    resources = ["index.html", "App Startup and Navigation/bootstrap.js", "App Startup and Navigation/bundle.json"]
    for category, extension in (("styles", ".css"), ("scripts", ".js"), ("screens", ".html")):
        for resource in bundle[category]:
            path = PurePosixPath(resource)
            if path.is_absolute() or ".." in path.parts or any(character in resource for character in ":\\?#"):
                raise ValueError("Invalid bundled asset path: " + resource)
            if path.suffix != extension:
                raise ValueError("Wrong resource type: " + resource)
            resources.append(resource)
    if len(resources) != len(set(resources)):
        raise ValueError("The bundle manifest contains duplicate resources")
    actual = {path.relative_to(ASSETS).as_posix() for path in ASSETS.rglob("*") if path.is_file()}
    if actual != set(resources):
        raise ValueError("Bundle manifest does not match source files: " + repr(actual ^ set(resources)))
    ids = ScreenIds()
    for resource in ["index.html", *bundle["screens"]]:
        ids.feed((ASSETS / resource).read_text())
    return resources


def check_apk(path):
    resources = check_source()
    with ZipFile(path) as apk:
        actual = {name.removeprefix("assets/") for name in apk.namelist() if name.startswith("assets/") and not name.endswith("/")}
        if actual != set(resources):
            raise ValueError("APK has missing or stale bundled files: " + repr(actual ^ set(resources)))
        for resource in resources:
            if apk.read("assets/" + resource) != (ASSETS / resource).read_bytes():
                raise ValueError("APK contains stale source: " + resource)
        scripts = "\n".join(apk.read("assets/" + path).decode("utf-8") for path in resources if path.endswith((".html", ".js")))
        for obsolete in ("getUserMedia", "AudioContext", "webkitAudioContext"):
            if obsolete in scripts:
                raise ValueError("Browser microphone code remains in the APK: " + obsolete)
        if "AndroidMic" not in scripts:
            raise ValueError("The native microphone bridge is missing from the APK")
    print(f"Piano APK verified: {len(resources)} exact bundled resources and native microphone integration.")


if __name__ == "__main__":
    if sys.argv[1:] == ["--source"]:
        print(f"Piano source bundle verified: {len(check_source())} resources.")
    else:
        check_apk(Path(sys.argv[1]))
