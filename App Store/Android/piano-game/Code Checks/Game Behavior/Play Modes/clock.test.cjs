const assert = require('node:assert/strict');
const test = require('node:test');
const { loadGame } = require('../Test Helpers/browser-harness.cjs');

test('older frame timestamps cannot advance either practice clock twice', () => {
    const app = loadGame();
    app.run('game=true;beat=0;lastTime=100;advanceTo(90);advanceTo(100);');
    assert.equal(app.run('beat'), 0);
    assert.equal(app.run('lastTime'), 100);
    app.run('advanceTo(200);');
    assert.equal(app.run('beat'), 0.125);

    const model = app.run('new ModernSession({input:"touch"})');
    model.lastTime = 100;
    model.advance(90);
    model.advance(100);
    assert.equal(model.beat, 0);
    assert.equal(model.lastTime, 100);
    model.advance(200);
    assert.equal(model.beat, 0.125);
});

test('a tempo change with an older timestamp does not create extra elapsed time', () => {
    const app = loadGame();
    app.run('game=true;beat=0;lastTime=100;setPracticeTempo(150,90);advanceTo(100);');
    assert.equal(app.run('beat'), 0);
    app.run('advanceTo(200);');
    assert.equal(app.run('beat'), 0.25);

    const model = app.run('new ModernSession({input:"touch"})');
    model.lastTime = 100;
    model.setTempo(150, 90);
    model.advance(100);
    assert.equal(model.beat, 0);
    model.advance(200);
    assert.equal(model.beat, 0.25);
});

test('rewinding cannot move the observed clock backwards', () => {
    const app = loadGame();
    app.run(`game=true;lastTime=200;beat=4;nextBeat=100;
        queue=[{m:60,at:3,clef:'treble',spell:spelling(60),result:null}];
        rewindTraditional(queue[0],100);var retryStart=beat;advanceTo(200);`);
    assert.equal(app.run('lastTime'), 200);
    assert.equal(app.run('beat'), app.run('retryStart'));

    const model = app.run('new ModernSession({input:"touch",retry:true})');
    model.lastTime = 200;
    model.beat = 4;
    const note = { m: 60, at: 3, result: null };
    model.queue = [note];
    model.nextBeat = 100;
    model.rewind(note, 100);
    const start = model.beat;
    model.advance(200);
    assert.equal(model.lastTime, 200);
    assert.equal(model.beat, start);
});
