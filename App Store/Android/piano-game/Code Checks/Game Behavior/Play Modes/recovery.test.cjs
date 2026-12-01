const assert = require('node:assert/strict');
const test = require('node:test');
const { loadGame } = require('../Test Helpers/browser-harness.cjs');
const { fakeBridge, quietPianoPacket } = require('../Test Helpers/audio-fixtures.cjs');

function missedModel(tempo = 75) {
    const app = loadGame();
    const model = app.run(`new ModernSession({tempo:${tempo},retry:true,input:'touch'})`);
    model.queue = [0, 3, 8, 10, 20].map((at, i) => ({
        m: 60 + i,
        at,
        result: i < 4 ? 'correct' : null
    }));
    model.score.correct = 4;
    model.nextBeat = 100;
    model.beat = 22;
    model.lastTime = 100;
    model.advance(100);
    return model;
}

test('retry selects two previous note positions at every tempo instead of a fixed number of seconds', () => {
    for (const tempo of [30, 75, 180]) {
        const model = missedModel(tempo);
        assert.equal(model.beat, 8 - Math.min(model.interval, tempo / 120));
        assert.equal(model.judge.recovery.previous, 2);
        assert.equal(model.score.correct, 2);
        assert.equal(model.queue[0].result, 'correct');
        assert.equal(model.queue[1].result, 'correct');
        assert.equal(model.queue[2].result, null);
        assert.equal(model.queue[3].result, null);
    }
});

test('silence or wrong notes during a retry do not start an automatic rewind loop', () => {
    const model = missedModel();
    for (let time = 200; time <= 30000; time += 100) model.advance(time);
    assert.equal(model.beat, 8);
    assert.equal(model.judge.epoch, 1);
    assert.equal(model.score.missed, 1);
    for (let i = 0; i < 10; i++) model.press(90, 30000);
    assert.equal(model.judge.epoch, 1);
    assert.equal(model.beat, 8);
    assert.equal(model.press(62, 30000).kind, 'correct');
    model.beat = 10;
    assert.equal(model.press(63, 30000).kind, 'correct');
    assert.ok(model.judge.recovery);
    model.beat = 20;
    assert.equal(model.press(64, 30000).kind, 'correct');
    assert.equal(model.judge.recovery, null);
    model.advance(30100);
    assert.ok(model.beat > 20);
    assert.equal(model.score.correct, 5);
});

test('Traditional uses the same bounded retry and resumes after playing the missed note', () => {
    const app = loadGame();
    app.element('autoRetry').checked = true;
    app.run(`game=true;lastTime=100;nextBeat=100;correct=4;beat=22;
        queue=[0,3,8,10,20].map((at,i)=>({m:60+i,at,clef:'treble',spell:spelling(60+i),result:i<4?'correct':null}));
        advanceTo(100);`);
    assert.equal(app.run('beat'), 7.375);
    for (let time = 200; time <= 30000; time += 100) app.run(`advanceTo(${time});`);
    assert.equal(app.run('beat'), 8);
    assert.equal(app.run('missed'), 1);
    assert.equal(app.run('traditionalJudge.epoch'), 1);
    for (const [beat, midi] of [
        [8, 62],
        [10, 63],
        [20, 64]
    ])
        assert.equal(app.run(`beat=${beat};play(${midi},30000);`), true);
    assert.equal(app.run('traditionalJudge.recovery'), null);
    assert.equal(app.run('correct'), 5);
    app.run('advanceTo(30100);');
    assert.ok(app.run('beat') > 20);
});

test('sparse songs retain two earlier notes across long rests for both views', () => {
    const app = loadGame();
    app.run('SongBook.load("middleC=C3\\n0,C3,.4,right\\n30,D3,.4,right\\n60,E3,.4,right");');
    const model = app.run('new ModernSession({...practiceOptions(),retry:true,input:"touch"})');
    model.lastTime = 100;
    for (const note of model.song.notes.slice(0, 2)) {
        while (model.beat < note.at) model.advance(model.lastTime + 100);
        assert.equal(model.press(note.m, model.lastTime).kind, 'correct');
    }
    while (model.judge.epoch === 0) model.advance(model.lastTime + 100);
    assert.equal(model.judge.recovery.previous, 2);
    assert.equal(model.judge.recovery.start, 3);
    assert.equal(model.score.correct, 0);
    app.element('autoRetry').checked = true;
    app.element('demo').onclick();
    app.run('lastTime=100;');
    for (const note of app.run('traditionalSong.notes.slice(0,2)')) {
        app.context.target = note;
        app.run('while(beat<target.at)advanceTo(lastTime+100);play(target.m,lastTime);');
    }
    app.run('while(traditionalJudge.epoch===0)advanceTo(lastTime+100);');
    assert.equal(app.run('traditionalJudge.recovery.start'), 3);
    assert.equal(app.run('correct'), 0);
});

test('Wait mode accepts either order at one timestamp and ignores the timed retry option', () => {
    const app = loadGame();
    const model = app.run('new ModernSession({mode:"wait",retry:true,input:"touch"})');
    model.queue = [
        { m: 60, at: 3, result: null },
        { m: 64, at: 3, result: null },
        { m: 62, at: 4, result: null }
    ];
    model.nextBeat = 100;
    model.lastTime = 100;
    model.beat = 3;
    assert.equal(model.press(64, 100).kind, 'correct');
    assert.equal(model.press(60, 100).kind, 'correct');
    assert.equal(model.judge.epoch, 0);
    model.advance(20000);
    assert.equal(model.score.missed, 0);
    app.element('mode').value = 'wait';
    app.element('autoRetry').checked = true;
    app.run(
        `game=true;lastTime=100;nextBeat=100;beat=3;queue=[60,64].map(m=>({m,at:3,clef:'treble',spell:spelling(m),result:null}));`
    );
    assert.equal(app.run('play(64,100)'), true);
    assert.equal(app.run('play(60,100)'), true);
    assert.equal(app.run('traditionalJudge.epoch'), 0);
});

test('Timed mode with retry off continues indefinitely through misses with a bounded stream', () => {
    const app = loadGame();
    const model = app.run(
        'new ModernSession({mode:"timed",retry:false,input:"touch",tempo:180,density:2})'
    );
    for (let time = 100; time <= 300000; time += 100) model.advance(time);
    assert.ok(model.score.missed > 1000);
    assert.ok(model.beat > 800);
    assert.equal(model.judge.epoch, 0);
    assert.equal(model.judge.recovery, null);
    assert.ok(model.queue.length < 32);
});

test('native microphone detection can resolve a held retry in both complete game loops', async () => {
    for (const modern of [false, true]) {
        const bridge = fakeBridge(),
            app = loadGame(bridge);
        app.run('Math.random=()=>0;');
        app.element('autoRetry').checked = true;
        if (modern) await app.run('ModernPractice.start()');
        else await app.run('startMic()');
        const stops = bridge.stops,
            starts = bridge.starts;
        for (let time = 100; time <= 4100; time += 20) {
            bridge.packet = quietPianoPacket(time, 0);
            app.frame(time);
        }
        assert.equal(Number(app.element(modern ? 'modernMissed' : 'missed').textContent), 1);
        for (let time = 4120; time <= 4240; time += 20) {
            bridge.packet = quietPianoPacket(time, 0.00012, 60);
            app.frame(time);
        }
        assert.equal(Number(app.element(modern ? 'modernCorrect' : 'correct').textContent), 1);
        assert.equal(Number(app.element(modern ? 'modernWrong' : 'wrong').textContent), 0);
        assert.equal(bridge.starts, starts);
        assert.equal(bridge.stops, stops);
        app.run(modern ? 'ModernPractice.stop()' : 'leaveTraditional()');
    }
});
