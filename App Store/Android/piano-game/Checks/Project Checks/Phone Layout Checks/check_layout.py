from html.parser import HTMLParser
import json
from pathlib import Path
import re
import shutil
import subprocess
import tempfile


class LayoutResult(HTMLParser):
    def __init__(self):
        super().__init__()
        self.inside = False
        self.state = None
        self.parts = []

    def handle_starttag(self, tag, attributes):
        values = dict(attributes)
        if tag == "pre" and values.get("id") == "layout-result":
            self.inside = True
            self.state = values.get("data-state")

    def handle_endtag(self, tag):
        if tag == "pre":
            self.inside = False

    def handle_data(self, data):
        if self.inside:
            self.parts.append(data)


def fixture_html():
    assets = Path(__file__).resolve().parents[3] / "Actual Android App/Source Code/Game Screens and Logic"
    bundle = json.loads((assets / "App Startup and Navigation/bundle.json").read_text())
    page = (assets / "index.html").read_text()
    page = re.sub(r'<script src="App Startup and Navigation/bootstrap.js" defer></script>', "", page)
    page = re.sub(r'<p id="bootStatus"[^>]*>.*?</p>', "", page)
    screens = "\n".join((assets / path).read_text() for path in bundle["screens"])
    page = page.replace('<main id="app" hidden></main>', '<main id="app">'+screens+'</main>')
    styles = "\n".join('<style>'+ (assets / path).read_text() +'</style>' for path in bundle["styles"])
    scripts = "\n".join('<script>'+ (assets / path).read_text() +'</script>' for path in bundle["scripts"])
    page = page.replace("</head>",styles+"</head>").replace("</body>",scripts+"</body>")
    page = page.replace("</head>", """<script>
try {localStorage.clear();} catch {}
window.__pianoFrames = new Map();
window.__pianoFrameId = 0;
window.__pianoTime = 100;
window.requestAnimationFrame = callback => {const id=++window.__pianoFrameId;window.__pianoFrames.set(id,callback);return id;};
window.cancelAnimationFrame = id => window.__pianoFrames.delete(id);
performance.now = () => window.__pianoTime;
window.__pianoAdvance = time => {
    window.__pianoTime=time;
    const callbacks=[...window.__pianoFrames.entries()];
    for (const [id,callback] of callbacks) {window.__pianoFrames.delete(id);callback(time);}
};
</script></head>""")
    return page


def main():
    browser = next((shutil.which(name) for name in (
        "google-chrome", "google-chrome-stable", "chromium", "chromium-browser"
    ) if shutil.which(name)), None)
    if browser is None:
        raise SystemExit("Chrome is required to check the rendered practice layout.")

    fixture = json.dumps(fixture_html()).replace("</", "<\\/")
    script = r"""
const fixture = FIXTURE;
const result = document.getElementById('layout-result');
const sizes = [[320,640],[342,740],[360,800],[412,915],[768,1024],[844,390]];
const messages = [
    ['Ready to play','Ready'],
    ['Correct · C3','Heard C3'],
    ['Wrong · C♯3','Heard C♯3'],
    ['Too early or late · D♭3','Listening · waiting for a clear piano note'],
    ['Missed note','Microphone listening · play your piano'],
    ['Get ready…','Listening · quiet input']
];
const anchors = ['gameScreen','gameHome','practiceRows','paper','gameFooter','feedback','hintSlot','micIndicator','status'];
function snapshot(doc) {
    const visibleAnchors = doc.getElementById('leftPaper').hidden ? anchors : [...anchors,'leftPaper'];
    return Object.fromEntries(visibleAnchors.map(id => {
        const rect = doc.getElementById(id).getBoundingClientRect();
        return [id, [rect.x, rect.y, rect.width, rect.height]];
    }));
}
(async () => {
    try {
        let checks = 0;
        for (const [width,height] of sizes) {
            const frame = document.createElement('iframe');
            frame.style.cssText = `display:block;border:0;width:${width}px;height:${height}px;`;
            const loaded = new Promise(resolve => frame.addEventListener('load',resolve,{once:true}));
            frame.srcdoc = fixture;
            document.body.append(frame);
            await loaded;
            const doc = frame.contentDocument;
            if (!doc.getElementById('autoRetry').checked || doc.getElementById('micSensitivity').value !== 'max') {
                throw new Error('Retry and maximum sensitivity must be the defaults');
            }
            if (doc.querySelector('[data-clef="both"]').getAttribute('aria-pressed') !== 'true') throw new Error('Both Hands must be the fresh default');
            doc.getElementById('mode').value='wait';
            doc.getElementById('mode').dispatchEvent(new frame.contentWindow.Event('change'));
            if (!doc.getElementById('autoRetry').disabled) throw new Error('Timed retry must be inactive in Wait mode');
            doc.getElementById('mode').value='timed';
            doc.getElementById('mode').dispatchEvent(new frame.contentWindow.Event('change'));
            if (doc.getElementById('autoRetry').disabled) throw new Error('Timed retry must return in Timed mode');
            doc.getElementById('autoRetry').checked = false;
            if (doc.querySelector('#settingsModern,#settingsTraditional,#modernSettings,#traditionalSettings')) {
                throw new Error('Settings must be a single shared page without mode-specific panels');
            }
            for (const control of doc.querySelectorAll('input,select')) {
                if (!control.closest('#settings')) throw new Error('Setting remains outside Settings: '+control.outerHTML);
            }
            for (const [screen,home] of [['gameScreen','gameHome'],['modernScreen','modernHome']]) {
                const buttons=[...doc.getElementById(screen).querySelectorAll('button')].filter(button=>!button.closest('#testkeys'));
                if (buttons.length!==1 || buttons[0].id!==home || buttons[0].textContent!=='Back to Home') {
                    throw new Error(screen+' must have only Back to Home besides piano input keys');
                }
            }
            doc.getElementById('demo').click();
            doc.getElementById('micIndicator').hidden = false;
            doc.getElementById('keyDetails').hidden = true;
            for (const practiceHand of ['treble','bass','both']) {
            doc.querySelector(`[data-clef="${practiceHand}"]`).click();
            const left = doc.getElementById('leftPaper');
            if (left.hidden !== (practiceHand !== 'both')) throw new Error('Incorrect hand row visibility');
            if (practiceHand === 'both') {
                const rightRect = doc.getElementById('paper').getBoundingClientRect();
                const leftRect = left.getBoundingClientRect();
                if (leftRect.top < rightRect.bottom || Math.abs(leftRect.width-rightRect.width)>0.5) {
                    throw new Error('Hand rows are not stacked with matching widths');
                }
                const rightHit = doc.querySelector('#staff line[stroke-dasharray]').getBoundingClientRect();
                const leftHit = doc.querySelector('#leftStaff line[stroke-dasharray]').getBoundingClientRect();
                if (Math.abs(rightHit.x-leftHit.x)>0.5) throw new Error('Hand hit lines are misaligned');
            }
            for (let settle=0;settle<3;settle++) frame.contentWindow.draw();
            doc.scrollingElement.scrollTop = Math.min(40, doc.scrollingElement.scrollHeight - height);
            const initial = snapshot(doc);
            const scrollTop = doc.scrollingElement.scrollTop;
            const scrollHeight = doc.scrollingElement.scrollHeight;
            for (let pass=0;pass<3;pass++) {
                const speed = [30,75,180][pass];
                const speedControl = doc.getElementById('bpm');
                speedControl.value = String(speed);
                speedControl.dispatchEvent(new frame.contentWindow.Event('input',{bubbles:true}));
                if (doc.getElementById('bpm').value !== String(speed) || doc.getElementById('bpmOut').textContent !== `${speed} BPM`) {
                    throw new Error('Live speed control did not sync with Settings');
                }
                frame.contentWindow.draw();
                for (const id of practiceHand === 'both' ? ['staff','leftStaff'] : ['staff']) {
                    const svg = doc.getElementById(id);
                    const zone = svg.querySelector('[data-hit-zone]');
                    const hit = svg.querySelector('line[stroke-dasharray]');
                    const start = zone.x.baseVal.value, end = start + zone.width.baseVal.value;
                    if (start < 0 || end > svg.viewBox.baseVal.width || hit.x1.baseVal.value < start || hit.x1.baseVal.value > end) {
                        throw new Error('Green hit area is outside the staff or does not include the timing line');
                    }
                }
                const showNames = pass !== 1;
                doc.getElementById('hintToggle').checked=showNames;
                doc.getElementById('hintToggle').dispatchEvent(new frame.contentWindow.Event('change',{bubbles:true}));
                for (const [feedback,status] of messages) {
                    doc.getElementById('feedback').textContent = feedback;
                    doc.getElementById('status').textContent = status;
                    doc.getElementById('hintText').textContent = pass === 2 ? 'Next note: C♯3' : 'Next note: C3';
                    doc.getElementById('micSensitivity').value = ['high','max','low'][pass];
                    for (const id of ['correct','wrong','missed','streak']) {
                        doc.getElementById(id).textContent = pass === 2 ? '9999' : '0';
                    }
                    const current = snapshot(doc);
                    for (const id of Object.keys(initial)) {
                        current[id].forEach((value,index) => {
                            if (Math.abs(value - initial[id][index]) > 0.5) {
                                throw new Error(`${width}x${height}: ${id} moved or resized after ${JSON.stringify(status)}: ${initial[id]} -> ${current[id]}`);
                            }
                        });
                    }
                    if (doc.scrollingElement.scrollHeight !== scrollHeight || Math.abs(doc.scrollingElement.scrollTop-scrollTop)>0.5) {
                        throw new Error(`${width}x${height}: document height or scroll position changed`);
                    }
                    checks++;
                }
            }
            }
            doc.getElementById('gameHome').click();
            doc.getElementById('start').click();
            if (doc.getElementById('modeChooser').hidden || !doc.getElementById('home').hidden) {
                throw new Error('Play did not open the mode picker');
            }
            doc.getElementById('practiceInput').value='touch';
            doc.getElementById('mode').value='timed';
            doc.getElementById('range').value='beginner';
            doc.getElementById('acc').value='natural';
            doc.getElementById('hintToggle').checked=true;
            await doc.getElementById('chooseModern').onclick();
            if (doc.getElementById('modernScreen').hidden || !doc.getElementById('gameScreen').hidden) {
                throw new Error('Modern did not open independently of Traditional');
            }
            for (const modernHand of ['treble','bass','both']) {
                doc.getElementById('modernHome').click();
                doc.querySelector(`[data-clef="${modernHand}"]`).click();
                await doc.getElementById('chooseModern').onclick();
                const board = doc.getElementById('modernStage').getBoundingClientRect();
                const footer = doc.getElementById('modernFeedback').getBoundingClientRect();
                const screen = doc.getElementById('modernScreen').getBoundingClientRect();
                const legend = doc.getElementById('modernLegend').getBoundingClientRect();
                if (board.height < 118 || board.top < screen.top || footer.top < board.bottom-1 || legend.bottom > screen.bottom+.5) {
                    throw new Error(`${width}x${height}: Modern board or footer does not fit the screen`);
                }
                const svg = doc.getElementById('modernPiano');
                const hit = svg.querySelector('[data-modern-hit]');
                if (!hit || hit.y1.baseVal.value <= 0 || hit.y1.baseVal.value >= svg.viewBox.baseVal.height) {
                    throw new Error('Modern keyboard hit line is missing or outside the board');
                }
                const keys = new Map([...svg.querySelectorAll('[data-modern-key]')].map(key => [key.dataset.modernKey,key]));
                if (keys.size < 13 || !svg.querySelectorAll('[data-modern-note]').length) {
                    throw new Error('Modern must render a piano keyboard and upcoming notes');
                }
                for (const note of svg.querySelectorAll('[data-modern-note]')) {
                    const key = keys.get(note.dataset.modernNote);
                    const bar = note.querySelector('rect'), face = key && key.querySelector('rect');
                    if (!bar || !face || Math.abs(bar.x.baseVal.value+bar.width.baseVal.value/2-face.x.baseVal.value-face.width.baseVal.value/2) > .1) {
                        throw new Error('A falling note is not aligned with its exact piano key');
                    }
                }
                if (svg.querySelector('#modernClipRect').height.baseVal.value !== svg.viewBox.baseVal.height
                    || svg.querySelector('#modernFallingBars').getAttribute('pointer-events') !== 'none') {
                    throw new Error('Falling notes must pass below the line without blocking touch keys');
                }
                const key = keys.values().next().value;
                const stableIds = ['modernStage','modernFeedback','modernStatus','modernHome'];
                const before = stableIds.map(id => {
                    const r=doc.getElementById(id).getBoundingClientRect();
                    return [r.x,r.y,r.width,r.height];
                });
                frame.contentWindow.__pianoAdvance(100);
                frame.contentWindow.__pianoAdvance(200);
                if (!key.isConnected || !doc.getElementById('modernPiano').contains(key)) {
                    throw new Error('Animation replaced a live touch-key node');
                }
                for (const message of ['Correct · C3','Missed · C3','Microphone input needs the Android app. Use the on-screen test keys here.']) {
                    doc.getElementById('modernFeedback').textContent=message;
                    doc.getElementById('modernStatus').textContent=message;
                    stableIds.forEach((id,index) => {
                        const r=doc.getElementById(id).getBoundingClientRect();
                        [r.x,r.y,r.width,r.height].forEach((value,axis) => {
                            if (Math.abs(value-before[index][axis])>.5) throw new Error(`${width}x${height}: Modern ${id} moved with feedback`);
                        });
                    });
                    checks++;
                }
            }
            doc.getElementById('modernHome').click();
            doc.querySelector('[data-clef="treble"]').click();
            doc.getElementById('density').value='2';
            doc.getElementById('bpm').value='180';
            doc.getElementById('bpm').dispatchEvent(new frame.contentWindow.Event('input',{bubbles:true}));
            await doc.getElementById('chooseModern').onclick();
            const piano=doc.getElementById('modernPiano');
            const stationaryKeyboard=piano.querySelector('#modernKeyboardKeys').outerHTML;
            for (const key of piano.querySelectorAll('[data-modern-key]')) {
                const black=[1,3,6,8,10].includes(Number(key.dataset.modernKey)%12);
                if (key.querySelector('rect').getAttribute('fill')!==(black ? '#15181e' : '#fffdf3')) {
                    throw new Error('Piano keys must retain their black and white colors');
                }
                if (black) {
                    const labels=key.querySelectorAll('tspan');
                    if (labels.length!==2 || !labels[0].textContent.includes('♯') || !labels[1].textContent.includes('♭')) {
                        throw new Error('Black keys must show both sharp and flat names');
                    }
                }
            }
            const first=piano.querySelector('[data-note-at="1.5"]');
            if (!first) throw new Error('Missing first Modern note for crossing test');
            const midi=first.dataset.modernNote;
            const rect=first.querySelector('rect');
            const line=piano.querySelector('[data-modern-hit]').y1.baseVal.value;
            const length=rect.height.baseVal.value;
            const scale=(line-rect.y.baseVal.value-length)/1.5;
            const span=length/scale;
            const tempo=Number(doc.getElementById('bpm').value);
            let clock=100;
            frame.contentWindow.__pianoAdvance(clock);
            function advanceToBeat(beat) {
                const target=100+beat/tempo*60000;
                while (clock<target-.001) {clock=Math.min(target,clock+50);frame.contentWindow.__pianoAdvance(clock);}
            }
            advanceToBeat(1.5+span);
            const crossing=piano.querySelector('[data-note-at="1.5"] rect');
            if (!crossing || crossing.y.baseVal.value < line-.1 || Number(doc.getElementById('modernMissed').textContent)!==0) {
                throw new Error('A bar must pass through the line and remain hittable at its trailing edge');
            }
            const face=piano.querySelector(`[data-modern-key="${midi}"] rect`);
            const keyRect=face.getBoundingClientRect();
            const target=doc.elementFromPoint(keyRect.x+keyRect.width/2,keyRect.y+Math.min(8,keyRect.height/3));
            if (!target || target.closest('[data-modern-key]')?.dataset.modernKey!==midi) {
                throw new Error('A passing bar blocked its underlying touch key');
            }
            target.dispatchEvent(new frame.contentWindow.PointerEvent('pointerdown',{bubbles:true}));
            const green=piano.querySelector('[data-note-at="1.5"]');
            if (doc.getElementById('modernCorrect').textContent!=='1' || green?.dataset.result!=='correct'
                || green.querySelector('rect').getAttribute('fill')!=='#8ce6b7') {
                throw new Error('Line contact must score the matching bar green');
            }
            if (piano.querySelector('#modernKeyboardKeys').outerHTML!==stationaryKeyboard) {
                throw new Error('Crossing notes or a correct press changed the piano keyboard');
            }
            piano.querySelector('[data-modern-key="61"] rect').dispatchEvent(new frame.contentWindow.PointerEvent('pointerdown',{bubbles:true}));
            if (doc.getElementById('modernWrong').textContent!=='1'
                || piano.querySelector('#modernKeyboardKeys').outerHTML!==stationaryKeyboard) {
                throw new Error('An incorrect press must leave piano keys black and white');
            }
            const keyboardHeight=piano.viewBox.baseVal.height-line;
            advanceToBeat(1.5+span+keyboardHeight*.35/scale);
            const below=piano.querySelector('[data-note-at="1.5"] rect');
            if (!below || below.y.baseVal.value<=line || below.getAttribute('fill')!=='#8ce6b7') {
                throw new Error('A green bar disappeared before passing below the line');
            }
            async function keyboardPixels(includeNotes) {
                const copy=piano.cloneNode(true);
                if (!includeNotes) copy.querySelector('#modernFallingBars').remove();
                const width=Math.ceil(piano.viewBox.baseVal.width);
                const height=Math.ceil(piano.viewBox.baseVal.height);
                copy.setAttribute('width',String(width));
                copy.setAttribute('height',String(height));
                const source=new XMLSerializer().serializeToString(copy);
                const url=URL.createObjectURL(new Blob([source],{type:'image/svg+xml'}));
                try {
                    const image=new Image();
                    image.src=url;
                    await image.decode();
                    const canvas=document.createElement('canvas');
                    canvas.width=width;canvas.height=height;
                    const context=canvas.getContext('2d');
                    context.drawImage(image,0,0,width,height);
                    const top=Math.ceil(line+3);
                    return context.getImageData(0,top,width,height-top).data;
                } finally {
                    URL.revokeObjectURL(url);
                }
            }
            const [withNotes,withoutNotes]=await Promise.all([keyboardPixels(true),keyboardPixels(false)]);
            if (withNotes.some((value,index)=>value!==withoutNotes[index])) {
                throw new Error('Falling notes are visible over the piano instead of behind it');
            }
            advanceToBeat(1.5+(length+keyboardHeight+1)/scale);
            if (piano.querySelector('[data-note-at="1.5"]')) throw new Error('A fully offscreen bar was retained');
            checks+=10;
            doc.getElementById('modernHome').click();
            if (!doc.getElementById('modernScreen').hidden) throw new Error('Modern did not close');
            if (doc.getElementById('home').hidden) throw new Error('Mode Back did not return home');
            doc.getElementById('openSongs').click();
            if (doc.getElementById('songsScreen').hidden || !doc.getElementById('home').hidden) {
                throw new Error('Record / songs did not open its own screen');
            }
            const songText='PIANO_SONG 1\ntitle=Browser song\nbpm=75\nmiddleC=C3\n0,C3,0.5,right\n';
            function importSongText(text) {
                let requestId;
                frame.contentWindow.AndroidSongs = {
                    load(value) { requestId = value; }
                };
                doc.getElementById('loadSong').click();
                if (typeof requestId !== 'string') throw new Error('The file request has no ID');
                frame.contentWindow.dispatchEvent(new frame.contentWindow.CustomEvent(
                    'piano-song-file', {detail: {requestId, text}}
                ));
            }
            importSongText(songText);
            if (doc.getElementById('songTitle').textContent!=='Browser song' || doc.getElementById('practiceSong').disabled) {
                throw new Error('A valid song did not become available for practice');
            }
            importSongText('0,Q3,1');
            if (doc.getElementById('songTitle').textContent!=='Browser song') throw new Error('An invalid import replaced the song');
            doc.getElementById('autoRetry').checked=true;
            doc.getElementById('bpm').value='75';
            doc.getElementById('bpm').dispatchEvent(new frame.contentWindow.Event('input',{bubbles:true}));
            doc.getElementById('practiceSong').click();
            await doc.getElementById('chooseModern').onclick();
            const songClock=frame.contentWindow.__pianoTime;
            for (let offset=0;offset<=3400;offset+=20) frame.contentWindow.__pianoAdvance(songClock+offset);
            if (doc.getElementById('modernMissed').textContent!=='1'
                || !doc.getElementById('modernFeedback').textContent.includes('Retry')
                || !doc.getElementById('modernPiano').querySelector('[data-modern-note="60"][data-note-at="3"]')) {
                throw new Error('Missing a song note did not replay the same Modern track');
            }
            for (let offset=3500;offset<=14000;offset+=100) frame.contentWindow.__pianoAdvance(songClock+offset);
            if (doc.getElementById('modernMissed').textContent!=='1') throw new Error('Silent retry entered another rewind loop');
            doc.querySelector('[data-modern-key="60"] rect').dispatchEvent(new frame.contentWindow.PointerEvent('pointerdown',{bubbles:true}));
            if (doc.getElementById('modernCorrect').textContent!=='1' || doc.getElementById('modernInstruction').textContent.includes('Retry')) throw new Error('Modern retry did not resume after the correct note');
            doc.getElementById('modernHome').click();
            doc.getElementById('start').click();
            await doc.getElementById('chooseTraditional').onclick();
            const traditionalClock=frame.contentWindow.__pianoTime;
            for (let offset=0;offset<=3400;offset+=20) frame.contentWindow.__pianoAdvance(traditionalClock+offset);
            if (doc.getElementById('missed').textContent!=='1' || !doc.getElementById('feedback').textContent.includes('Retry')) {
                throw new Error('Missing a song note did not replay the Traditional track');
            }
            for (let offset=3500;offset<=14000;offset+=100) frame.contentWindow.__pianoAdvance(traditionalClock+offset);
            if (doc.getElementById('missed').textContent!=='1') throw new Error('Traditional entered a repeated rewind loop');
            [...doc.querySelectorAll('#testkeys button')].find(button=>button.textContent==='C3').click();
            if (doc.getElementById('correct').textContent!=='1' || doc.getElementById('instruction').textContent.includes('Retry')) throw new Error('Traditional retry did not resume after the correct note');
            doc.getElementById('gameHome').click();
            if (frame.contentWindow.__pianoFrames.size!==0) throw new Error('A play animation loop remains on Home');
            checks+=14;
            doc.getElementById('openSongs').click();
            const multiSong='PIANO_SONG 2\ntitle=Sectioned song\nbpm=75\nmiddleC=C3\n[Right Hand]\n0,C3,.4,right\n.8,D3,.4,right\n[Left Hand]\n0,C2,.4,left\n.8,D2,.4,left\n[Both Hands]\n0,C3,.4,right\n.8,D2,.4,left\n';
            importSongText(multiSong);
            let staleRequest;
            frame.contentWindow.AndroidSongs = {load(value) { staleRequest = value; }};
            doc.getElementById('loadSong').click();
            if (['loadSong','recordSong','saveSong','practiceSong'].some(id => !doc.getElementById(id).disabled)) {
                throw new Error('A pending file request leaves conflicting controls active');
            }
            doc.getElementById('songsHome').click();
            frame.contentWindow.dispatchEvent(new frame.contentWindow.CustomEvent(
                'piano-song-file', {detail: {requestId: staleRequest, text: 'title=Stale file\n0,C3,.4,right'}}
            ));
            doc.getElementById('openSongs').click();
            if (doc.getElementById('songTitle').textContent !== 'Sectioned song') {
                throw new Error('A file result replaced the song after leaving its page');
            }
            doc.getElementById('songsHome').click();
            checks += 2;
            for (const [chosenHand,label,midi] of [['treble','Right Hand',60],['bass','Left Hand',48],['both','Both Hands',60]]) {
                doc.getElementById('openSettings').click();
                doc.querySelector(`[data-clef="${chosenHand}"]`).click();
                doc.getElementById('settingsBack').click();
                doc.getElementById('openSongs').click();
                if (!doc.getElementById('songSummary').textContent.includes(label+' section · 2 notes')) {
                    throw new Error('Song preview did not select '+label+' from a single TXT');
                }
                doc.getElementById('practiceSong').click();
                await doc.getElementById('chooseModern').onclick();
                if (!doc.getElementById('modernPiano').querySelector(`[data-modern-note="${midi}"][data-note-at="3"]`)) {
                    throw new Error('Modern did not use the chosen '+label+' section');
                }
                doc.getElementById('modernHome').click();
                doc.getElementById('start').click();
                await doc.getElementById('chooseTraditional').onclick();
                const keyNames=[...doc.getElementById('testkeys').querySelectorAll('button')].map(button=>button.textContent);
                if (!keyNames.includes(chosenHand==='bass'?'C2':'C3') || keyNames.length!==2) {
                    throw new Error('Traditional did not use only the chosen '+label+' section');
                }
                doc.getElementById('gameHome').click();
                checks+=2;
            }
            frame.remove();
        }
        result.dataset.state = 'passed';
        result.textContent = JSON.stringify({checks,viewports:sizes.length,handModes:3,layout:'stable'});
    } catch (error) {
        result.dataset.state = 'failed';
        result.textContent = error.stack;
    }
})();
""".replace("FIXTURE", fixture, 1)
    page = '<!doctype html><html><body><pre id="layout-result" data-state="pending"></pre><script>' + script + "</script></body></html>"

    with tempfile.TemporaryDirectory(prefix="piano-layout-") as directory:
        path = Path(directory) / "check.html"
        path.write_text(page)
        run = subprocess.run([
            browser, "--headless", "--no-sandbox", "--disable-gpu", "--disable-dev-shm-usage",
            "--no-first-run", "--no-default-browser-check", "--hide-scrollbars",
            "--allow-file-access-from-files", "--virtual-time-budget=5000", "--dump-dom",
            "--user-data-dir=" + str(Path(directory) / "profile"), path.as_uri(),
        ], capture_output=True, text=True, timeout=45)

    parsed = LayoutResult()
    parsed.feed(run.stdout)
    message = "".join(parsed.parts)
    if run.returncode != 0 or parsed.state != "passed":
        raise SystemExit(message or run.stderr[-3000:] or "Browser layout check did not complete.")
    print("Practice layout checks passed:", message)


if __name__ == "__main__":
    main()
