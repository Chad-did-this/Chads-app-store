from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / 'Android App' / 'Code (Java Classes)' / 'com' / 'chad' / 'htmlrunner'
javac = shutil.which('javac')
java = shutil.which('java')
if not javac or not java:
    raise SystemExit('Java 17 JDK is required.')

sources = list((ROOT / 'Checks' / 'Android Stubs').rglob('*.java'))
sources += list((SOURCE / 'storage').glob('*.java'))
sources += list((ROOT / 'Checks' / 'Storage').glob('*.java'))
sources += [SOURCE / 'browser' / 'WebsiteProblems.java']
sources += list((ROOT / 'Checks' / 'Browser').glob('*.java'))

with tempfile.TemporaryDirectory() as directory:
    subprocess.run([javac, '-encoding', 'UTF-8', '-d', directory, *map(str, sources)], check=True)
    subprocess.run([java, '-cp', directory, 'com.chad.htmlrunner.storage.WebsiteImporterCheck', *sys.argv[1:]], check=True)
    subprocess.run([java, '-cp', directory, 'com.chad.htmlrunner.browser.WebsiteProblemsCheck'], check=True)
