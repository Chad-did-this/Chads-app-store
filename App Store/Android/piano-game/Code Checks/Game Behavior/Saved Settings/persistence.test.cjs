const assert = require('node:assert/strict');
const test = require('node:test');
const { loadGame } = require('../Test Helpers/browser-harness.cjs');
const { fakeBridge } = require('../Test Helpers/audio-fixtures.cjs');

function storage() {
    const values = new Map();
    return { getItem: (key) => values.get(key), setItem: (key, value) => values.set(key, value) };
}

test('a fresh app defaults to Both Hands without preloading a song', () => {
    const app = loadGame(undefined, { hand: null });
    assert.equal(app.run('hand'), 'both');
    assert.equal(app.run('SongBook.current()'), null);
    assert.equal(app.element('practiceSource').value, 'random');
    assert.equal(
        app.document.querySelectorAll('[data-clef]').find((b) => b.dataset.clef === 'both')[
            'aria-pressed'
        ],
        'true'
    );
});

test('the same saved settings return after app restart in both practice views', async () => {
    const saved = storage();
    const app = loadGame(undefined, { storage: saved, hand: null });
    for (const [id, value] of Object.entries({
        mode: 'wait',
        range: 'extended',
        acc: 'all',
        density: '2',
        micSensitivity: 'normal',
        practiceInput: 'touch',
        middleCLabel: '4',
        rightStartingC: '72',
        leftStartingC: '36'
    })) {
        app.element(id).value = value;
        app.element(id).onchange();
    }
    app.element('hintToggle').checked = false;
    app.element('hintToggle').onchange();
    app.element('bpm').value = '135';
    app.element('bpm').oninput();
    app.document
        .querySelectorAll('[data-clef]')
        .find((b) => b.dataset.clef === 'bass')
        .onclick();
    const reopened = loadGame(undefined, { storage: saved, hand: null });
    assert.equal(reopened.run('hand'), 'bass');
    assert.equal(reopened.run('bpm()'), 135);
    assert.equal(reopened.element('hintToggle').checked, false);
    assert.equal(reopened.element('rightStartingC').value, '72');
    assert.equal(reopened.element('leftStartingC').value, '36');
    assert.equal(reopened.element('micSensitivity').value, 'normal');
    assert.equal(reopened.element('autoRetry').disabled, true);
    await reopened.element('chooseModern').onclick();
    assert.equal(
        JSON.stringify(reopened.run('ModernPractice.getSettings()')),
        JSON.stringify({ hand: 'bass', range: 'extended', accidentals: 'all' })
    );
    reopened.element('modernHome').onclick();
    await reopened.element('chooseTraditional').onclick();
    assert.equal(
        reopened.run('waitMode() && hand==="bass" && step()===.5 && !hinting && !mic'),
        true
    );
});

test('settings show which choices apply to loaded songs and restore retry when leaving Wait mode', () => {
    const app = loadGame();
    app.element('mode').value = 'wait';
    app.element('mode').onchange();
    assert.equal(app.element('autoRetry').disabled, true);
    app.element('mode').value = 'timed';
    app.element('mode').onchange();
    assert.equal(app.element('autoRetry').disabled, false);
    app.run('SongBook.load("0,C4,.3,right");');
    for (const id of ['density', 'range', 'acc']) assert.equal(app.element(id).disabled, true);
    assert.equal(app.element('rightStartingC').disabled, false);
    app.element('practiceSource').value = 'random';
    app.element('practiceSource').onchange();
    for (const id of ['density', 'range', 'acc']) assert.equal(app.element(id).disabled, false);
});

test('guide filters are saved with the shared Settings page', () => {
    const saved = storage();
    const app = loadGame(undefined, { storage: saved, hand: null });
    app.document
        .querySelectorAll('[data-study-hand]')
        .find((b) => b.dataset.studyHand === 'bass')
        .onclick();
    const range = app.document.querySelectorAll('[data-study-range]')[0];
    range.value = 'extended';
    range.onchange();
    const accidentals = app.document.querySelectorAll('[data-study-acc]')[0];
    accidentals.checked = true;
    accidentals.onchange();
    const reopened = loadGame(undefined, { storage: saved, hand: null });
    assert.equal(
        JSON.stringify(reopened.run('NoteStudy.getFilters()')),
        JSON.stringify({ hand: 'bass', range: 'extended', accidentals: 'all' })
    );
});

test('corrupt saved settings cannot inject invalid ranges, pitches or tempo into either game', () => {
    const saved = storage();
    saved.setItem(
        'piano-settings-v1',
        JSON.stringify({
            hand: 'bad',
            bpm: 'Infinity',
            range: 'bad',
            density: '0',
            rightStartingC: '9999',
            guide: { hand: 'bad' }
        })
    );
    const app = loadGame(undefined, { storage: saved, hand: null });
    assert.equal(app.run('hand'), 'both');
    assert.equal(app.run('bpm()'), 75);
    assert.equal(app.element('range').value, 'beginner');
    assert.equal(app.element('density').value, '1');
    assert.equal(app.run('beginnerRoots.treble'), 60);
});

test('Loaded song without a file opens Record instead of silently starting endless notes', async () => {
    const app = loadGame();
    app.element('practiceSource').value = 'song';
    await app.element('chooseModern').onclick();
    assert.equal(app.element('songsScreen').hidden, false);
    assert.equal(app.run('game || mic || starting'), false);
    assert.equal(app.run('ModernPractice.getSettings()'), null);
    assert.match(app.element('songStatus').textContent, /Load a song/);
    app.element('demo').onclick();
    assert.equal(app.run('game'), false);
});

test('returning Home releases animation loops in every practice view', async () => {
    const app = loadGame();
    assert.equal(app.activeFrames(), 0);
    app.element('practiceInput').value = 'touch';
    for (let i = 0; i < 10; i++) {
        await app.element('chooseTraditional').onclick();
        assert.equal(app.activeFrames(), 1);
        app.element('gameHome').onclick();
        assert.equal(app.activeFrames(), 0);
        await app.element('chooseModern').onclick();
        assert.equal(app.activeFrames(), 1);
        app.element('modernHome').onclick();
        assert.equal(app.activeFrames(), 0);
    }
});

test('entering study from Modern cannot leave a hidden practice loop running', async () => {
    const app = loadGame();
    app.element('practiceInput').value = 'touch';
    await app.element('chooseModern').onclick();
    app.run('NoteStudy.openGuide("modernScreen");');
    assert.equal(app.run('ModernPractice.getSettings()'), null);
    assert.equal(app.activeFrames(), 0);
    assert.equal(app.element('noteGuideScreen').hidden, false);
    app.element('guideBack').onclick();
    assert.equal(app.element('home').hidden, false);
});

test('opening Settings cancels a microphone startup before its late result can open practice', async () => {
    const bridge = fakeBridge();
    bridge.start = function () {
        this.state = 'starting';
        this.starts++;
    };
    const app = loadGame(bridge);
    const pending = app.element('chooseTraditional').onclick();
    app.element('openSettings').onclick();
    bridge.state = 'ready';
    await pending;
    assert.equal(app.element('settings').hidden, false);
    assert.equal(app.element('gameScreen').hidden, true);
    assert.equal(app.run('game || mic || starting'), false);
    assert.equal(app.activeFrames(), 0);
    assert.equal(app.element('start').disabled, false);
    assert.ok(bridge.stops > 0);
});

test('entering Settings releases an active practice or recording session', async () => {
    for (const start of ['startMic()', 'ModernPractice.start()', 'SongBook.record()']) {
        const bridge = fakeBridge();
        const app = loadGame(bridge);
        await app.run(start);
        assert.equal(app.activeFrames(), 1);
        app.element('openSettings').onclick();
        assert.equal(app.element('settings').hidden, false);
        assert.equal(app.run('game || mic || starting'), false);
        assert.equal(app.run('ModernPractice.getSettings()'), null);
        assert.equal(app.activeFrames(), 0);
        assert.equal(bridge.state, 'stopped');
    }
});

test('objects in saved controls and tempo cannot interrupt startup', () => {
    for (const id of ['density', 'range', 'practiceSource', 'rightStartingC', 'bpm']) {
        const saved = storage();
        saved.setItem(
            'piano-settings-v1',
            JSON.stringify({
                [id]: { toString: null, valueOf: null },
                hand: 'both'
            })
        );
        const app = loadGame(undefined, { storage: saved, hand: null });
        assert.equal(app.run('hand'), 'both');
        assert.equal(app.run('bpm()'), 75);
        assert.ok(app.run('queue.length') > 0);
        assert.equal(app.element('practiceSource').value, 'random');
        assert.equal(app.run('step()'), 1);
    }
});

test('failed settings writes stay visible and do not discard the current choices', () => {
    let value = '';
    const saved = {
        getItem: () => null,
        setItem() {
            throw new Error('Storage full');
        }
    };
    const app = loadGame(undefined, { storage: saved });
    app.element('bpm').value = '110';
    app.element('bpm').oninput();
    assert.equal(app.run('bpm()'), 110);
    assert.equal(app.element('settingsSaveStatus').hidden, false);
    assert.match(app.element('settingsSaveStatus').textContent, /could not save/i);
    saved.setItem = (key, text) => {
        value = text;
    };
    app.element('bpm').value = '115';
    app.element('bpm').oninput();
    assert.equal(JSON.parse(value).bpm, '115');
    assert.equal(app.element('settingsSaveStatus').hidden, true);
});
