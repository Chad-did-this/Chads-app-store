const assert = require('node:assert/strict');
const test = require('node:test');
const { loadGame } = require('../Test Helpers/browser-harness.cjs');
const { fakeBridge, quietPianoPacket } = require('../Test Helpers/audio-fixtures.cjs');

test('microphone test uses native PCM and records confirmed notes without scoring', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    app.element('openMicrophoneTest').onclick();
    assert.equal(app.element('microphoneTestScreen').hidden, false);
    assert.equal(app.element('home').hidden, true);
    await app.element('microphoneTestStart').onclick();
    for (let i = 1; i <= 4; i++) {
        bridge.packet = quietPianoPacket(i, 0.1, 60);
        app.frame(100 + i * 40);
    }
    assert.equal(app.element('microphoneTestNote').textContent, 'C3');
    assert.equal(app.element('microphoneTestCount').textContent, '1 confirmed notes');
    assert.match(app.element('microphoneTestHistory').textContent, /C3   MIDI 60/);
    assert.match(app.element('microphoneTestRaw').textContent, /Hz/);
    assert.match(app.element('microphoneTestSignal').textContent, /48000 Hz/);
    app.element('microphoneTestStop').onclick();
    assert.equal(bridge.state, 'stopped');
    assert.equal(app.activeFrames(), 0);
    assert.match(app.element('microphoneTestHistory').textContent, /MIDI 60/);
    app.element('microphoneTestClear').onclick();
    assert.equal(app.element('microphoneTestCount').textContent, '0 confirmed notes');
});

test('background and Home stop test capture and cancel animation', async () => {
    for (const exit of ['home', 'background']) {
        const bridge = fakeBridge();
        const app = loadGame(bridge);
        app.element('openMicrophoneTest').onclick();
        await app.element('microphoneTestStart').onclick();
        if (exit === 'home') app.element('microphoneTestHome').onclick();
        else {
            app.document.hidden = true;
            app.events.visibilitychange();
        }
        assert.equal(bridge.state, 'stopped');
        assert.equal(app.activeFrames(), 0);
        assert.equal(app.element('microphoneTestStart').disabled, false);
    }
});

test('test stops on microphone errors and allows restarting', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    app.element('openMicrophoneTest').onclick();
    await app.element('microphoneTestStart').onclick();
    bridge.state = 'Microphone unavailable';
    app.frame(150);
    assert.match(app.element('microphoneTestStatus').textContent, /Microphone unavailable/);
    assert.equal(app.activeFrames(), 0);
    await app.element('microphoneTestStart').onclick();
    assert.equal(bridge.state, 'ready');
    app.element('microphoneTestStop').onclick();
});

test('history is bounded and preserves total count', () => {
    const app = loadGame(fakeBridge());
    assert.equal(app.run(`(() => {
        const history = new MicrophoneTestHistory();
        for (let i = 0; i < 501; i++) history.add(60, i);
        return history.total === 501 && history.events.length === 500 &&
            history.events[0].seconds === 0.001;
    })()`), true);
});
