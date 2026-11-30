const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const assets = path.join(__dirname, '../app/src/main/assets');

function loadGame(bridge) {
    const elements = new Map();
    function element(id) {
        if (!elements.has(id)) elements.set(id, {
            hidden: !['home'].includes(id),
            value: '', checked: false, disabled: false,
            style: {}, dataset: {}, clientWidth: 400,
            setAttribute(name, value) { this[name] = value; },
            replaceChildren(...children) { this.children = children; }
        });
        return elements.get(id);
    }
    for (const [id, value] of Object.entries({
        bpm: '75', density: '1', mode: 'timed', range: 'beginner', acc: 'natural', middleCLabel: '3', micSensitivity: 'high', practiceInput: 'microphone', rightStartingC: '60', leftStartingC: '48',
    })) element(id).value = value;
    element('hintToggle').checked = true;
    for (const id of ['rightStartingC','leftStartingC']) element(id).options = [36,48,60,72].map(value => ({value:String(value)}));
    function node() {
        return {dataset: {}, style: {}, children: [],
            setAttribute(name, value) { this[name] = value; },
            replaceChildren(...children) { this.children = children; }};
    }
    const hands = ['treble', 'bass', 'both'].map(clef => Object.assign(node(), {dataset: {clef}}));
    const studyHands = ['treble', 'bass', 'both'].map(studyHand =>
        Object.assign(node(), {dataset: {studyHand}}));
    const studyRanges = [node()];
    const studyAccidentals = [node()];
    const selectors = {
        '[data-clef]': hands, '[data-study-hand]': studyHands,
        '[data-study-range]': studyRanges, '[data-study-acc]': studyAccidentals
    };
    const events = {};
    function listen(name, callback) {
        const previous = events[name];
        events[name] = previous ? (...args) => { previous(...args); callback(...args); } : callback;
    }
    const animations = new Map();
    let nextAnimation = 1;
    let clock = 100;
    const document = {
        hidden: false,
        getElementById: element,
        querySelectorAll: selector => selectors[selector] || [],
        createElement: node,
        addEventListener: listen
    };
    const context = vm.createContext({
        document, AndroidMic: bridge, Float32Array, console,
        performance: {now: () => clock},
        setTimeout, clearTimeout,
        requestAnimationFrame(callback) { const id=nextAnimation++; animations.set(id,callback); return id; },
        cancelAnimationFrame(id) { animations.delete(id); },
        addEventListener: listen,
        atob: value => {
            if (!/^[A-Za-z0-9+/]*={0,2}$/.test(value)) throw new Error('Invalid base64');
            return Buffer.from(value, 'base64').toString('binary');
        }
    });
    context.window = context;
    for (const name of ['pitch.js', 'native-microphone.js', 'piano-input.js', 'game.js', 'note-study.js', 'modern-session.js', 'modern-practice.js', 'play-modes.js']) {
        vm.runInContext(fs.readFileSync(path.join(assets, 'js', name), 'utf8'), context);
    }
    function frame(time) {
        clock = time;
        const current = [...animations.entries()];
        for (const [id,callback] of current) { animations.delete(id); callback(time); }
    }
    return {context, element, events, document, frame, run: code => vm.runInContext(code, context)};
}

function fakeBridge() {
    return {
        state: 'stopped', packet: '', stops: 0, starts: 0,
        start() { this.state = 'ready'; this.starts++; },
        stop() { this.state = 'stopped'; this.stops++; },
        status() { return this.state; },
        frame() { return this.packet; }
    };
}

function packet(sequence = 1, rate = 48000) {
    const bytes = Buffer.alloc(8192);
    bytes.writeInt16LE(-32768, 0);
    bytes.writeInt16LE(32767, 2);
    return `${sequence}:${rate}:${bytes.toString('base64')}`;
}

test('pitch detection covers both hands at every fallback sample rate', () => {
    const app = loadGame();
    for (const sampleRate of [16000, 22050, 32000, 44100, 48000]) {
        for (const midi of [36, 48, 60, 69, 84]) {
            const frequency = 440 * 2 ** ((midi - 69) / 12);
            app.context.input = Float32Array.from({length: 4096}, (_, i) =>
                0.2 * Math.sin(2 * Math.PI * frequency * i / sampleRate));
            const result = app.run(`detectPitch(input, ${sampleRate})`);
            assert.ok(Math.abs(1200 * Math.log2(result.frequency / frequency)) < 8,
                `MIDI ${midi} at ${sampleRate} Hz`);
        }
    }
    app.context.input = new Float32Array(4096).fill(0.1);
    assert.equal(app.run('detectPitch(input, 48000).frequency'), null);
});

test('native frames decode signed PCM and ignore duplicate or out-of-order packets', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    bridge.packet = packet();
    const frame = app.run('nativeMicrophone.read(110)');
    assert.equal(frame.sampleRate, 48000);
    assert.equal(frame.samples[0], -1);
    assert.equal(frame.samples[1], 32767 / 32768);
    assert.equal(app.run('nativeMicrophone.read(120)'), null);
    bridge.packet = packet(2);
    assert.ok(app.run('nativeMicrophone.read(10000)'));
    bridge.packet = packet(1);
    assert.equal(app.run('nativeMicrophone.read(10020)'), null);
    assert.throws(() => app.run('nativeMicrophone.read(14001)'), /stopped sending audio/);
    app.run('closeMic()');
});

test('invalid native packets fail with a retry message', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    for (const invalid of ['bad', '1:0:AAAA', '1:48000:!invalid', '1:48000:AAAA']) {
        bridge.packet = invalid;
        assert.throws(() => app.run('nativeMicrophone.read(110)'), /audio data/);
    }
    app.run('closeMic()');
});

test('missing native bridge returns to Play and test keys still work', async () => {
    const app = loadGame();
    await app.run('startMic()');
    assert.equal(app.run('mic'), false);
    assert.equal(app.element('start').disabled, false);
    assert.match(app.element('homeStatus').textContent, /Android app/);
    app.element('demo').onclick();
    assert.equal(app.run('game && !mic && !paused'), true);
    assert.equal(app.element('keyDetails').hidden, false);
});

test('permission denial and interrupted capture release the microphone', async () => {
    const bridge = fakeBridge();
    bridge.start = function () { this.state = 'Permission denied'; };
    const app = loadGame(bridge);
    await app.run('startMic()');
    assert.equal(app.element('start').disabled, false);
    assert.match(app.element('homeStatus').textContent, /Permission denied/);
    bridge.start = function () { this.state = 'ready'; };
    await app.run('startMic()');
    bridge.state = 'Android silenced the microphone';
    app.run('analyze(200)');
    assert.equal(app.run('game || mic || starting'), false);
    assert.equal(app.element('home').hidden, false);
    assert.match(app.element('homeStatus').textContent, /silenced/);
    assert.equal(bridge.state, 'stopped');
});

test('cancelling startup prevents late permission results from starting a game', async () => {
    const bridge = fakeBridge();
    bridge.start = function () { this.state = 'starting'; };
    const app = loadGame(bridge);
    const pending = app.run('startMic()');
    app.run('closeMic()');
    bridge.state = 'ready';
    await pending;
    assert.equal(app.run('game || mic || starting'), false);
    assert.equal(app.element('start').disabled, false);
});

test('backgrounding cancels microphone startup and stops active recording', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.document.hidden = true;
    app.events.visibilitychange();
    assert.equal(bridge.state, 'stopped');
    assert.equal(app.run('game || mic || starting'), false);
    assert.equal(app.element('home').hidden, false);
});

test('microphone timing compensation is applied before marking missed notes', () => {
    const app = loadGame();
    app.run(`
        game=true; mic=true; beat=1.4; lastTime=100;
        queue=[{m:60, clef:'treble', spell:spelling(60), at:1, result:null}];
        advanceTo(136);
    `);
    assert.equal(app.run('missed'), 0);
    app.run("play(60,136,'mic')");
    assert.equal(app.run('correct'), 1);
    assert.equal(app.run('wrong + missed'), 0);
});

test('test-key timing and wait-for-note mode keep their existing scoring', () => {
    const app = loadGame();
    app.run(`
        game=true; beat=1; lastTime=100;
        queue=[{m:60, clef:'treble', spell:spelling(60), at:1, result:null}];
        play(60,100);
    `);
    assert.equal(app.run('correct'), 1);
    app.element('mode').value = 'wait';
    app.run(`
        beat=2; lastTime=100;
        queue=[{m:62, clef:'treble', spell:spelling(62), at:2, result:null}];
        play(60,100); play(62,100);
    `);
    assert.equal(app.run('wrong'), 1);
    assert.equal(app.run('correct'), 2);
    assert.equal(app.run('missed'), 0);
});

test('Flashcards opens ordered right and left hand rows with names already visible', () => {
    const app = loadGame();
    app.element('openFlashcards').onclick();
    assert.equal(app.element('flashcardScreen').hidden, false);
    const hands = app.element('handCards').children;
    assert.deepEqual(hands.map(hand => hand.dataset.hand), ['treble', 'bass']);
    assert.equal(hands[0].children[0].children[0].textContent, 'Right hand');
    assert.equal(hands[1].children[0].children[0].textContent, 'Left hand');
    assert.deepEqual(hands[0].children[1].children.map(button => Number(button.dataset.midi)), [60, 62, 64, 65, 67]);
    assert.deepEqual(hands[1].children[1].children.map(button => Number(button.dataset.midi)), [48, 50, 52, 53, 55]);
    for (const [index, letter] of ['C', 'D', 'E', 'F', 'G'].entries()) {
        assert.match(hands[0].children[1].children[index].innerHTML, new RegExp(`<strong>${letter}</strong>`));
        assert.match(hands[1].children[1].children[index].innerHTML, new RegExp(`<strong>${letter}</strong>`));
    }
    assert.match(hands[0].children[1].children[0].innerHTML, /C3/);
    assert.match(hands[1].children[1].children[0].innerHTML, /C2/);
    assert.equal(app.run('game || mic || starting'), false);
    app.run('tick(600000)');
    assert.equal(app.element('handCards').children, hands);
    for (const hand of hands) {
        assert.equal([...hand.children[3].innerHTML.matchAll(/data-active="true"/g)].length, 5);
    }
});

test('starting C choices update only that hand and match the actual practice notes', () => {
    const app = loadGame();
    app.element('openFlashcards').onclick();
    const rightSelect = app.element('rightStartingC');
    assert.equal(rightSelect.value, '60');
    rightSelect.value = '72';
    rightSelect.onchange();
    const hands = app.element('handCards').children;
    assert.match(hands[0].children[1].children[0].innerHTML, /C4/);
    assert.match(hands[1].children[1].children[0].innerHTML, /C2/);
    assert.equal(app.run("nameOf(poolFor('treble','beginner','natural')[0])"), 'C4');
    assert.equal(app.run("nameOf(poolFor('bass','beginner','natural')[0])"), 'C2');
    app.element('flashOverviewBack').onclick();
    app.element('demo').onclick();
    assert.equal(app.run('queue.every(note=>[72,74,76,77,79].includes(note.m))'), true);
});

test('staff reference names all five lines and four spaces in both clefs correctly', () => {
    const app = loadGame();
    const lines = {treble: [64, 67, 71, 74, 77], bass: [43, 47, 50, 53, 57]};
    const spaces = {treble: [65, 69, 72, 76], bass: [45, 48, 52, 55]};
    for (const clef of ['treble', 'bass']) {
        lines[clef].forEach((m, i) => {
            assert.equal(app.run(`studyNoteInfo({m:${m},clef:'${clef}',spell:spelling(${m})}).position`), i * 2);
        });
        spaces[clef].forEach((m, i) => {
            assert.equal(app.run(`studyNoteInfo({m:${m},clef:'${clef}',spell:spelling(${m})}).position`), i * 2 + 1);
        });
    }
    assert.match(app.run("studyNoteInfo({m:60,clef:'treble',spell:spelling(60)}).location"), /ledger line below/);
    assert.match(app.run("studyNoteInfo({m:60,clef:'bass',spell:spelling(60)}).location"), /ledger line above/);
    assert.equal(app.run("studyNoteInfo({m:60,clef:'treble',spell:spelling(60)}).spoken"), 'Middle C · octave 3');
});

test('every supported piano note highlights exactly its own key', () => {
    const app = loadGame();
    for (let midi = 36; midi <= 84; midi++) {
        const svg = app.run(`studyKeyboard(${midi})`);
        assert.equal([...svg.matchAll(/data-active="true"/g)].length, 1);
        assert.match(svg, new RegExp(`data-midi="${midi}" data-active="true"`));
    }
    const sharp = app.run("studyNoteInfo({m:61,clef:'treble',spell:spelling(61)})");
    const flat = app.run("studyNoteInfo({m:61,clef:'treble',spell:spelling(61,true)})");
    assert.equal(sharp.label, 'C♯3');
    assert.equal(flat.label, 'D♭3');
    assert.notEqual(sharp.position, flat.position);
    assert.equal(sharp.keyHint, flat.keyHint);
    assert.match(sharp.keyHint, /black key between C and D/);
});

test('opening the note guide freezes practice and returns without changing notes or scores', () => {
    const app = loadGame();
    app.element('demo').onclick();
    app.run('beat=4.5; correct=3; wrong=2; missed=1; lastTime=100;');
    const before = app.run('JSON.stringify(queue)');
    app.run("NoteStudy.openGuide('gameScreen')");
    assert.equal(app.element('noteGuideScreen').hidden, false);
    assert.equal(app.run('paused'), true);
    app.run('advanceTo(600000)');
    assert.equal(app.run('beat'), 4.5);
    assert.equal(app.run('correct'), 3);
    assert.equal(app.run('wrong'), 2);
    assert.equal(app.run('missed'), 1);
    assert.equal(app.run('JSON.stringify(queue)'), before);
    app.element('guideBack').onclick();
    assert.equal(app.element('gameScreen').hidden, false);
    assert.equal(app.run('paused'), false);
    assert.equal(app.run('lastTime'), null);
});

test('guide filters include both clefs, sharps and flats without changing game settings', () => {
    const app = loadGame();
    app.element('openNoteGuide').onclick();
    const studyHands = app.document.querySelectorAll('[data-study-hand]');
    studyHands.find(button => button.dataset.studyHand === 'bass').onclick();
    const bass = app.element('guideNotes').children;
    assert.equal(bass.length, 1);
    assert.match(bass[0].children[0].textContent, /Bass/);
    const bassCards = bass[0].children[1].children;
    assert.equal(bassCards.length, 5);
    assert.match(bassCards[0].innerHTML, /<strong>C2<\/strong>/);
    assert.match(bassCards.at(-1).innerHTML, /<strong>G2<\/strong>/);
    studyHands.find(button => button.dataset.studyHand === 'both').onclick();
    assert.equal(app.element('guideNotes').children.length, 2);
    const accidentalToggle = app.document.querySelectorAll('[data-study-acc]')[0];
    accidentalToggle.checked = true;
    accidentalToggle.onchange();
    const trebleCards = app.element('guideNotes').children[0].children[1].children;
    const labels = trebleCards.map(card => card.innerHTML).join('');
    assert.match(labels, /<strong>C♯3<\/strong>/);
    assert.match(labels, /<strong>D♭3<\/strong>/);
    assert.equal(app.run('hand'), 'treble');
    assert.equal(app.element('acc').value, 'natural');
});

test('tapping a hand note opens its labeled detail and Back returns to both hand rows', () => {
    const app = loadGame();
    app.element('openFlashcards').onclick();
    app.element('handCards').children[0].children[1].children[0].onclick();
    assert.equal(app.element('noteCardScreen').hidden, false);
    assert.equal(app.element('flashName').textContent, 'C3');
    assert.equal(app.element('noteCardTitle').textContent, 'Right hand · C3');
    assert.equal(app.element('flashAnswer').hidden, false);
    assert.match(app.element('flashKeyboard').innerHTML, /data-midi="60" data-active="true"/);
    app.element('flashBack').onclick();
    assert.equal(app.element('flashcardScreen').hidden, false);
    assert.equal(app.element('handCards').children.length, 2);
    app.element('handCards').children[1].children[1].children[4].onclick();
    assert.equal(app.element('noteCardTitle').textContent, 'Left hand · G2');
    app.element('flashBack').onclick();
    app.element('flashOverviewBack').onclick();
    assert.equal(app.element('home').hidden, false);
    for (const id of ['flashcardScreen', 'noteCardScreen', 'noteGuideScreen', 'gameScreen', 'pauseScreen']) {
        assert.equal(app.element(id).hidden, true);
    }
});

test('low starting notes stay inside their staff image and away from their labels', () => {
    const app = loadGame();
    for (const clef of ['treble', 'bass']) {
        for (const m of [36, 48, 60, 72]) {
            const svg = app.run(`studyStaff({m:${m},clef:'${clef}',spell:spelling(${m})})`);
            const height = Number(svg.match(/viewBox="0 0 320 ([0-9.]+)"/)[1]);
            const y = Number(svg.match(/<ellipse[^>]+cy="([0-9.]+)"/)[1]);
            assert.ok(y >= 0 && y + 10 < height);
        }
    }
    app.element('demo').onclick();
    const svg = app.element('staff').innerHTML;
    const lowestHead = Math.max(...[...svg.matchAll(/<ellipse[^>]+cy="([0-9.]+)"/g)].map(match => Number(match[1])));
    const label = Number(svg.match(/<text[^>]+y="([0-9.]+)"/)[1]);
    assert.ok(label >= lowestHead + 28);
});

test('Settings note-name toggle labels each scrolling note and can hide them again', () => {
    const app = loadGame();
    app.element('demo').onclick();
    assert.equal(app.run('hinting'), true);
    assert.match(app.element('staff').innerHTML, /<text[^>]+>[A-G]3<\/text>/);
    app.element('hintToggle').checked = !app.element('hintToggle').checked;
    app.element('hintToggle').onchange();
    assert.equal(app.run('hinting'), false);
    assert.equal(app.element('hintToggle').checked, false);
    assert.doesNotMatch(app.element('staff').innerHTML, /<text/);
    app.element('hintToggle').checked = !app.element('hintToggle').checked;
    app.element('hintToggle').onchange();
    assert.equal(app.run('hinting'), true);
    assert.equal(app.element('hintToggle').checked, true);
});

test('flashcards cancel a pending microphone request and ignore its late answer', async () => {
    const bridge = fakeBridge();
    bridge.start = function () { this.state = 'starting'; };
    const app = loadGame(bridge);
    const request = app.run('startMic()');
    app.element('openFlashcards').onclick();
    bridge.state = 'ready';
    await request;
    assert.equal(app.element('flashcardScreen').hidden, false);
    assert.equal(app.run('game || mic || starting'), false);
});

function keyboardKey(svg, midi) {
    const start = svg.indexOf(`<g class="study-piano-key" data-key-midi="${midi}"`);
    assert.ok(start >= 0, `Key ${midi} is present`);
    const next = svg.indexOf('<g class="study-piano-key"', start + 1);
    return svg.slice(start, next < 0 ? svg.length : next);
}

test('middle C is C3 and its single ledger line crosses the notehead on the C key', () => {
    const app = loadGame();
    assert.equal(app.run('nameOf(60)'), 'C3');
    assert.equal(app.run('spelling(60).label'), 'C3');
    assert.equal(app.run("studyNoteInfo({m:60,clef:'treble',spell:spelling(60)}).position"), -2);
    const key = keyboardKey(app.run('studyKeyboard(60)'), 60);
    assert.match(key, /data-key-note="60" data-clef="treble"/);
    assert.equal([...key.matchAll(/data-ledger="below"/g)].length, 1);
    const ledgerY = Number(key.match(/<line data-ledger="below"[^>]+y1="([0-9.]+)"/)[1]);
    const headY = Number(key.match(/<ellipse[^>]+cy="([0-9.]+)"/)[1]);
    assert.equal(ledgerY, headY);
    assert.match(key, />C3<\/text>/);
});

test('every white and black piano key contains the matching written note in its own clef', () => {
    const app = loadGame();
    for (const clef of ['treble', 'bass']) {
        const svg = app.run(`studyKeyboard(60, nameOf(60), [60], '${clef}')`);
        for (let midi = 60; midi <= 72; midi++) {
            const key = keyboardKey(svg, midi);
            assert.match(key, new RegExp(`data-key-note="${midi}" data-clef="${clef}"`));
            assert.match(key, new RegExp(`<ellipse data-midi="${midi}"`));
        }
    }
});

test('changing the middle C label changes names without moving notes or changing practice pitch', () => {
    const app = loadGame();
    app.element('demo').onclick();
    const pitches = app.run('JSON.stringify(queue.map(note=>note.m))');
    const position = app.run('spelling(60).step');
    app.element('middleCLabel').value = '4';
    app.element('middleCLabel').onchange();
    assert.equal(app.run('nameOf(60)'), 'C4');
    assert.equal(app.run('spelling(60).label'), 'C4');
    assert.equal(app.run('spelling(60).step'), position);
    assert.equal(app.run('JSON.stringify(queue.map(note=>note.m))'), pitches);
    assert.equal(app.run("nameOf(poolFor('treble','beginner','natural')[0])"), 'C4');
    assert.equal(app.run('queue.every(note=>note.spell.label.endsWith("4"))'), true);
});

test('piano key tap and keyboard activation enlarge the exact note without adding microphone access', () => {
    const app = loadGame();
    app.element('openFlashcards').onclick();
    const rightKeyboard = app.element('handCards').children[0].children[3];
    const target = {closest: () => ({dataset: {keyMidi: '60'}})};
    rightKeyboard.onclick({type: 'click', target});
    assert.equal(app.element('noteCardTitle').textContent, 'Right hand · C3');
    assert.equal(app.element('flashWords').textContent, 'Middle C · octave 3');
    assert.equal(app.run('mic || starting'), false);
    app.element('flashBack').onclick();
    const leftKeyboard = app.element('handCards').children[1].children[3];
    leftKeyboard.onkeydown({type: 'keydown', key: 'Enter', target: {closest: () => ({dataset: {keyMidi: '48'}})}});
    assert.equal(app.element('noteCardTitle').textContent, 'Left hand · C2');
    assert.match(app.element('flashKeyboard').innerHTML, /data-key-note="48" data-clef="bass"/);
});

test('microphone middle C frequency identifies the same C3 used on the staff and keyboard', () => {
    const app = loadGame();
    app.context.input = Float32Array.from({length: 4096}, (_, i) =>
        0.2 * Math.sin(2 * Math.PI * 261.625565 * i / 48000));
    const detected = app.run('Math.round(69+12*Math.log2(detectPitch(input,48000).frequency/440))');
    assert.equal(detected, 60);
    assert.equal(app.run(`nameOf(${detected})`), 'C3');
    assert.equal(app.run("poolFor('treble','beginner','natural')[0]"), detected);
});

function quietPianoPacket(sequence, amplitude = 0.001, midi = 60, rate = 48000) {
    const bytes = Buffer.alloc(8192);
    const frequency = 440 * 2 ** ((midi - 69) / 12);
    for (let i = 0; i < 4096; i++) {
        const sample = amplitude * Math.sin(2 * Math.PI * frequency * i / rate);
        bytes.writeInt16LE(Math.round(sample * 32767), 2 * i);
    }
    return `${sequence}:${rate}:${bytes.toString('base64')}`;
}

function noiseGenerator(seed) {
    let state = seed >>> 0;
    return () => {
        state = (Math.imul(state, 1664525) + 1013904223) >>> 0;
        return state / 2147483648 - 1;
    };
}

test('high sensitivity recognizes quiet piano tones rejected by the previous loudness cutoff', () => {
    const app = loadGame();
    for (const rate of [16000, 22050, 32000, 44100, 48000]) {
        for (const midi of [48, 60, 67, 72]) {
            const frequency = 440 * 2 ** ((midi - 69) / 12);
            const noise = noiseGenerator(midi + rate);
            app.context.input = Float32Array.from({length: 4096}, (_, i) => {
                const phase = 2 * Math.PI * frequency * i / rate;
                return 0.02 + 0.00065 * Math.sin(phase) + 0.0004 * Math.sin(2 * phase)
                    + 0.0002 * Math.sin(3 * phase) + 0.0001 * noise();
            });
            const result = app.run(`detectPitch(input,${rate},microphoneThreshold('high'))`);
            assert.ok(result.rms < 0.004, 'Signal is quieter than the old cutoff');
            assert.ok(result.frequency, `Quiet MIDI ${midi} at ${rate} Hz is recognized`);
            assert.ok(Math.abs(1200 * Math.log2(result.frequency / frequency)) < 12);
        }
    }
});

test('very high sensitivity supports weaker notes while retaining a silence floor', () => {
    const app = loadGame();
    app.context.input = Float32Array.from({length: 4096}, (_, i) =>
        0.000018 * Math.sin(2 * Math.PI * 261.625565 * i / 48000));
    assert.equal(app.run("detectPitch(input,48000,microphoneThreshold('high')).frequency"), null);
    const result = app.run("detectPitch(input,48000,microphoneThreshold('max'))");
    assert.ok(Math.abs(result.frequency - 261.625565) < 1);
    app.context.input = new Float32Array(4096);
    assert.equal(app.run("detectPitch(input,48000,microphoneThreshold('max')).frequency"), null);
    app.context.input.fill(0.2);
    assert.equal(app.run("detectPitch(input,48000,microphoneThreshold('max')).frequency"), null);
});

test('sensitivity does not treat random background hiss as a piano note', () => {
    const app = loadGame();
    for (const rate of [16000, 44100, 48000]) {
        for (const seed of [1, 17, 137, 997]) {
            const noise = noiseGenerator(seed);
            app.context.input = Float32Array.from({length: 4096}, () => noise() * 0.001);
            assert.equal(app.run(`detectPitch(input,${rate},microphoneThreshold('max')).frequency`), null);
        }
    }
});

test('quiet signed PCM from the native bridge registers a correct piano note', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.element('mode').value = 'wait';
    app.run("queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null}];beat=1;lastTime=100;");
    bridge.packet = quietPianoPacket(1);
    app.run('analyze(200)');
    bridge.packet = quietPianoPacket(2);
    app.run('analyze(240)');
    assert.equal(app.run('correct'), 1);
    assert.equal(app.run('wrong + missed'), 0);
    assert.equal(app.element('status').textContent, 'Heard C3');
    assert.ok(Number.parseFloat(app.element('level').style.width) > 10);
    app.run('closeMic()');
});

test('default sensitivity scores faint 16-bit keyboard notes at every supported sample rate', async () => {
    for (const rate of [16000,22050,32000,44100,48000]) {
        for (const midi of [48,60,67]) {
            const bridge = fakeBridge();
            const app = loadGame(bridge);
            await app.run('startMic()');
            app.element('mode').value = 'wait';
            app.run(`queue=[{m:${midi},clef:'${midi<60?'bass':'treble'}',spell:spelling(${midi}),at:1,result:null}];beat=1;lastTime=100;`);
            bridge.packet = quietPianoPacket(1, 0.00012, midi, rate);
            app.run('analyze(200)');
            bridge.packet = quietPianoPacket(2, 0.00012, midi, rate);
            app.run('analyze(240)');
            assert.equal(app.run('correct'), 1, `Faint MIDI ${midi} at ${rate} Hz`);
            assert.equal(app.run('wrong+missed'), 0);
            app.run('closeMic()');
        }
    }
});

test('very high sensitivity recognizes keyboard tones close to the 16-bit input resolution', async () => {
    for (const rate of [16000,48000]) {
        for (const midi of [48,60,67]) {
            const bridge = fakeBridge();
            const app = loadGame(bridge);
            await app.run('startMic()');
            app.element('mode').value = 'wait';
            app.run(`setMicrophoneSensitivity('max');
                queue=[{m:${midi},clef:'${midi<60?'bass':'treble'}',spell:spelling(${midi}),at:1,result:null}];beat=1;lastTime=100;`);
            bridge.packet = quietPianoPacket(1, 0.000045, midi, rate);
            app.run('analyze(200)');
            bridge.packet = quietPianoPacket(2, 0.000045, midi, rate);
            app.run('analyze(240)');
            assert.equal(app.run('correct'), 1, `Very faint MIDI ${midi} at ${rate} Hz`);
            assert.equal(app.run('wrong+missed'), 0);
            app.run('closeMic()');
        }
    }
});

test('near-silent quantized hiss does not become a note at the highest sensitivity', () => {
    const app = loadGame();
    for (const rate of [16000,48000]) {
        for (const amplitude of [0.001,0.0001,0.00003]) {
            for (const seed of [1,17,137,997]) {
                const noise = noiseGenerator(seed);
                app.context.input = Float32Array.from({length:4096}, () =>
                    Math.round(noise()*amplitude*32767)/32768);
                assert.equal(app.run(`detectPitch(input,${rate},microphoneThreshold('max')).frequency`), null);
            }
        }
    }
});

test('faint quantized keyboard overtones and light hiss retain the fundamental pitch', () => {
    const app = loadGame();
    for (const rate of [16000,22050,32000,44100,48000]) {
        for (const midi of [48,60,67]) {
            const frequency = 440 * 2 ** ((midi-69)/12);
            const noise = noiseGenerator(rate+midi);
            app.context.input = Float32Array.from({length:4096}, (_, i) => {
                const phase = 2*Math.PI*frequency*i/rate;
                const sample = 0.00009*Math.sin(phase)+0.00005*Math.sin(2*phase)
                    +0.00002*Math.sin(3*phase)+0.00002*noise();
                return Math.round(sample*32767)/32768;
            });
            const detected = app.run(`detectPitch(input,${rate},microphoneThreshold('high'))`);
            assert.ok(detected.rms < .0002, 'The signal is below the former hard cutoff');
            assert.ok(detected.frequency, `Faint keyboard MIDI ${midi} at ${rate} Hz`);
            assert.ok(Math.abs(1200*Math.log2(detected.frequency/frequency)) < 20);
        }
    }
});

test('a quiet repeated note can register a fresh attack without reaching the former loud attack floor', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.element('mode').value = 'wait';
    app.run("queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null}];beat=1;lastTime=100;");
    bridge.packet = quietPianoPacket(1);
    app.run('analyze(200)');
    bridge.packet = quietPianoPacket(2);
    app.run('analyze(240)');
    assert.equal(app.run('correct'), 1);
    app.run("queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null}];beat=1;");
    bridge.packet = quietPianoPacket(3, 0.00035);
    app.run('analyze(300)');
    assert.equal(app.run('correct'), 1);
    bridge.packet = quietPianoPacket(4, 0.001);
    app.run('analyze(420)');
    assert.equal(app.run('correct'), 2);
    app.run('closeMic()');
});

test('Settings sensitivity updates recognition without resetting the recording session or score', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    const stops = bridge.stops;
    app.run('correct=7;');
    app.element('micSensitivity').value = 'max';
    app.element('micSensitivity').onchange();
    assert.equal(app.run('minimumMicRms()'), 0.00002);
    assert.equal(app.run('correct'), 7);
    assert.equal(app.run('mic'), true);
    assert.equal(bridge.stops, stops);
    app.element('micSensitivity').value = 'normal';
    app.element('micSensitivity').onchange();
    assert.equal(app.element('micSensitivity').value, 'normal');
    app.run('closeMic()');
});

test('changing sensitivity allows the same weak native audio to be recognized', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.element('mode').value = 'wait';
    app.run("queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null}];beat=1;lastTime=100;");
    app.run("setMicrophoneSensitivity('low')");
    bridge.packet = quietPianoPacket(1);
    app.run('analyze(200)');
    bridge.packet = quietPianoPacket(2);
    app.run('analyze(240)');
    assert.equal(app.run('correct'), 0);
    app.run("setMicrophoneSensitivity('high')");
    bridge.packet = quietPianoPacket(3);
    app.run('analyze(280)');
    bridge.packet = quietPianoPacket(4);
    app.run('analyze(320)');
    assert.equal(app.run('correct'), 1);
    app.run('closeMic()');
});

test('raising sensitivity while holding a note does not create another key press', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.element('mode').value = 'wait';
    app.run("queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null}];beat=1;lastTime=100;");
    bridge.packet = quietPianoPacket(1);
    app.run('analyze(200)');
    bridge.packet = quietPianoPacket(2);
    app.run('analyze(240)');
    assert.equal(app.run('correct'), 1);
    app.run("queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null}];beat=1;setMicrophoneSensitivity('max');");
    bridge.packet = quietPianoPacket(3);
    app.run('analyze(400)');
    bridge.packet = quietPianoPacket(4);
    app.run('analyze(440)');
    assert.equal(app.run('correct'), 1);
    assert.equal(app.run('wrong'), 0);
    app.run('closeMic()');
});

test('both hands shows a right-hand row above a separate left-hand row', () => {
    const app = loadGame();
    app.element('demo').onclick();
    app.document.querySelectorAll('[data-clef]').find(button => button.dataset.clef === 'both').onclick();
    assert.equal(app.run('hand'), 'both');
    assert.equal(app.element('leftPaper').hidden, false);
    assert.equal(app.element('handLabel').textContent, 'Right hand · Treble clef');
    assert.equal(app.element('leftHandLabel').textContent, 'Left hand · Bass clef');
    assert.match(app.element('staff').innerHTML, /id="notesClip-staff"/);
    assert.match(app.element('leftStaff').innerHTML, /id="notesClip-leftStaff"/);
    assert.equal(app.run("queue.every((note,index)=>note.clef===(index%2===0?'treble':'bass'))"), true);
    assert.ok(app.run("queue.some(note=>note.clef==='treble') && queue.some(note=>note.clef==='bass')"));
});

test('each practice row renders only its own hand and aligns the hit lines', () => {
    const app = loadGame();
    app.run("setPracticeHand('both');queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null},{m:48,clef:'bass',spell:spelling(48),at:2,result:null}];beat=0;draw();");
    const right = app.element('staff').innerHTML;
    const left = app.element('leftStaff').innerHTML;
    assert.match(right, />C3<\/text>/);
    assert.doesNotMatch(right, />C2<\/text>/);
    assert.match(left, />C2<\/text>/);
    assert.doesNotMatch(left, />C3<\/text>/);
    const lineX = svg => Number(svg.match(/<line x1="([0-9.]+)" x2="[0-9.]+" y1="5"/)[1]);
    assert.equal(lineX(right), lineX(left));
    assert.equal(app.element('staff').viewBox, app.element('leftStaff').viewBox);
});

test('switching between right, left and both keeps the score and updates settings', () => {
    const app = loadGame();
    app.element('demo').onclick();
    app.run('correct=8;wrong=2;');
    app.run("setPracticeHand('both')");
    assert.equal(app.element('leftPaper').hidden, false);
    app.run("setPracticeHand('bass')");
    assert.equal(app.element('leftPaper').hidden, true);
    assert.equal(app.element('handLabel').textContent, 'Left hand · Bass clef');
    assert.equal(app.run('hand'), 'bass');
    assert.equal(app.run("queue.every(note=>note.clef==='bass')"), true);
    assert.equal(app.document.querySelectorAll('[data-clef]').find(button=>button.dataset.clef==='bass')['aria-pressed'], 'true');
    app.run("setPracticeHand('treble')");
    assert.equal(app.element('leftPaper').hidden, true);
    assert.equal(app.element('handLabel').textContent, 'Right hand · Treble clef');
    assert.equal(app.run('correct'), 8);
    assert.equal(app.run('wrong'), 2);
});

test('both hand rows score their microphone notes in order without restarting audio', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    const stops = bridge.stops;
    app.run("setPracticeHand('both')");
    app.element('mode').value = 'wait';
    app.run("queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null},{m:48,clef:'bass',spell:spelling(48),at:2,result:null}];beat=1;lastTime=100;");
    bridge.packet = quietPianoPacket(1, 0.001, 60);
    app.run('analyze(200)');
    bridge.packet = quietPianoPacket(2, 0.001, 60);
    app.run('analyze(240)');
    assert.equal(app.run('correct'), 1);
    assert.match(app.element('hintText').textContent, /Left: C2/);
    app.run('beat=2;');
    bridge.packet = quietPianoPacket(3, 0.001, 48);
    app.run('analyze(1100)');
    bridge.packet = quietPianoPacket(4, 0.001, 48);
    app.run('analyze(1140)');
    assert.equal(app.run('correct'), 2);
    assert.equal(app.run('wrong + missed'), 0);
    assert.equal(bridge.stops, stops);
    assert.equal(app.run('mic'), true);
    app.run('closeMic()');
});

test('live speed changes sync with settings and preserve both hand notes, scores and audio', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.run("setPracticeHand('both');correct=7;wrong=2;missed=1;streak=3;advanceTo(100);pianoInput.tracker.sounding=60;pianoInput.tracker.candidate=60;pianoInput.tracker.count=2;");
    const notes = app.run('queue.slice()');
    const timeline = app.run('JSON.stringify(queue)');
    const stops = bridge.stops;
    app.element('bpm').value = '180';
    app.element('bpm').oninput();
    assert.equal(app.run('bpm()'), 180);
    assert.equal(app.element('bpm').value, '180');
    assert.equal(app.element('bpmOut').textContent, '180 BPM');
    assert.equal(app.run('JSON.stringify(queue)'), timeline);
    assert.ok(app.run('queue').every((note, index) => note === notes[index]));
    assert.equal(app.run('beat'), 0);
    assert.equal(app.run('JSON.stringify([correct,wrong,missed,streak])'), '[7,2,1,3]');
    assert.equal(app.run('hand'), 'both');
    assert.equal(app.element('leftPaper').hidden, false);
    assert.equal(app.run('game && mic && !paused'), true);
    assert.equal(app.run('pianoInput.tracker.sounding===60 && pianoInput.tracker.candidate===60 && pianoInput.tracker.count===2'), true);
    assert.equal(bridge.stops, stops);
    app.run('closeMic()');
});

test('tempo changes account for elapsed time at the old speed before using the new speed', () => {
    const app = loadGame();
    app.element('demo').onclick();
    app.run('advanceTo(100);setPracticeTempo(150,200);');
    assert.equal(app.run('beat'), 0.125);
    app.run('advanceTo(300)');
    assert.equal(app.run('beat'), 0.375);
    app.context.performance.now = () => 400;
    app.element('bpm').value = '30';
    app.element('bpm').oninput();
    assert.equal(app.element('bpm').value, '30');
    assert.equal(app.element('bpmOut').textContent, '30 BPM');
    assert.equal(app.run('beat'), 0.625);
    app.run('advanceTo(500)');
    assert.equal(app.run('beat'), 0.675);
});

test('Back to Home stops Traditional and Settings tempo applies to the next practice', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.element('gameHome').onclick();
    assert.equal(bridge.state, 'stopped');
    assert.equal(app.run('game || mic || starting'), false);
    assert.equal(app.element('home').hidden, false);
    app.element('openSettings').onclick();
    app.element('bpm').value = '120';
    app.element('bpm').oninput();
    app.element('practiceInput').value = 'touch';
    app.element('settingsBack').onclick();
    app.element('start').onclick();
    await app.element('chooseTraditional').onclick();
    assert.equal(app.run('bpm()'), 120);
    assert.equal(app.run('game && !mic'), true);
    assert.equal(bridge.starts, 1);
    app.run('advanceTo(100);advanceTo(200)');
    assert.equal(app.run('beat'), .2);
});

test('live speed changes preserve wait mode at the current note', () => {
    const app = loadGame();
    app.element('demo').onclick();
    app.element('mode').value = 'wait';
    app.run('beat=3;lastTime=100;setPracticeTempo(180,200);advanceTo(300);');
    assert.equal(app.run('beat'), 3);
    assert.equal(app.run('active().at'), 3);
    assert.equal(app.run('wrong+missed'), 0);
    app.run('play(active().m,300);');
    assert.equal(app.run('correct'), 1);
});

test('the wider window accepts early and late notes at slow, normal and fast speeds', () => {
    for (const [tempo, density, milliseconds] of [[30,1,500],[75,1,500],[75,2,260],[180,1,230],[180,2,110]]) {
        for (const source of ['test', 'mic']) {
            for (const direction of [-1, 1]) {
                const app = loadGame();
                app.element('density').value = String(density);
                app.run(`setPracticeTempo(${tempo});game=true;mic=${source === 'mic'};lastTime=100;nextBeat=100;
                    queue=[{m:60,clef:'treble',spell:spelling(60),at:4,result:null}];
                    beat=4+${direction * milliseconds}*bpm()/60000+inputDelayBeats();play(60,100,'${source}');`);
                assert.equal(app.run('correct'), 1, `${tempo} BPM, density ${density}, ${source}, ${direction * milliseconds} ms`);
                assert.equal(app.run('wrong+missed'), 0);
            }
        }
    }
});

test('notes outside the wider window still fail and a missed note cannot score later', () => {
    for (const [tempo, density, milliseconds] of [[30,1,610],[75,1,610],[180,2,150]]) {
        for (const direction of [-1, 1]) {
            const app = loadGame();
            app.element('density').value = String(density);
            app.run(`setPracticeTempo(${tempo});game=true;mic=true;lastTime=100;nextBeat=100;
                queue=[{m:60,clef:'treble',spell:spelling(60),at:4,result:null}];
                beat=4+${direction * milliseconds}*bpm()/60000+inputDelayBeats();play(60,100,'mic');`);
            assert.equal(app.run('correct'), 0);
            assert.equal(app.run('wrong'), 1);
            assert.equal(app.run('missed'), 0, 'The confirmation grace must not extend the scoring window');
            if (direction > 0) app.run('beat+=bpm()/60000*60;advanceTo(100);');
            assert.equal(app.run('missed'), direction > 0 ? 1 : 0);
            app.run("play(60,100,'mic')");
            assert.equal(app.run('correct'), 0);
            assert.equal(app.run('missed'), direction > 0 ? 1 : 0);
        }
    }
});

test('a note stays eligible until the compensated late deadline and is missed only once', () => {
    const app = loadGame();
    app.run(`game=true;mic=true;lastTime=100;nextBeat=100;
        queue=[{m:60,clef:'treble',spell:spelling(60),at:4,result:null}];
        beat=4+0.74+inputDelayBeats();advanceTo(100);`);
    assert.equal(app.run('missed'), 0);
    app.run('beat=4+0.8+inputDelayBeats();advanceTo(100);');
    assert.equal(app.run('missed'), 0, 'Two-frame confirmation has a 50 ms grace period');
    app.run('beat=4+0.82+inputDelayBeats();advanceTo(100);advanceTo(100);');
    assert.equal(app.run('missed'), 1);
});

test('overlapping windows match the played pitch even when the other hand is closer', () => {
    const app = loadGame();
    app.run(`setPracticeHand('both');game=true;beat=3.6;lastTime=100;nextBeat=100;
        queue=[{m:60,clef:'treble',spell:spelling(60),at:3,result:null},
               {m:48,clef:'bass',spell:spelling(48),at:4,result:null}];play(60,100);`);
    assert.equal(app.run('correct'), 1);
    assert.equal(app.run('wrong+missed'), 0);
    assert.equal(app.run('queue[0].result'), 'correct');
    assert.equal(app.run('queue[1].result'), null);
    app.run('play(48,100);');
    assert.equal(app.run('correct'), 2);
    assert.equal(app.run('wrong+missed'), 0);
});

test('a wrong pitch counts as an input error and leaves the note available to play', () => {
    const app = loadGame();
    app.run(`game=true;beat=4;lastTime=100;nextBeat=100;
        queue=[{m:60,clef:'treble',spell:spelling(60),at:4,result:null}];play(62,100);`);
    assert.equal(app.run('correct'), 0);
    assert.equal(app.run('wrong'), 1);
    assert.equal(app.run('queue[0].result'), null);
    app.run('play(60,100);');
    assert.equal(app.run('correct'), 1);
    assert.equal(app.run('wrong'), 1);
    assert.equal(app.run('missed'), 0);
    assert.equal(app.run('queue[0].result'), 'correct');
});

test('pressing C again leaves the next D available, including overlapping windows in either hand', () => {
    for (const [tempo, density] of [[30,1],[75,1],[75,2],[180,2]]) {
        for (const clef of ['treble','bass']) {
            for (const source of ['test','mic']) {
                const app = loadGame();
                const c = clef === 'treble' ? 60 : 48;
                app.element('density').value = String(density);
                app.run(`setPracticeTempo(${tempo});game=true;mic=${source === 'mic'};lastTime=100;nextBeat=100;
                    queue=[{m:${c},clef:'${clef}',spell:spelling(${c}),at:4,result:null},
                           {m:${c+2},clef:'${clef}',spell:spelling(${c+2}),at:4+step(),result:null}];
                    beat=4+inputDelayBeats();play(${c},100,'${source}');`);
                assert.equal(app.run('correct'), 1);
                assert.equal(app.run('queue[1].result'), null);
                app.run(`beat=4+step()*0.8+inputDelayBeats();play(${c},100,'${source}');`);
                assert.equal(app.run('wrong'), 1);
                assert.equal(app.run('queue[1].result'), null);
                app.run(`beat=4+step()+inputDelayBeats();play(${c+2},100,'${source}');`);
                assert.equal(app.run('correct'), 2);
                assert.equal(app.run('missed'), 0);
            }
        }
    }
});

test('an early C cannot consume a different due note or its own future note', () => {
    const app = loadGame();
    app.run(`setPracticeHand('both');game=true;beat=4;lastTime=100;nextBeat=100;
        queue=[{m:48,clef:'bass',spell:spelling(48),at:4,result:null},
               {m:60,clef:'treble',spell:spelling(60),at:5,result:null}];play(60,100);`);
    assert.equal(app.run('correct'), 0);
    assert.equal(app.run('wrong'), 1);
    assert.equal(app.run('queue.every(n=>n.result===null)'), true);
    app.run('play(48,100);beat=5;play(60,100);');
    assert.equal(app.run('correct'), 2);
    assert.equal(app.run('missed'), 0);
});

test('a wrong input leaves overlapping notes to miss once at their own deadlines', () => {
    const app = loadGame();
    app.run(`game=true;beat=4.5;lastTime=100;nextBeat=100;
        queue=[{m:60,clef:'treble',spell:spelling(60),at:4,result:null},
               {m:62,clef:'treble',spell:spelling(62),at:5,result:null}];play(64,100);`);
    assert.equal(app.run('queue.every(n=>n.result===null)'), true);
    app.run('beat=4+windowBeats()+0.01;advanceTo(100);advanceTo(100);');
    assert.equal(app.run('missed'), 1);
    assert.equal(app.run('queue[1].result'), null);
    app.run('beat=5+windowBeats()+0.01;advanceTo(100);advanceTo(100);');
    assert.equal(app.run('missed'), 2);
    assert.equal(app.run('wrong'), 1);
});

test('a held microphone C growing louder is not another press on an upcoming D', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.run(`beat=4;lastTime=200;nextBeat=100;
        queue=[{m:60,clef:'treble',spell:spelling(60),at:4,result:null},
               {m:62,clef:'treble',spell:spelling(62),at:4.5,result:null}];`);
    for (const [sequence,time,amplitude] of [[1,200,0.001],[2,240,0.001],[3,360,0.002],[4,400,0.002]]) {
        bridge.packet = quietPianoPacket(sequence, amplitude);
        app.run(`advanceTo(${time});analyze(${time});`);
    }
    assert.equal(app.run('correct'), 1);
    assert.equal(app.run('wrong+missed'), 0);
    assert.equal(app.run('queue[1].result'), null);
    bridge.packet = quietPianoPacket(5, 0.002, 62);
    app.run('advanceTo(440);analyze(440);');
    bridge.packet = quietPianoPacket(6, 0.002, 62);
    app.run('advanceTo(480);analyze(480);');
    assert.equal(app.run('correct'), 2);
    assert.equal(app.run('wrong+missed'), 0);
    app.run('closeMic()');
});

test('notes near both edges of the drawn green area remain visible and score in either hand', () => {
    for (const width of [300,400,1028]) {
        for (const [tempo,density] of [[30,1],[75,1],[180,2]]) {
            for (const source of ['test','mic']) {
                for (const clef of ['treble','bass']) {
                    for (const direction of [-1,1]) {
                        const app = loadGame();
                        app.element('paper').clientWidth = width;
                        app.element('leftPaper').clientWidth = width;
                        app.element('density').value = String(density);
                        const pitch = clef === 'treble' ? 60 : 48;
                        app.run(`setPracticeHand('both');setPracticeTempo(${tempo});game=true;mic=${source === 'mic'};
                            lastTime=100;nextBeat=100;queue=[{m:${pitch},clef:'${clef}',spell:spelling(${pitch}),at:4,result:null}];
                            beat=4+${direction}*windowBeats()*0.99+inputDelayBeats();draw();`);
                        const svg = app.element(clef === 'treble' ? 'staff' : 'leftStaff').innerHTML;
                        const zone = svg.match(/data-hit-zone="true" x="([\d.]+)" y="5" width="([\d.]+)"/);
                        const clip = svg.match(/<clipPath[^>]+><rect x="([\d.]+)"/);
                        const note = svg.match(/<ellipse cx="([\d.]+)"/);
                        assert.ok(zone && clip && note, 'An eligible note must be drawn');
                        const x = Number(note[1]), start = Number(zone[1]), end = start + Number(zone[2]);
                        assert.ok(x >= start && x <= end, 'The note must be inside the green area');
                        assert.ok(x - 8 >= Number(clip[1]), 'The eligible notehead must not be clipped');
                        assert.ok(start > 55 && end < width, 'The hit area must leave room for the clef and stay on the staff');
                        app.run(`play(${pitch},100,'${source}');`);
                        assert.equal(app.run('correct'), 1);
                        assert.equal(app.run('wrong+missed'), 0);
                    }
                }
            }
        }
    }
});

test('Play offers Traditional and Modern before requesting microphone access', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    app.element('start').onclick();
    assert.equal(app.element('modeChooser').hidden, false);
    assert.equal(app.element('home').hidden, true);
    assert.equal(bridge.starts, 0);
    assert.equal(app.run('game || mic || starting'), false);
    app.element('modeBack').onclick();
    assert.equal(app.element('home').hidden, false);
    assert.equal(app.element('modeChooser').hidden, true);
    app.element('start').onclick();
    await app.element('chooseTraditional').onclick();
    assert.equal(app.run('game && mic && !paused'), true);
    assert.equal(app.element('gameScreen').hidden, false);
    assert.equal(app.element('modeChooser').hidden, true);
    assert.equal(app.element('modernScreen').hidden, true);
    assert.equal(bridge.starts, 1);
    app.run('closeMic()');
});

test('Modern and Traditional read the same settings when switching modes', async () => {
    const app = loadGame(fakeBridge());
    app.run('correct=9;wrong=3;missed=2;streak=4;');
    app.element('openSettings').onclick();
    app.element('bpm').value = '150';
    app.element('bpm').oninput();
    app.run("setPracticeHand('both');");
    app.element('density').value = '2';
    app.element('settingsBack').onclick();
    app.element('start').onclick();
    await app.element('chooseModern').onclick();
    assert.equal(app.element('modernScreen').hidden, false);
    assert.equal(app.element('modeChooser').hidden, true);
    assert.equal(app.element('gameScreen').hidden, true);
    assert.match(app.element('modernPiano').innerHTML, /data-modern-key="60"/);
    assert.match(app.element('modernFallingBars').innerHTML, /data-hand="treble"/);
    assert.match(app.element('modernFallingBars').innerHTML, /data-hand="bass"/);
    assert.equal(app.element('bpmOut').textContent, '150 BPM');
    assert.equal(app.run("hand==='both' && bpm()===150"),true);
    app.element('modernHome').onclick();
    assert.equal(app.element('home').hidden, false);
    await app.element('chooseModern').onclick();
    assert.equal(app.run('hand'), 'both');
    assert.equal(app.element('bpm').value, '150');
    app.element('modernHome').onclick();
    app.element('start').onclick();
    await app.element('chooseTraditional').onclick();
    assert.equal(app.run("hand==='both' && bpm()===150 && step()===.5"),true);
    assert.equal(app.run('queue[0].at'),1.5);
    assert.ok(app.run("queue.some(n=>n.clef==='bass') && queue.some(n=>n.clef==='treble')"));
    app.element('gameHome').onclick();
});

test('Modern can switch back to Traditional without leaving a second microphone session', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    app.element('start').onclick();
    await app.element('chooseModern').onclick();
    assert.equal(bridge.state, 'ready');
    app.element('modernHome').onclick();
    assert.equal(bridge.state, 'stopped');
    assert.equal(app.element('modernScreen').hidden, true);
    assert.equal(app.element('home').hidden, false);
    app.element('start').onclick();
    await app.element('chooseTraditional').onclick();
    assert.equal(bridge.starts, 2);
    assert.equal(app.run('game && mic'), true);
    assert.equal(app.element('modernScreen').hidden, true);
    assert.equal(app.element('gameScreen').hidden, false);
    app.run('closeMic()');
});

test('Modern repeatedly generates and retires notes without a song length or growing queue', () => {
    const app = loadGame();
    const session = app.run("new ModernSession({tempo:180,density:2,hand:'both'})");
    let maximum = 0;
    for (let i=0; i<30000; i++) {
        session.advance(i*100);
        maximum = Math.max(maximum, session.queue.length);
    }
    assert.ok(session.score.missed > 15000);
    assert.ok(maximum < 32, 'The endless stream must keep a bounded queue');
    assert.ok(session.nextBeat > session.beat);
    assert.ok(session.queue.some(note => note.result === null));
});

test('Modern matches exact pitches in overlapping windows and never consumes a different note', () => {
    const app = loadGame();
    const session = app.run("new ModernSession({hand:'both',input:'touch'})");
    session.queue = [{m:60,clef:'treble',at:3,result:null},{m:48,clef:'bass',at:4,result:null}];
    session.nextBeat = 100;
    session.beat = 3.6;
    session.lastTime = 100;
    assert.equal(session.press(60,100).kind, 'correct');
    assert.equal(session.queue[1].result, null);
    assert.equal(session.press(60,100).kind, 'wrong');
    assert.equal(session.queue[1].result, null);
    assert.equal(session.press(48,100).kind, 'correct');
    assert.equal(session.score.correct, 2);
    assert.equal(session.score.wrong, 1);
    assert.equal(session.score.missed, 0);
});

test('Modern early and late edges accept both hands with microphone compensation at every tempo', () => {
    const app = loadGame();
    for (const tempo of [30,75,180]) {
        for (const density of [1,2]) {
            for (const midi of [48,60]) {
                for (const direction of [-1,1]) {
                    const session = app.run(`new ModernSession({tempo:${tempo},density:${density},hand:'both'})`);
                    session.queue = [{m:midi,clef:midi===48?'bass':'treble',at:4,result:null}];
                    session.nextBeat = 100;
                    session.lastTime = 100;
                    session.beat = 4+session.delay+direction*session.window*.99;
                    assert.equal(session.press(midi,100,'microphone').kind, 'correct');
                    assert.equal(session.score.missed+session.score.wrong, 0);
                }
            }
        }
    }
});

test('Modern timed mode keeps scrolling and records misses', () => {
    const app = loadGame();
    const session = app.run("new ModernSession({mode:'timed'})");
    const target = session.activeNote();
    for (let time=100; time<10000; time+=100) session.advance(time);
    assert.ok(session.beat > target.at+1);
    assert.ok(session.score.missed > 0);
    assert.equal(target.result, 'missed');
});

test('Modern bars keep moving below the line instead of pinning their lower edge', async () => {
    const app = loadGame();
    app.run('Math.random=()=>0;');
    await app.run("ModernPractice.start('touch')");
    for (let time=100; time<=2500; time+=100) app.frame(time);
    function bottom() {
        const markup=app.element('modernFallingBars').innerHTML;
        const rect=markup.match(/data-modern-note="60"[^>]*><rect[^>]* y="([\d.-]+)"[^>]* height="([\d.-]+)"/);
        assert.ok(rect, 'The first C must remain visible as it passes the line');
        return Number(rect[1])+Number(rect[2]);
    }
    const atLine=bottom();
    app.frame(2600);
    const belowLine=bottom();
    assert.ok(belowLine>atLine, 'The bar must continue down after reaching the line');
    app.frame(2700);
    assert.ok(bottom()>belowLine);
    app.run('ModernPractice.stop()');
});

test('Modern gives green for a bar still crossing the line after its old timing window', async () => {
    const app=loadGame();
    app.run("Math.random=()=>0;setPracticeTempo(180);$('density').value='2';");
    await app.run("ModernPractice.start('touch')");
    for (let time=100;time<=800;time+=100) app.frame(time);
    assert.equal(app.element('modernMissed').textContent, '0');
    app.element('modernPiano').onpointerdown({target:{closest:()=>({dataset:{modernKey:'60'}})}});
    assert.equal(app.element('modernCorrect').textContent, '1');
    assert.equal(app.element('modernWrong').textContent, '0');
    assert.match(app.element('modernPiano').innerHTML, /id="modernKeyFace60"[^>]*fill="#fffdf3"/);
    app.frame(900);
    assert.match(app.element('modernFallingBars').innerHTML, /data-modern-note="60"[^>]*data-result="correct"/);
    app.frame(1000);
    assert.match(app.element('modernFallingBars').innerHTML, /data-modern-note="60"[^>]*data-result="correct"/);
    const scored=app.element('modernFallingBars').innerHTML.match(/data-modern-note="60" data-note-at="1.5"[^>]*><rect[^>]* y="([\d.-]+)"/);
    assert.ok(scored, 'The green bar must stay visible below the line');
    const line=app.element('modernPiano').innerHTML.match(/id="modernHitLine"[^>]*y1="([\d.]+)"/);
    assert.ok(Number(scored[1])>Number(line[1]), 'The entire green bar must be able to pass below the line');
    for (let time=1100;time<=2200;time+=100) app.frame(time);
    assert.doesNotMatch(app.element('modernFallingBars').innerHTML, /data-note-at="1.5"/);
    app.run('ModernPractice.stop()');
});

test('every part of a Modern bar touching the line accepts the exact note across viewports and speeds', () => {
    const app=loadGame();
    for (const height of [120,180,253,360,640,915]) {
        for (const tempo of [30,75,180]) {
            for (const density of [1,2]) {
                for (const source of ['touch','microphone']) {
                    for (const midi of [48,60]) {
                        const model=app.run(`new ModernSession({tempo:${tempo},density:${density},input:'${source}'})`);
                        model.setViewport(height);
                        const {span,margin,hit}=model.fallLayout;
                        for (const offset of [-margin+.00001,0,span*.25,span*.5,span*.75,span,span+margin-.00001]) {
                            const note={m:midi,clef:midi===48?'bass':'treble',at:4,result:null};
                            model.queue=[note];model.nextBeat=100;model.lastTime=100;
                            model.beat=4+offset;
                            const bounds=model.barBounds(note);
                            assert.ok(bounds.bottom>=hit-2.001 && bounds.top<=hit+2.001);
                            assert.equal(model.lineTouches(note),true);
                            const missed=model.score.missed;
                            assert.equal(model.press(midi,100,source).kind,'correct',`${height}px ${tempo} BPM density ${density} ${source} offset ${offset}`);
                            assert.equal(model.score.missed,missed);
                        }
                    }
                }
            }
        }
    }
});

test('Modern marks a note missed once only after its full line-contact deadline has passed', () => {
    const app=loadGame();
    for (const input of ['touch','microphone']) {
        const model=app.run(`new ModernSession({tempo:180,density:2,input:'${input}'})`);
        model.setViewport(120);
        const note={m:60,clef:'treble',at:4,result:null};
        model.queue=[note];model.nextBeat=100;model.lastTime=100;
        model.beat=4+model.fallLayout.span;
        model.advance(100);
        assert.equal(note.result,null);
        assert.equal(model.score.missed,0);
        model.beat=4+model.lateWindow+model.delay+(input==='microphone' ? model.tempo/60000*50 : 0)+.00001;
        model.advance(100);model.advance(100);
        assert.equal(note.result,'missed');
        assert.equal(model.score.missed,1);
        assert.notEqual(model.press(60,100,input).kind,'correct');
        assert.equal(model.score.missed,1);
    }
});

test('Modern scores the matching bar crossing the line before an approaching copy of the same pitch', () => {
    const app=loadGame();
    const model=app.run("new ModernSession({tempo:180,density:2,input:'touch'})");
    model.queue=[{m:60,clef:'treble',at:3,result:null},{m:62,clef:'treble',at:3.5,result:null},{m:60,clef:'treble',at:4,result:null}];
    model.nextBeat=100;model.lastTime=100;model.beat=3.85;
    assert.equal(model.press(60,100).kind,'correct');
    assert.equal(model.queue[0].result,'correct');
    assert.equal(model.queue[1].result,null);
    assert.equal(model.queue[2].result,null);
});

test('Modern removes passed bars offscreen while keeping endless queues bounded on short and tall screens', () => {
    const app=loadGame();
    for (const height of [120,180,360,915]) {
        const model=app.run("new ModernSession({tempo:180,density:2,hand:'both'})");
        model.setViewport(height);
        let maximum=0;
        for (let step=0;step<10000;step++) {
            model.advance(step*100);
            maximum=Math.max(maximum,model.queue.length);
        }
        assert.ok(model.score.missed>5000);
        assert.ok(maximum<80);
        assert.ok(model.queue.every(note=>note.result===null || model.barBounds(note).top<=height+.001));
    }
});

test('Modern speed and pause preserve notes and account for elapsed time at the previous tempo', () => {
    const app = loadGame();
    const session = app.run('new ModernSession({tempo:75})');
    const queue = JSON.stringify(session.queue);
    session.advance(100);
    session.setTempo(150,200);
    assert.equal(session.beat, .125);
    session.advance(300);
    assert.equal(session.beat, .375);
    assert.equal(JSON.stringify(session.queue.slice(0,JSON.parse(queue).length)), queue);
    const pausedQueue = JSON.stringify(session.queue);
    session.paused = true;
    session.advance(100000);
    session.setTempo(30,100000);
    assert.equal(session.beat, .375);
    assert.equal(JSON.stringify(session.queue), pausedQueue);
    session.paused = false;
    session.advance(100000);
    session.advance(100100);
    assert.equal(session.beat, .425);
});

test('Modern keyboard geometry gives every natural and accidental a matching lane inside the board', () => {
    const app = loadGame();
    for (const hand of ['treble','bass','both']) {
        for (const range of ['beginner','staff','extended']) {
            for (const width of [280,400,1028]) {
                const session = app.run(`new ModernSession({hand:'${hand}',range:'${range}',accidentals:'all'})`);
                app.context.pitches = session.pitches();
                const layout = app.run(`modernKeyboardLayout(pitches,${width})`);
                for (const midi of session.pitches()) {
                    const key = layout.keys.find(key => key.m===midi);
                    assert.ok(key);
                    assert.ok(key.x>=0 && key.x+key.width<=layout.width+.001);
                    assert.equal(key.black, !app.run(`${midi}%12 in naturalSteps`));
                }
            }
        }
    }
});

test('Modern recognizes faint native keyboard input and ignores a held note growing louder', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    app.run('Math.random=()=>0;');
    await app.run('ModernPractice.start()');
    let sequence = 0;
    for (let time=100; time<=2500; time+=100) {
        bridge.packet = quietPianoPacket(++sequence,0);
        app.frame(time);
    }
    for (const [time,amplitude] of [[2540,.00012],[2580,.00012],[2700,.0003],[2740,.0003]]) {
        bridge.packet = quietPianoPacket(++sequence,amplitude,60);
        app.frame(time);
    }
    assert.equal(app.element('modernCorrect').textContent, '1');
    assert.equal(app.element('modernWrong').textContent, '0');
    assert.equal(app.element('modernMissed').textContent, '0');
    assert.equal(app.element('modernStatus').textContent, 'Heard C3');
    assert.equal(app.run('correct+wrong+missed'), 0);
    app.run('ModernPractice.stop()');
});

test('Modern backgrounding and Back to Home cancel late microphone results', async () => {
    for (const background of [false,true]) {
        const bridge = fakeBridge();
        bridge.start = function() { this.state='starting'; this.starts++; };
        const app = loadGame(bridge);
        const pending = app.run('ModernPractice.start()');
        if (background) {
            app.document.hidden = true;
            app.events.visibilitychange();
        } else app.element('modernHome').onclick();
        assert.equal(bridge.state, 'stopped');
        bridge.state = 'ready';
        await pending;
        assert.equal(app.element('home').hidden, false);
        assert.equal(app.element('modernScreen').hidden, true);
        assert.equal(app.run('ModernPractice.getSettings()'), null);
        assert.equal(app.run('game || mic || starting'), false);
        assert.ok(bridge.stops > 0);
    }
});

test('Modern microphone errors return home and touch input can be selected in Settings', async () => {
    const app = loadGame();
    await app.run('ModernPractice.start()');
    assert.equal(app.element('home').hidden, false);
    assert.equal(app.element('modernScreen').hidden, true);
    assert.match(app.element('homeStatus').textContent, /Android app/);
    app.element('openSettings').onclick();
    app.element('practiceInput').value = 'touch';
    app.element('settingsBack').onclick();
    app.element('start').onclick();
    await app.element('chooseModern').onclick();
    assert.equal(app.element('modernScreen').hidden, false);
    assert.equal(app.element('modernMicControls').style.visibility, 'hidden');
    const keyboard = app.element('modernPiano').innerHTML;
    app.frame(100);
    app.frame(200);
    assert.equal(app.element('modernPiano').innerHTML, keyboard, 'Animation must preserve touch-key nodes');
    app.element('modernHome').onclick();
    const bars = app.element('modernFallingBars').innerHTML;
    app.frame(100000);
    assert.equal(app.element('modernFallingBars').innerHTML, bars);
    assert.equal(app.element('home').hidden, false);
});

function keyboardRecording(notes, {rate = 48000, amplitude = .00007, harmonic = .35, hiss = .000025, length = 3.3} = {}) {
    const noise = noiseGenerator(271828 + rate);
    const pcm = new Int16Array(Math.ceil(length*rate));
    for (let i=0;i<pcm.length;i++) {
        const time=i/rate;
        let sample=hiss*noise();
        for (const note of notes) {
            const age=time-note.time;
            const duration=note.duration ?? .14;
            if (age<0 || age>duration+.2) continue;
            const envelope=(1-Math.exp(-age/.007))
                * (age>duration ? Math.exp(-(age-duration)/.035) : 1);
            const phase=2*Math.PI*440*2**((note.m-69)/12)*age;
            const spectrum=note.partials ? note.partials.reduce((sum,partial)=>
                sum+partial.level*Math.exp(-age/partial.decay)*Math.sin(partial.multiple*phase),0)
                : Math.exp(-age/1.1)*(Math.sin(phase)+harmonic*Math.sin(2*phase)+.15*Math.sin(3*phase));
            sample+=(note.amplitude ?? amplitude)*envelope*spectrum;
        }
        pcm[i]=Math.max(-32768,Math.min(32767,Math.round(sample*32767)));
    }
    return {
        samples(time) {
            const end=Math.round(time*rate);
            return Float32Array.from({length:4096},(_,i)=>(pcm[end-4096+i] || 0)/32768);
        },
        packet(sequence,time) {
            const end=Math.round(time*rate);
            const bytes=Buffer.alloc(8192);
            for(let i=0;i<4096;i++) bytes.writeInt16LE(pcm[end-4096+i] || 0,2*i);
            return `${sequence}:${rate}:${bytes.toString('base64')}`;
        }
    };
}

test('a stable note first heard just early is retried once it becomes eligible in either game', async () => {
    for (const modern of [false,true]) {
        const bridge=fakeBridge();
        const app=loadGame(bridge);
        if (modern) {
            app.run('Math.random=()=>0;');
            await app.run('ModernPractice.start()');
            for (let time=100;time<=1820;time+=40) app.frame(time);
        } else {
            await app.run('startMic()');
            app.run(`queue=[{m:60,clef:'treble',spell:spelling(60),at:4,result:null},
                {m:60,clef:'treble',spell:spelling(60),at:5,result:null}];
                nextBeat=100;beat=4-windowBeats()+inputDelayBeats()-.125;`);
            app.frame(100);
        }
        const begin=modern ? 1860 : 140;
        for (const [index,time] of [begin,begin+40].entries()) {
            bridge.packet=quietPianoPacket(index+1,.00012);
            app.frame(time);
        }
        const score=()=>modern ? Number(app.element('modernCorrect').textContent) : app.run('correct');
        const wrong=()=>modern ? Number(app.element('modernWrong').textContent) : app.run('wrong');
        assert.equal(score(),0,'The first confirmed event is outside the early edge');
        assert.equal(wrong(),0,'A brief pending onset is not an immediate error');
        const retryEnd=begin+(modern ? 120 : 80);
        for (let time=begin+80;time<=retryEnd;time+=40) {
            bridge.packet=quietPianoPacket(time,.00012);
            app.frame(time);
        }
        assert.equal(score(),1,`${modern ? 'Modern' : 'Traditional'} must retry when the window opens`);
        for (let time=retryEnd+40;time<=begin+2200;time+=40) {
            bridge.packet=quietPianoPacket(time,.00012);
            app.frame(time);
        }
        assert.equal(score(),1,'Holding the key cannot play the next copy of it');
        assert.equal(wrong(),0);
        app.run(modern ? 'ModernPractice.stop()' : 'closeMic()');
    }
});

test('expired early input and wrong pitches are rejected once and cannot turn into later green notes', () => {
    const app=loadGame();
    const input=app.run('new PianoMicrophoneInput()');
    const tone=Float32Array.from({length:4096},(_,i)=>.001*Math.sin(2*Math.PI*261.625565*i/48000));
    let correct=0,wrong=0;
    for (let time=100;time<=900;time+=40) {
        input.analyze(tone,48000,.00006,time,()=>{
            if(time<500)return false;
            correct++;return true;
        },()=>wrong++);
    }
    assert.equal(correct,0,'A held early note cannot wait indefinitely for a future target');
    assert.equal(wrong,1);
    input.reset();correct=wrong=0;
    const wrongTone=Float32Array.from({length:4096},(_,i)=>.001*Math.sin(2*Math.PI*293.664768*i/48000));
    for (let time=100;time<=900;time+=40) {
        input.analyze(wrongTone,48000,.00006,time,midi=>{
            if(midi!==60)return false;
            correct++;return true;
        },midi=>{assert.equal(midi,62);wrong++;});
    }
    assert.equal(correct,0);
    assert.equal(wrong,1);
});

test('two-frame microphone confirmation preserves a correct first detection at the late edge', () => {
    const app=loadGame();
    for (const modern of [false,true]) {
        if (modern) {
            const model=app.run("new ModernSession({input:'microphone'})");
            model.queue=[{m:60,clef:'treble',at:4,result:null}];
            model.nextBeat=100;model.lastTime=100;
            model.beat=4+model.lateWindow+model.delay+model.tempo/60000*15;
            assert.equal(model.press(60,100,'microphone',{scoreErrors:false,heardAt:60}).kind,'correct');
            assert.equal(model.score.missed+model.score.wrong,0);
        } else {
            app.run(`game=true;mic=true;lastTime=100;nextBeat=100;
                queue=[{m:60,clef:'treble',spell:spelling(60),at:4,result:null}];
                beat=4+windowBeats()+inputDelayBeats()+bpm()/60000*15;
                play(60,100,'mic',{scoreErrors:false,heardAt:60});`);
            assert.equal(app.run('correct'),1);
            assert.equal(app.run('wrong+missed'),0);
        }
    }
});

test('quiet short notes with real attacks, releases, overlapping tails and PCM quantization score in both modes at every recording rate', async () => {
    for (const modern of [false,true]) {
        for (const rate of [16000,22050,32000,44100,48000]) {
            const bridge=fakeBridge();
            const app=loadGame(bridge);
            app.run("setPracticeTempo(125);$('density').value='2';let randomIndex=0;Math.random=()=>[0,.3,.6,.9,.2,.8,.4,.7,.1,.99][randomIndex++%10];");
            let notes;
            if (modern) {
                notes=app.run("new ModernSession({tempo:125,density:2}).queue.slice(0,10).map(n=>({m:n.m,time:n.at*60/125}))");
                app.run('randomIndex=0;');
                app.element('bpm').value='125';
                app.element('density').value='2';
                await app.run('ModernPractice.start()');
            } else {
                notes=[60,62,64,65,67,60,62,64,65,67].map((m,i)=>({m,time:.72+i*.24}));
                await app.run('startMic()');
                app.context.streamNotes=notes;
                app.run("queue=streamNotes.map(n=>({m:n.m,clef:'treble',spell:spelling(n.m),at:n.time*125/60,result:null}));nextBeat=100;");
            }
            assert.ok(new Set(notes.map(n=>n.m)).size>=4);
            const recording=keyboardRecording(notes,{rate});
            for (let time=100;time<=3380;time+=20) {
                bridge.packet=recording.packet(time,(time-100)/1000);
                app.frame(time);
            }
            const score=modern ? ['modernCorrect','modernWrong','modernMissed'].map(id=>Number(app.element(id).textContent))
                : app.run('[correct,wrong,missed]');
            assert.deepEqual(Array.from(score),[10,0,0],`${modern ? 'Modern' : 'Traditional'} at ${rate} Hz`);
            app.run(modern ? 'ModernPractice.stop()' : 'closeMic()');
        }
    }
});

test('fading keyboard notes in hiss do not create phantom keys or octave errors', () => {
    const app=loadGame();
    for (const rate of [16000,48000]) {
        const notes=Array.from({length:18},(_,i)=>({m:[48,50,52,53,55,60,62,64,65,67,72,74,76,77,79,60,65,67][i],time:.3+i*.6,duration:.3}));
        const recording=keyboardRecording(notes,{rate,amplitude:.0002,harmonic:.6,hiss:.00015,length:11.2});
        const tracker=app.run('new PianoNoteTracker()');
        const events=[];
        for (let time=100;time<=11200;time+=40) {
            app.context.streamFrame=recording.samples(time/1000);
            const pitch=app.run(`detectPitch(streamFrame,${rate},microphoneThreshold('high'))`);
            const midi=tracker.accept(pitch,.00006,time);
            if (midi!==null) events.push(midi);
        }
        assert.deepEqual(events,notes.map(n=>n.m),`${rate} Hz must produce one exact key per attack`);
    }
});

test('quiet repeated attacks and strong keyboard overtones retain the exact fundamental in streaming audio', () => {
    const app=loadGame();
    for (const rate of [16000,22050,32000,44100,48000]) {
        for (const harmonic of [.35,3]) {
            const notes=[60,60,62,62,64,64,65,65,67,67].map((m,i)=>({m,time:.3+i*.4}));
            const recording=keyboardRecording(notes,{rate,amplitude:.0001,harmonic,length:4.5});
            const tracker=app.run('new PianoNoteTracker()');
            const events=[];
            for(let time=100;time<=4500;time+=40) {
                app.context.streamFrame=recording.samples(time/1000);
                const pitch=app.run(`detectPitch(streamFrame,${rate},microphoneThreshold('high'))`);
                const midi=tracker.accept(pitch,.00006,time);
                if(midi!==null)events.push(midi);
            }
            assert.deepEqual(events,notes.map(n=>n.m),`${rate} Hz, second harmonic ${harmonic}`);
        }
    }
});


test('Modern wait mode stops at the exact target until the correct key is played', () => {
    const app = loadGame();
    const session = app.run("new ModernSession({mode:'wait',input:'touch'})");
    const target = session.activeNote();
    for (let time=100; time<=10000; time+=100) session.advance(time);
    assert.equal(session.beat,target.at);
    assert.equal(session.score.missed,0);
    assert.equal(session.press(target.m===60?62:60,10000).kind,'wrong');
    assert.equal(session.beat,target.at);
    assert.equal(session.press(target.m,10000).kind,'correct');
    session.advance(10100);
    assert.ok(session.beat>target.at);
    assert.equal(session.score.correct,1);
});

test('one Settings page applies difficulty, wait mode, names, speed, hands and input to both games', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    app.element('openSettings').onclick();
    app.element('mode').value='wait';
    app.element('range').value='extended';
    app.element('acc').value='all';
    app.element('density').value='2';
    app.run("setPracticeHand('both');");
    app.run('setPracticeTempo(120);');
    app.element('hintToggle').checked=false;
    app.element('micSensitivity').value='max';
    app.element('practiceInput').value='touch';
    app.element('settingsBack').onclick();
    app.element('start').onclick();
    await app.element('chooseModern').onclick();
    assert.equal(app.element('modernScreen').hidden,false);
    assert.equal(app.element('settings').hidden,true);
    assert.match(app.element('modernInstruction').textContent,/stop/);
    assert.doesNotMatch(app.element('modernFallingBars').innerHTML,/<tspan/);
    assert.equal(JSON.stringify(app.run('ModernPractice.getSettings()')), JSON.stringify({hand:'both',range:'extended',accidentals:'all'}));
    assert.equal(bridge.starts,0);
    assert.equal(app.element('range').value,'extended');
    assert.equal(app.element('mode').value,'wait');
    app.element('modernHome').onclick();
    app.element('start').onclick();
    await app.element('chooseTraditional').onclick();
    assert.equal(app.run("game && !mic && !hinting && waitMode() && hand==='both' && bpm()===120 && step()===.5"),true);
    assert.equal(bridge.starts,0);
    for(let time=100;time<=10000;time+=100)app.frame(time);
    assert.equal(app.run('beat'),app.run('active().at'));
    assert.equal(app.run('missed'),0);
    app.element('gameHome').onclick();
});

function heldPartials(partial) {
    return [{multiple:1,level:1,decay:.25},{multiple:partial,level:.22,decay:2},{multiple:3,level:.08,decay:.6}];
}

test('sustained notes keep their identity as different overtones outlast the fundamental', () => {
    const app=loadGame();
    for (const rate of [16000,22050,32000,44100,48000]) {
        for (const midi of [48,60,67]) {
            for (const partial of [2,3,4]) {
                const recording=keyboardRecording([{m:midi,time:.3,duration:3.2,partials:heldPartials(partial)}],
                    {rate,amplitude:.006,length:3.8});
                const tracker=app.run('new PianoNoteTracker()');
                const events=[];
                for(let time=100;time<=3780;time+=40) {
                    app.context.streamFrame=recording.samples(time/1000);
                    const pitch=app.run(`detectPitch(streamFrame,${rate},microphoneThreshold('high'))`);
                    const detected=tracker.accept(pitch,.00006,time);
                    if(detected!==null)events.push(detected);
                }
                assert.deepEqual(events,[midi],`${rate} Hz, MIDI ${midi}, sustained partial ${partial}`);
            }
        }
    }
});

test('brief uncertain pitch does not release a held key, while actual silence permits a new octave', () => {
    const app=loadGame();
    const tracker=app.run('new PianoNoteTracker()');
    const result=(m,rms=.003)=>({frequency:m===null?null:440*2**((m-69)/12),rms,confidence:m===null?0:.99});
    assert.equal(tracker.accept(result(60),.00006,100),null);
    assert.equal(tracker.accept(result(60),.00006,140),60);
    for(const time of [200,240,280])tracker.accept(result(null,.001),.00006,time);
    for(const time of [320,360,400])assert.equal(tracker.accept(result(72,.0007),.00006,time),null);
    for(const time of [440,480])tracker.accept(result(null,0),.00006,time);
    assert.equal(tracker.accept(result(72),.00006,520),null);
    assert.equal(tracker.accept(result(72),.00006,560),72);
});

test('a held C cannot auto-play an upcoming overtone target, and a real later strike scores in both modes', async () => {
    for(const modern of [false,true]) {
        const bridge=fakeBridge(),app=loadGame(bridge);
        app.element('mode').value='wait';
        app.element('range').value='extended';
        app.run('let plannedNote=0;Math.random=()=>plannedNote++%2===0 ? .13 : .78;');
        if(modern)await app.run('ModernPractice.start()');
        else {
            await app.run('startMic()');
            app.run("queue=[{m:60,at:3,clef:'treble',spell:spelling(60),result:null},{m:79,at:4,clef:'treble',spell:spelling(79),result:null}];nextBeat=100;");
        }
        const recording=keyboardRecording([
            {m:60,time:2.4,duration:3.2,partials:heldPartials(3)},
            {m:79,time:6.6,duration:.25}
        ],{amplitude:.006,length:7.2});
        const score=()=>modern ? ['modernCorrect','modernWrong','modernMissed'].map(id=>Number(app.element(id).textContent)) : Array.from(app.run('[correct,wrong,missed]'));
        for(let time=100;time<=7300;time+=20) {
            bridge.packet=recording.packet(time,(time-100)/1000);
            app.frame(time);
            if(time===6400)assert.deepEqual(score(),[1,0,0],'A held key must not play the next note through an overtone');
        }
        assert.deepEqual(score(),[2,0,0],`${modern?'Modern':'Traditional'} must accept the later actual strike`);
        app.run(modern?'ModernPractice.stop()':'closeMic()');
    }
});

test('a quieter new key is recognized after a louder key, including genuine harmonic intervals', () => {
    const app=loadGame();
    for(const rate of [16000,22050,32000,44100,48000]) {
        for(const [first,second] of [[48,60],[48,55],[60,65],[60,64],[67,72]]) {
            const recording=keyboardRecording([
                {m:first,time:.3,duration:.8,amplitude:.006},
                {m:second,time:1.1,duration:.5,amplitude:.0018}
            ],{rate,length:1.9});
            const tracker=app.run('new PianoNoteTracker()'),events=[];
            for(let time=100;time<=1860;time+=40) {
                app.context.streamFrame=recording.samples(time/1000);
                const pitch=app.run(`detectPitch(streamFrame,${rate},microphoneThreshold('high'))`);
                const midi=tracker.accept(pitch,.00006,time);
                if(midi!==null)events.push(midi);
            }
            assert.deepEqual(events,[first,second],`${rate} Hz, ${first} to quieter ${second}`);
        }
    }
});
