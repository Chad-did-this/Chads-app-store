const assert = require('node:assert/strict');
const test = require('node:test');
const { loadGame } = require('../Test Helpers/browser-harness.cjs');
const { fakeBridge } = require('../Test Helpers/audio-fixtures.cjs');

test('disabled random-note density cannot change a loaded song in either view', () => {
    const app = loadGame();
    app.run('SongBook.load("middleC=C3\\n0,C3,.4,right\\n1,D3,.8,right");');
    const snapshots = [];
    for (const density of ['1', '2']) {
        app.element('density').value = density;
        app.run('restart();');
        const modern = app.run('new ModernSession(practiceOptions("touch"))');
        snapshots.push({
            traditionalWindow: app.run('windowBeats()'),
            staff: app.element('staff').innerHTML,
            traditionalNotes: app.run('JSON.stringify(queue)'),
            modernWindow: modern.window,
            modernLayout: JSON.stringify(modern.fallLayout),
            modernNotes: JSON.stringify(modern.queue)
        });
    }
    assert.deepEqual(snapshots[0], snapshots[1]);
    app.element('practiceSource').value = 'random';
    app.element('practiceSource').onchange();
    assert.equal(app.run('step()'), 0.5);
    assert.equal(app.run('new ModernSession(practiceOptions()).interval'), 0.5);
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
    assert.equal(
        app.document
            .querySelectorAll('[data-clef]')
            .find((button) => button.dataset.clef === 'bass')['aria-pressed'],
        'true'
    );
    app.run("setPracticeHand('treble')");
    assert.equal(app.element('leftPaper').hidden, true);
    assert.equal(app.element('handLabel').textContent, 'Right hand · Treble clef');
    assert.equal(app.run('correct'), 8);
    assert.equal(app.run('wrong'), 2);
});

test('live speed changes sync with settings and preserve both hand notes, scores and audio', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    await app.run('startMic()');
    app.run(
        "setPracticeHand('both');correct=7;wrong=2;missed=1;streak=3;advanceTo(100);pianoInput.tracker.sounding=60;pianoInput.tracker.candidate=60;pianoInput.tracker.count=2;"
    );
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
    assert.equal(
        app.run(
            'pianoInput.tracker.sounding===60 && pianoInput.tracker.candidate===60 && pianoInput.tracker.count===2'
        ),
        true
    );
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
    assert.equal(app.run('beat'), 0.2);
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
    for (const [tempo, density, milliseconds] of [
        [30, 1, 500],
        [75, 1, 500],
        [75, 2, 260],
        [180, 1, 230],
        [180, 2, 110]
    ]) {
        for (const source of ['test', 'mic']) {
            for (const direction of [-1, 1]) {
                const app = loadGame();
                app.element('density').value = String(density);
                app.run(`setPracticeTempo(${tempo});game=true;mic=${source === 'mic'};lastTime=100;nextBeat=100;
                    queue=[{m:60,clef:'treble',spell:spelling(60),at:4,result:null}];
                    beat=4+${direction * milliseconds}*bpm()/60000+inputDelayBeats();play(60,100,'${source}');`);
                assert.equal(
                    app.run('correct'),
                    1,
                    `${tempo} BPM, density ${density}, ${source}, ${direction * milliseconds} ms`
                );
                assert.equal(app.run('wrong+missed'), 0);
            }
        }
    }
});

test('one Settings page applies difficulty, wait mode, names, speed, hands and input to both games', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    app.element('openSettings').onclick();
    app.element('mode').value = 'wait';
    app.element('range').value = 'extended';
    app.element('acc').value = 'all';
    app.element('density').value = '2';
    app.run("setPracticeHand('both');");
    app.run('setPracticeTempo(120);');
    app.element('hintToggle').checked = false;
    app.element('micSensitivity').value = 'max';
    app.element('practiceInput').value = 'touch';
    app.element('settingsBack').onclick();
    app.element('start').onclick();
    await app.element('chooseModern').onclick();
    assert.equal(app.element('modernScreen').hidden, false);
    assert.equal(app.element('settings').hidden, true);
    assert.match(app.element('modernInstruction').textContent, /stop/);
    assert.doesNotMatch(app.element('modernFallingBars').innerHTML, /<tspan/);
    assert.equal(
        JSON.stringify(app.run('ModernPractice.getSettings()')),
        JSON.stringify({ hand: 'both', range: 'extended', accidentals: 'all' })
    );
    assert.equal(bridge.starts, 0);
    assert.equal(app.element('range').value, 'extended');
    assert.equal(app.element('mode').value, 'wait');
    app.element('modernHome').onclick();
    app.element('start').onclick();
    await app.element('chooseTraditional').onclick();
    assert.equal(
        app.run(
            "game && !mic && !hinting && waitMode() && hand==='both' && bpm()===120 && step()===.5"
        ),
        true
    );
    assert.equal(bridge.starts, 0);
    for (let time = 100; time <= 10000; time += 100) app.frame(time);
    assert.equal(app.run('beat'), app.run('active().at'));
    assert.equal(app.run('missed'), 0);
    app.element('gameHome').onclick();
});
