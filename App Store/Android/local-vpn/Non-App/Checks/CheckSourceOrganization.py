"""Check the authored Java layout and unique generated package paths."""
from pathlib import Path
import re

app = Path("App")
expected = {"activitylog", "appfirewall", "datausage", "dnsmanager",
            "domainblocking", "fulltraffic", "ipblocking", "portblocking"}
actual = {p.name for p in (app / "features").iterdir() if p.is_dir()}
if actual != expected:
    raise SystemExit(f"Feature folders differ: {actual ^ expected}")
seen = set()
for file in app.rglob("*.java"):
    relative = file.relative_to(app)
    if relative.parts[0] not in {"features", "home", "shared"} or len(relative.parts) > 4:
        raise SystemExit(f"Unexpected authored source path: {relative}")
    package = re.search(r"(?m)^\s*package\s+([\w.]+)\s*;", file.read_text(encoding="utf-8"))
    if not package:
        raise SystemExit(f"Missing Java package: {file}")
    name = (package.group(1), file.name)
    if name in seen:
        raise SystemExit(f"Duplicate Java source: {name}")
    seen.add(name)
print(f"Source organization: {len(seen)} unique Java files, eight feature folders")
