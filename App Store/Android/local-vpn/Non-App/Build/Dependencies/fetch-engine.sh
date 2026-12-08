#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
# Pinned upstream release. The build validates the expected AAR and JNI binding.
python3 - <<'PY'
import json, urllib.request, hashlib, pathlib, zipfile, io
url='https://api.github.com/repos/heiher/hev-socks5-tunnel/releases/tags/2.20.0'
with urllib.request.urlopen(url) as response: release=json.load(response)
asset=next(a for a in release['assets'] if a['name']=='hev-socks5-tunnel.aar')
with urllib.request.urlopen(asset['browser_download_url']) as response: data=response.read()
digest=asset.get('digest')
if not digest or digest!='sha256:'+hashlib.sha256(data).hexdigest(): raise SystemExit('Engine asset digest unavailable or mismatched')
with zipfile.ZipFile(io.BytesIO(data)) as z:
    assert 'classes.jar' in z.namelist()
    assert any(n.startswith('jni/arm64-v8a/') and n.endswith('.so') for n in z.namelist())
pathlib.Path(asset['name']).write_bytes(data)
PY
