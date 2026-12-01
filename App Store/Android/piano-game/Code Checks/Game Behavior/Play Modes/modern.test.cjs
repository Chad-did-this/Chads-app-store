const assert = require('node:assert/strict');
const test = require('node:test');
const { loadGame } = require('../Test Helpers/browser-harness.cjs');
const { fakeBridge, packet, quietPianoPacket } = require('../Test Helpers/audio-fixtures.cjs');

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
    assert.equal(app.run("hand==='both' && bpm()===150"), true);
    app.element('modernHome').onclick();
    assert.equal(app.element('home').hidden, false);
    await app.element('chooseModern').onclick();
    assert.equal(app.run('hand'), 'both');
    assert.equal(app.element('bpm').value, '150');
    app.element('modernHome').onclick();
    app.element('start').onclick();
    await app.element('chooseTraditional').onclick();
    assert.equal(app.run("hand==='both' && bpm()===150 && step()===.5"), true);
    assert.equal(app.run('queue[0].at'), 1.5);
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
    for (let i = 0; i < 30000; i++) {
        session.advance(i * 100);
        maximum = Math.max(maximum, session.queue.length);
    }
    assert.ok(session.score.missed > 15000);
    assert.ok(maximum < 32, 'The endless stream must keep a bounded queue');
    assert.ok(session.nextBeat > session.beat);
    assert.ok(session.queue.some((note) => note.result === null));
});

test('Modern matches exact pitches in overlapping windows and never consumes a different note', () => {
    const app = loadGame();
    const session = app.run("new ModernSession({hand:'both',input:'touch'})");
    session.queue = [
        { m: 60, clef: 'treble', at: 3, result: null },
        { m: 48, clef: 'bass', at: 4, result: null }
    ];
    session.nextBeat = 100;
    session.beat = 3.6;
    session.lastTime = 100;
    assert.equal(session.press(60, 100).kind, 'correct');
    assert.equal(session.queue[1].result, null);
    assert.equal(session.press(60, 100).kind, 'wrong');
    assert.equal(session.queue[1].result, null);
    assert.equal(session.press(48, 100).kind, 'correct');
    assert.equal(session.score.correct, 2);
    assert.equal(session.score.wrong, 1);
    assert.equal(session.score.missed, 0);
});

test('Modern early and late edges accept both hands with microphone compensation at every tempo', () => {
    const app = loadGame();
    for (const tempo of [30, 75, 180]) {
        for (const density of [1, 2]) {
            for (const midi of [48, 60]) {
                for (const direction of [-1, 1]) {
                    const session = app.run(
                        `new ModernSession({tempo:${tempo},density:${density},hand:'both'})`
                    );
                    session.queue = [
                        { m: midi, clef: midi === 48 ? 'bass' : 'treble', at: 4, result: null }
                    ];
                    session.nextBeat = 100;
                    session.lastTime = 100;
                    session.beat = 4 + session.delay + direction * session.window * 0.99;
                    assert.equal(session.press(midi, 100, 'microphone').kind, 'correct');
                    assert.equal(session.score.missed + session.score.wrong, 0);
                }
            }
        }
    }
});

test('Modern timed mode keeps scrolling and records misses', () => {
    const app = loadGame();
    const session = app.run("new ModernSession({mode:'timed'})");
    const target = session.activeNote();
    for (let time = 100; time < 10000; time += 100) session.advance(time);
    assert.ok(session.beat > target.at + 1);
    assert.ok(session.score.missed > 0);
    assert.equal(target.result, 'missed');
});

test('Modern bars keep moving below the line instead of pinning their lower edge', async () => {
    const app = loadGame();
    app.run('Math.random=()=>0;');
    await app.run("ModernPractice.start('touch')");
    for (let time = 100; time <= 2500; time += 100) app.frame(time);
    function bottom() {
        const markup = app.element('modernFallingBars').innerHTML;
        const rect = markup.match(
            /data-modern-note="60"[^>]*><rect[^>]* y="([\d.-]+)"[^>]* height="([\d.-]+)"/
        );
        assert.ok(rect, 'The first C must remain visible as it passes the line');
        return Number(rect[1]) + Number(rect[2]);
    }
    const atLine = bottom();
    app.frame(2600);
    const belowLine = bottom();
    assert.ok(belowLine > atLine, 'The bar must continue down after reaching the line');
    app.frame(2700);
    assert.ok(bottom() > belowLine);
    app.run('ModernPractice.stop()');
});

test('Modern gives green for a bar still crossing the line after its old timing window', async () => {
    const app = loadGame();
    app.run("Math.random=()=>0;setPracticeTempo(180);$('density').value='2';");
    await app.run("ModernPractice.start('touch')");
    for (let time = 100; time <= 800; time += 100) app.frame(time);
    assert.equal(app.element('modernMissed').textContent, '0');
    app.element('modernPiano').onpointerdown({
        target: { closest: () => ({ dataset: { modernKey: '60' } }) }
    });
    assert.equal(app.element('modernCorrect').textContent, '1');
    assert.equal(app.element('modernWrong').textContent, '0');
    assert.match(app.element('modernPiano').innerHTML, /id="modernKeyFace60"[^>]*fill="#fffdf3"/);
    app.frame(900);
    assert.match(
        app.element('modernFallingBars').innerHTML,
        /data-modern-note="60"[^>]*data-result="correct"/
    );
    app.frame(1000);
    assert.match(
        app.element('modernFallingBars').innerHTML,
        /data-modern-note="60"[^>]*data-result="correct"/
    );
    const scored = app
        .element('modernFallingBars')
        .innerHTML.match(/data-modern-note="60" data-note-at="1.5"[^>]*><rect[^>]* y="([\d.-]+)"/);
    assert.ok(scored, 'The green bar must stay visible below the line');
    const line = app.element('modernPiano').innerHTML.match(/id="modernHitLine"[^>]*y1="([\d.]+)"/);
    assert.ok(
        Number(scored[1]) > Number(line[1]),
        'The entire green bar must be able to pass below the line'
    );
    for (let time = 1100; time <= 2200; time += 100) app.frame(time);
    assert.doesNotMatch(app.element('modernFallingBars').innerHTML, /data-note-at="1.5"/);
    app.run('ModernPractice.stop()');
});

test('every part of a Modern bar touching the line accepts the exact note across viewports and speeds', () => {
    const app = loadGame();
    for (const height of [120, 180, 253, 360, 640, 915]) {
        for (const tempo of [30, 75, 180]) {
            for (const density of [1, 2]) {
                for (const source of ['touch', 'microphone']) {
                    for (const midi of [48, 60]) {
                        const model = app.run(
                            `new ModernSession({tempo:${tempo},density:${density},input:'${source}'})`
                        );
                        model.setViewport(height);
                        const { span, margin, hit } = model.fallLayout;
                        for (const offset of [
                            -margin + 0.00001,
                            0,
                            span * 0.25,
                            span * 0.5,
                            span * 0.75,
                            span,
                            span + margin - 0.00001
                        ]) {
                            const note = {
                                m: midi,
                                clef: midi === 48 ? 'bass' : 'treble',
                                at: 4,
                                result: null
                            };
                            model.queue = [note];
                            model.nextBeat = 100;
                            model.lastTime = 100;
                            model.beat = 4 + offset;
                            const bounds = model.barBounds(note);
                            assert.ok(bounds.bottom >= hit - 2.001 && bounds.top <= hit + 2.001);
                            assert.equal(model.lineTouches(note), true);
                            const missed = model.score.missed;
                            assert.equal(
                                model.press(midi, 100, source).kind,
                                'correct',
                                `${height}px ${tempo} BPM density ${density} ${source} offset ${offset}`
                            );
                            assert.equal(model.score.missed, missed);
                        }
                    }
                }
            }
        }
    }
});

test('Modern marks a note missed once only after its full line-contact deadline has passed', () => {
    const app = loadGame();
    for (const input of ['touch', 'microphone']) {
        const model = app.run(`new ModernSession({tempo:180,density:2,input:'${input}'})`);
        model.setViewport(120);
        const note = { m: 60, clef: 'treble', at: 4, result: null };
        model.queue = [note];
        model.nextBeat = 100;
        model.lastTime = 100;
        model.beat = 4 + model.fallLayout.span;
        model.advance(100);
        assert.equal(note.result, null);
        assert.equal(model.score.missed, 0);
        model.beat =
            4 +
            model.lateWindow +
            model.delay +
            (input === 'microphone' ? (model.tempo / 60000) * 50 : 0) +
            0.00001;
        model.advance(100);
        model.advance(100);
        assert.equal(note.result, 'missed');
        assert.equal(model.score.missed, 1);
        assert.notEqual(model.press(60, 100, input).kind, 'correct');
        assert.equal(model.score.missed, 1);
    }
});

test('Modern scores the matching bar crossing the line before an approaching copy of the same pitch', () => {
    const app = loadGame();
    const model = app.run("new ModernSession({tempo:180,density:2,input:'touch'})");
    model.queue = [
        { m: 60, clef: 'treble', at: 3, result: null },
        { m: 62, clef: 'treble', at: 3.5, result: null },
        { m: 60, clef: 'treble', at: 4, result: null }
    ];
    model.nextBeat = 100;
    model.lastTime = 100;
    model.beat = 3.85;
    assert.equal(model.press(60, 100).kind, 'correct');
    assert.equal(model.queue[0].result, 'correct');
    assert.equal(model.queue[1].result, null);
    assert.equal(model.queue[2].result, null);
});

test('Modern removes passed bars offscreen while keeping endless queues bounded on short and tall screens', () => {
    const app = loadGame();
    for (const height of [120, 180, 360, 915]) {
        const model = app.run("new ModernSession({tempo:180,density:2,hand:'both'})");
        model.setViewport(height);
        let maximum = 0;
        for (let step = 0; step < 10000; step++) {
            model.advance(step * 100);
            maximum = Math.max(maximum, model.queue.length);
        }
        assert.ok(model.score.missed > 5000);
        assert.ok(maximum < 80);
        assert.ok(
            model.queue.every(
                (note) => note.result === null || model.barBounds(note).top <= height + 0.001
            )
        );
    }
});

test('Modern speed and pause preserve notes and account for elapsed time at the previous tempo', () => {
    const app = loadGame();
    const session = app.run('new ModernSession({tempo:75})');
    const queue = JSON.stringify(session.queue);
    session.advance(100);
    session.setTempo(150, 200);
    assert.equal(session.beat, 0.125);
    session.advance(300);
    assert.equal(session.beat, 0.375);
    assert.equal(JSON.stringify(session.queue.slice(0, JSON.parse(queue).length)), queue);
    const pausedQueue = JSON.stringify(session.queue);
    session.paused = true;
    session.advance(100000);
    session.setTempo(30, 100000);
    assert.equal(session.beat, 0.375);
    assert.equal(JSON.stringify(session.queue), pausedQueue);
    session.paused = false;
    session.advance(100000);
    session.advance(100100);
    assert.equal(session.beat, 0.425);
});

test('Modern keyboard geometry gives every natural and accidental a matching lane inside the board', () => {
    const app = loadGame();
    for (const hand of ['treble', 'bass', 'both']) {
        for (const range of ['beginner', 'staff', 'extended']) {
            for (const width of [280, 400, 1028]) {
                const session = app.run(
                    `new ModernSession({hand:'${hand}',range:'${range}',accidentals:'all'})`
                );
                app.context.pitches = session.pitches();
                const layout = app.run(`modernKeyboardLayout(pitches,${width})`);
                for (const midi of session.pitches()) {
                    const key = layout.keys.find((key) => key.m === midi);
                    assert.ok(key);
                    assert.ok(key.x >= 0 && key.x + key.width <= layout.width + 0.001);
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
    for (let time = 100; time <= 2500; time += 100) {
        bridge.packet = quietPianoPacket(++sequence, 0);
        app.frame(time);
    }
    for (const [time, amplitude] of [
        [2540, 0.00012],
        [2580, 0.00012],
        [2700, 0.0003],
        [2740, 0.0003]
    ]) {
        bridge.packet = quietPianoPacket(++sequence, amplitude, 60);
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
    for (const background of [false, true]) {
        const bridge = fakeBridge();
        bridge.start = function () {
            this.state = 'starting';
            this.starts++;
        };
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
    assert.equal(
        app.element('modernPiano').innerHTML,
        keyboard,
        'Animation must preserve touch-key nodes'
    );
    app.element('modernHome').onclick();
    const bars = app.element('modernFallingBars').innerHTML;
    app.frame(100000);
    assert.equal(app.element('modernFallingBars').innerHTML, bars);
    assert.equal(app.element('home').hidden, false);
});

test('Modern wait mode stops at the exact target until the correct key is played', () => {
    const app = loadGame();
    const session = app.run("new ModernSession({mode:'wait',input:'touch'})");
    const target = session.activeNote();
    for (let time = 100; time <= 10000; time += 100) session.advance(time);
    assert.equal(session.beat, target.at);
    assert.equal(session.score.missed, 0);
    assert.equal(session.press(target.m === 60 ? 62 : 60, 10000).kind, 'wrong');
    assert.equal(session.beat, target.at);
    assert.equal(session.press(target.m, 10000).kind, 'correct');
    session.advance(10100);
    assert.ok(session.beat > target.at);
    assert.equal(session.score.correct, 1);
});
