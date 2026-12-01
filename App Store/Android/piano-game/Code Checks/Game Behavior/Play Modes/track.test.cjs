const assert = require('node:assert/strict');
const test = require('node:test');
const { loadGame } = require('../Test Helpers/browser-harness.cjs');
const { fakeBridge, quietPianoPacket } = require('../Test Helpers/audio-fixtures.cjs');

test('an input arriving on the song-completion frame cannot add an error or replace completion feedback', () => {
    const app = loadGame();
    app.run('SongBook.load("middleC=C3\\n0,C3,.2,right");');
    const modern = app.run('new ModernSession({...practiceOptions(),input:"touch"})');
    modern.beat = 3;
    modern.lastTime = 100;
    assert.equal(modern.press(60, 100).kind, 'correct');
    modern.beat = modern.song.end + 1 - 0.01;
    modern.lastTime = 200;
    assert.equal(modern.press(62, 300), null);
    assert.equal(modern.finished, true);
    assert.equal(modern.press(64, 400), null);
    assert.equal(modern.score.correct, 1);
    assert.equal(modern.score.wrong, 0);

    app.element('demo').onclick();
    app.run('beat=3;lastTime=100;play(60,100);beat=traditionalSong.end+1-.01;lastTime=200;');
    assert.equal(app.run('play(62,300)'), false);
    assert.equal(app.run('game'), false);
    assert.equal(app.run('correct'), 1);
    assert.equal(app.run('wrong'), 0);
    assert.equal(app.element('feedback').textContent, 'Song complete');
});

test('a later D before the expected C rewinds the same sequence in either view', () => {
    for (const modern of [false, true]) {
        const app = loadGame();
        if (modern) {
            const session = app.run('new ModernSession({input:"touch",retry:true})');
            session.queue = [
                { m: 60, at: 10, result: null },
                { m: 62, at: 10.5, result: null }
            ];
            session.nextBeat = 100;
            session.beat = 10.4;
            session.lastTime = 100;
            assert.equal(session.press(62, 100).kind, 'rewind');
            assert.equal(session.beat, 9.375);
            assert.equal(session.score.missed, 1);
            assert.equal(session.queue[0].m, 60);
            assert.equal(session.queue[1].result, null);
            assert.equal(session.judge.history[0].kind, 'skipped');
            assert.equal(session.judge.history[0].expected[0].m, 60);
        } else {
            app.element('autoRetry').checked = true;
            app.run(
                'game=true;lastTime=100;beat=10.4;nextBeat=100;queue=[{m:60,clef:"treble",spell:spelling(60),at:10,result:null},{m:62,clef:"treble",spell:spelling(62),at:10.5,result:null}];play(62,100);'
            );
            assert.equal(app.run('beat'), 9.375);
            assert.equal(app.run('missed'), 1);
            assert.equal(app.run('queue[0].m'), 60);
            assert.equal(app.run('queue[1].result'), null);
            assert.equal(app.run('traditionalJudge.history[0].kind'), 'skipped');
        }
    }
});

test('silence triggers one retry at the late deadline, while correct notes keep moving', () => {
    const app = loadGame();
    const session = app.run('new ModernSession({input:"touch",retry:true})');
    session.queue = [{ m: 60, at: 10, result: null }];
    session.nextBeat = 100;
    session.lastTime = 100;
    session.beat = 10 + session.lateWindow + 0.01;
    session.advance(100);
    assert.equal(session.score.missed, 1);
    assert.equal(session.beat, 9.375);
    assert.equal(session.queue[0].result, null);
    session.beat = 10;
    session.lastTime = 200;
    assert.equal(session.press(60, 200).kind, 'correct');
    session.advance(300);
    assert.ok(session.beat > 10);
    assert.equal(session.score.correct, 1);
    assert.equal(session.score.missed, 1);
});

test('rewinding resets replayed results without inflating correct scores or losing earlier notes', () => {
    const app = loadGame();
    const session = app.run('new ModernSession({tempo:60,input:"touch",retry:true})');
    session.queue = [
        { m: 60, at: 1, result: 'correct' },
        { m: 62, at: 7, result: 'correct' },
        { m: 64, at: 10, result: null }
    ];
    session.nextBeat = 100;
    session.score.correct = 2;
    session.beat = 11;
    session.lastTime = 100;
    session.advance(100);
    assert.equal(session.beat, 0.5);
    assert.equal(session.score.correct, 0);
    assert.equal(session.queue[0].result, null);
    assert.equal(session.queue[1].result, null);
    assert.equal(session.queue[2].result, null);
    session.beat = 1;
    session.press(60, 100);
    session.beat = 7;
    session.press(62, 100);
    assert.equal(session.score.correct, 2);
});

test('simultaneous notes have no forced order, early distant notes cannot consume a future key, and histories stay bounded', () => {
    const app = loadGame();
    const session = app.run('new ModernSession({input:"touch",retry:true})');
    session.queue = [
        { m: 60, at: 10, result: null },
        { m: 64, at: 10, result: null },
        { m: 67, at: 15, result: null }
    ];
    session.nextBeat = 100;
    session.beat = 10;
    session.lastTime = 100;
    assert.equal(session.press(64, 100).kind, 'correct');
    assert.equal(session.press(60, 100).kind, 'correct');
    assert.equal(session.press(67, 100).reason, 'early');
    assert.equal(session.queue[2].result, null);
    for (let i = 0; i < 600; i++) session.press(61, 100);
    assert.equal(session.judge.history.length, 500);
});

test('loaded songs finish in both views instead of starting random notes', async () => {
    const app = loadGame();
    app.run('SongBook.load("middleC=C3\\n0,C3,.2,right");');
    const session = app.run('new ModernSession({...practiceOptions(),input:"touch"})');
    session.lastTime = 100;
    session.beat = 3;
    session.press(60, 100);
    for (let t = 200; t <= 5000; t += 100) session.advance(t);
    assert.equal(session.finished, true);
    assert.equal(session.score.correct, 1);
    assert.equal(session.score.missed, 0);
    app.element('demo').onclick();
    app.run('beat=3;lastTime=100;play(60,100);');
    for (let t = 200; t <= 5000; t += 100) app.frame(t);
    assert.equal(app.run('game'), false);
    assert.equal(app.run('correct'), 1);
    assert.equal(app.element('feedback').textContent, 'Song complete');
});

test('a replay keeps the same native microphone session open in both views', async () => {
    for (const modern of [false, true]) {
        const bridge = fakeBridge(),
            app = loadGame(bridge);
        app.element('autoRetry').checked = true;
        if (modern) await app.run('ModernPractice.start()');
        else await app.run('startMic()');
        const starts = bridge.starts,
            stops = bridge.stops;
        for (let t = 100; t <= 3900; t += 20) {
            bridge.packet = quietPianoPacket(t, 0);
            app.frame(t);
        }
        assert.ok(Number(app.element(modern ? 'modernMissed' : 'missed').textContent) >= 1);
        assert.equal(bridge.starts, starts);
        assert.equal(bridge.stops, stops);
        assert.equal(bridge.state, 'ready');
        app.run(modern ? 'ModernPractice.stop()' : 'closeMic()');
    }
});
