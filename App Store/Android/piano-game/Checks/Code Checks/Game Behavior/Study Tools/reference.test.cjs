const assert = require('node:assert/strict');
const test = require('node:test');
const { loadGame, keyboardKey } = require('../Test Helpers/browser-harness.cjs');
const { fakeBridge } = require('../Test Helpers/audio-fixtures.cjs');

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
    for (const id of [
        'flashcardScreen',
        'noteCardScreen',
        'noteGuideScreen',
        'gameScreen',
        'pauseScreen'
    ]) {
        assert.equal(app.element(id).hidden, true);
    }
});

test('guide filters include both clefs, sharps and flats without changing game settings', () => {
    const app = loadGame();
    app.element('openNoteGuide').onclick();
    const studyHands = app.document.querySelectorAll('[data-study-hand]');
    studyHands.find((button) => button.dataset.studyHand === 'bass').onclick();
    const bass = app.element('guideNotes').children;
    assert.equal(bass.length, 1);
    assert.match(bass[0].children[0].textContent, /Bass/);
    const bassCards = bass[0].children[1].children;
    assert.equal(bassCards.length, 5);
    assert.match(bassCards[0].innerHTML, /<strong>C2<\/strong>/);
    assert.match(bassCards.at(-1).innerHTML, /<strong>G2<\/strong>/);
    studyHands.find((button) => button.dataset.studyHand === 'both').onclick();
    assert.equal(app.element('guideNotes').children.length, 2);
    const accidentalToggle = app.document.querySelectorAll('[data-study-acc]')[0];
    accidentalToggle.checked = true;
    accidentalToggle.onchange();
    const trebleCards = app.element('guideNotes').children[0].children[1].children;
    const labels = trebleCards.map((card) => card.innerHTML).join('');
    assert.match(labels, /<strong>C♯3<\/strong>/);
    assert.match(labels, /<strong>D♭3<\/strong>/);
    assert.equal(app.run('hand'), 'treble');
    assert.equal(app.element('acc').value, 'natural');
});

test('Flashcards opens ordered right and left hand rows with names already visible', () => {
    const app = loadGame();
    app.element('openFlashcards').onclick();
    assert.equal(app.element('flashcardScreen').hidden, false);
    const hands = app.element('handCards').children;
    assert.deepEqual(
        hands.map((hand) => hand.dataset.hand),
        ['treble', 'bass']
    );
    assert.equal(hands[0].children[0].children[0].textContent, 'Right hand');
    assert.equal(hands[1].children[0].children[0].textContent, 'Left hand');
    assert.deepEqual(
        hands[0].children[1].children.map((button) => Number(button.dataset.midi)),
        [60, 62, 64, 65, 67]
    );
    assert.deepEqual(
        hands[1].children[1].children.map((button) => Number(button.dataset.midi)),
        [48, 50, 52, 53, 55]
    );
    for (const [index, letter] of ['C', 'D', 'E', 'F', 'G'].entries()) {
        assert.match(
            hands[0].children[1].children[index].innerHTML,
            new RegExp(`<strong>${letter}</strong>`)
        );
        assert.match(
            hands[1].children[1].children[index].innerHTML,
            new RegExp(`<strong>${letter}</strong>`)
        );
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

test('staff reference names all five lines and four spaces in both clefs correctly', () => {
    const app = loadGame();
    const lines = { treble: [64, 67, 71, 74, 77], bass: [43, 47, 50, 53, 57] };
    const spaces = { treble: [65, 69, 72, 76], bass: [45, 48, 52, 55] };
    for (const clef of ['treble', 'bass']) {
        lines[clef].forEach((m, i) => {
            assert.equal(
                app.run(`studyNoteInfo({m:${m},clef:'${clef}',spell:spelling(${m})}).position`),
                i * 2
            );
        });
        spaces[clef].forEach((m, i) => {
            assert.equal(
                app.run(`studyNoteInfo({m:${m},clef:'${clef}',spell:spelling(${m})}).position`),
                i * 2 + 1
            );
        });
    }
    assert.match(
        app.run("studyNoteInfo({m:60,clef:'treble',spell:spelling(60)}).location"),
        /ledger line below/
    );
    assert.match(
        app.run("studyNoteInfo({m:60,clef:'bass',spell:spelling(60)}).location"),
        /ledger line above/
    );
    assert.equal(
        app.run("studyNoteInfo({m:60,clef:'treble',spell:spelling(60)}).spoken"),
        'Middle C · octave 3'
    );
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
    const lowestHead = Math.max(
        ...[...svg.matchAll(/<ellipse[^>]+cy="([0-9.]+)"/g)].map((match) => Number(match[1]))
    );
    const label = Number(svg.match(/<text[^>]+y="([0-9.]+)"/)[1]);
    assert.ok(label >= lowestHead + 28);
});

test('flashcards cancel a pending microphone request and ignore its late answer', async () => {
    const bridge = fakeBridge();
    bridge.start = function () {
        this.state = 'starting';
    };
    const app = loadGame(bridge);
    const request = app.run('startMic()');
    app.element('openFlashcards').onclick();
    bridge.state = 'ready';
    await request;
    assert.equal(app.element('flashcardScreen').hidden, false);
    assert.equal(app.run('game || mic || starting'), false);
});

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

test('piano key tap and keyboard activation enlarge the exact note without adding microphone access', () => {
    const app = loadGame();
    app.element('openFlashcards').onclick();
    const rightKeyboard = app.element('handCards').children[0].children[3];
    const target = { closest: () => ({ dataset: { keyMidi: '60' } }) };
    rightKeyboard.onclick({ type: 'click', target });
    assert.equal(app.element('noteCardTitle').textContent, 'Right hand · C3');
    assert.equal(app.element('flashWords').textContent, 'Middle C · octave 3');
    assert.equal(app.run('mic || starting'), false);
    app.element('flashBack').onclick();
    const leftKeyboard = app.element('handCards').children[1].children[3];
    leftKeyboard.onkeydown({
        type: 'keydown',
        key: 'Enter',
        target: { closest: () => ({ dataset: { keyMidi: '48' } }) }
    });
    assert.equal(app.element('noteCardTitle').textContent, 'Left hand · C2');
    assert.match(app.element('flashKeyboard').innerHTML, /data-key-note="48" data-clef="bass"/);
});
