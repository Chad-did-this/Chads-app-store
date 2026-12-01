const assert = require('node:assert/strict');
const test = require('node:test');
const { loadGame } = require('../Test Helpers/browser-harness.cjs');
const { fakeBridge, keyboardRecording } = require('../Test Helpers/audio-fixtures.cjs');

test('cancelling startup prevents late permission results from starting a game', async () => {
    const bridge = fakeBridge();
    bridge.start = function () {
        this.state = 'starting';
    };
    const app = loadGame(bridge);
    const pending = app.run('startMic()');
    app.run('closeMic()');
    bridge.state = 'ready';
    await pending;
    assert.equal(app.run('game || mic || starting'), false);
    assert.equal(app.element('start').disabled, false);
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

test('both hands shows a right-hand row above a separate left-hand row', () => {
    const app = loadGame();
    app.element('demo').onclick();
    app.document
        .querySelectorAll('[data-clef]')
        .find((button) => button.dataset.clef === 'both')
        .onclick();
    assert.equal(app.run('hand'), 'both');
    assert.equal(app.element('leftPaper').hidden, false);
    assert.equal(app.element('handLabel').textContent, 'Right hand · Treble clef');
    assert.equal(app.element('leftHandLabel').textContent, 'Left hand · Bass clef');
    assert.match(app.element('staff').innerHTML, /id="notesClip-staff"/);
    assert.match(app.element('leftStaff').innerHTML, /id="notesClip-leftStaff"/);
    assert.equal(
        app.run("queue.every((note,index)=>note.clef===(index%2===0?'treble':'bass'))"),
        true
    );
    assert.ok(
        app.run("queue.some(note=>note.clef==='treble') && queue.some(note=>note.clef==='bass')")
    );
});

test('each practice row renders only its own hand and aligns the hit lines', () => {
    const app = loadGame();
    app.run(
        "setPracticeHand('both');queue=[{m:60,clef:'treble',spell:spelling(60),at:1,result:null},{m:48,clef:'bass',spell:spelling(48),at:2,result:null}];beat=0;draw();"
    );
    const right = app.element('staff').innerHTML;
    const left = app.element('leftStaff').innerHTML;
    assert.match(right, />C3<\/text>/);
    assert.doesNotMatch(right, />C2<\/text>/);
    assert.match(left, />C2<\/text>/);
    assert.doesNotMatch(left, />C3<\/text>/);
    const lineX = (svg) => Number(svg.match(/<line x1="([0-9.]+)" x2="[0-9.]+" y1="5"/)[1]);
    assert.equal(lineX(right), lineX(left));
    assert.equal(app.element('staff').viewBox, app.element('leftStaff').viewBox);
});

test('notes outside the wider window still fail and a missed note cannot score later', () => {
    for (const [tempo, density, milliseconds] of [
        [30, 1, 610],
        [75, 1, 610],
        [180, 2, 150]
    ]) {
        for (const direction of [-1, 1]) {
            const app = loadGame();
            app.element('density').value = String(density);
            app.run(`setPracticeTempo(${tempo});game=true;mic=true;lastTime=100;nextBeat=100;
                queue=[{m:60,clef:'treble',spell:spelling(60),at:4,result:null}];
                beat=4+${direction * milliseconds}*bpm()/60000+inputDelayBeats();play(60,100,'mic');`);
            assert.equal(app.run('correct'), 0);
            assert.equal(app.run('wrong'), 1);
            assert.equal(
                app.run('missed'),
                0,
                'The confirmation grace must not extend the scoring window'
            );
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
    for (const [tempo, density] of [
        [30, 1],
        [75, 1],
        [75, 2],
        [180, 2]
    ]) {
        for (const clef of ['treble', 'bass']) {
            for (const source of ['test', 'mic']) {
                const app = loadGame();
                const c = clef === 'treble' ? 60 : 48;
                app.element('density').value = String(density);
                app.run(`setPracticeTempo(${tempo});game=true;mic=${source === 'mic'};lastTime=100;nextBeat=100;
                    queue=[{m:${c},clef:'${clef}',spell:spelling(${c}),at:4,result:null},
                           {m:${c + 2},clef:'${clef}',spell:spelling(${c + 2}),at:4+step(),result:null}];
                    beat=4+inputDelayBeats();play(${c},100,'${source}');`);
                assert.equal(app.run('correct'), 1);
                assert.equal(app.run('queue[1].result'), null);
                app.run(`beat=4+step()*0.8+inputDelayBeats();play(${c},100,'${source}');`);
                assert.equal(app.run('wrong'), 1);
                assert.equal(app.run('queue[1].result'), null);
                app.run(`beat=4+step()+inputDelayBeats();play(${c + 2},100,'${source}');`);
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

test('notes near both edges of the drawn green area remain visible and score in either hand', () => {
    for (const width of [300, 400, 1028]) {
        for (const [tempo, density] of [
            [30, 1],
            [75, 1],
            [180, 2]
        ]) {
            for (const source of ['test', 'mic']) {
                for (const clef of ['treble', 'bass']) {
                    for (const direction of [-1, 1]) {
                        const app = loadGame();
                        app.element('paper').clientWidth = width;
                        app.element('leftPaper').clientWidth = width;
                        app.element('density').value = String(density);
                        const pitch = clef === 'treble' ? 60 : 48;
                        app.run(`setPracticeHand('both');setPracticeTempo(${tempo});game=true;mic=${source === 'mic'};
                            lastTime=100;nextBeat=100;queue=[{m:${pitch},clef:'${clef}',spell:spelling(${pitch}),at:4,result:null}];
                            beat=4+${direction}*windowBeats()*0.99+inputDelayBeats();draw();`);
                        const svg = app.element(
                            clef === 'treble' ? 'staff' : 'leftStaff'
                        ).innerHTML;
                        const zone = svg.match(
                            /data-hit-zone="true" x="([\d.]+)" y="5" width="([\d.]+)"/
                        );
                        const clip = svg.match(/<clipPath[^>]+><rect x="([\d.]+)"/);
                        const note = svg.match(/<ellipse cx="([\d.]+)"/);
                        assert.ok(zone && clip && note, 'An eligible note must be drawn');
                        const x = Number(note[1]),
                            start = Number(zone[1]),
                            end = start + Number(zone[2]);
                        assert.ok(x >= start && x <= end, 'The note must be inside the green area');
                        assert.ok(
                            x - 8 >= Number(clip[1]),
                            'The eligible notehead must not be clipped'
                        );
                        assert.ok(
                            start > 55 && end < width,
                            'The hit area must leave room for the clef and stay on the staff'
                        );
                        app.run(`play(${pitch},100,'${source}');`);
                        assert.equal(app.run('correct'), 1);
                        assert.equal(app.run('wrong+missed'), 0);
                    }
                }
            }
        }
    }
});

test('fading keyboard notes in hiss do not create phantom keys or octave errors', () => {
    const app = loadGame();
    for (const rate of [16000, 48000]) {
        const notes = Array.from({ length: 18 }, (_, i) => ({
            m: [48, 50, 52, 53, 55, 60, 62, 64, 65, 67, 72, 74, 76, 77, 79, 60, 65, 67][i],
            time: 0.3 + i * 0.6,
            duration: 0.3
        }));
        const recording = keyboardRecording(notes, {
            rate,
            amplitude: 0.0002,
            harmonic: 0.6,
            hiss: 0.00015,
            length: 11.2
        });
        const tracker = app.run('new PianoNoteTracker()');
        const events = [];
        for (let time = 100; time <= 11200; time += 40) {
            app.context.streamFrame = recording.samples(time / 1000);
            const pitch = app.run(`detectPitch(streamFrame,${rate},microphoneThreshold('high'))`);
            const midi = tracker.accept(pitch, 0.00006, time);
            if (midi !== null) events.push(midi);
        }
        assert.deepEqual(
            events,
            notes.map((n) => n.m),
            `${rate} Hz must produce one exact key per attack`
        );
    }
});
