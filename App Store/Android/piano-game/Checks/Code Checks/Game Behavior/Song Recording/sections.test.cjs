const assert = require('node:assert/strict');
const test = require('node:test');
const { loadGame } = require('../Test Helpers/browser-harness.cjs');

const text = `PIANO_SONG 2
title=Three hand sections
bpm=75
middleC=C3

[Right Hand]
0.000,C3,0.400,right
0.800,D3,0.400,right

[Left Hand]
0.000,C2,0.400,left
0.800,D2,0.400,left

[Both Hands]
0.000,C3,0.400,right
0.800,D2,0.400,left
`;

test('one TXT keeps three independent hand sections through export and reload', () => {
    const app = loadGame();
    app.context.sectionText = text;
    app.run('var sectionSong=SongText.parse(sectionText);');
    assert.equal(app.run('Object.keys(sectionSong.sections).length'), 3);
    assert.equal(app.run('sectionSong.sections.treble.length'), 2);
    assert.equal(app.run('sectionSong.sections.bass.length'), 2);
    assert.equal(app.run('sectionSong.sections.both.length'), 2);
    assert.equal(
        app.run('JSON.stringify(SongText.parse(SongText.stringify(sectionSong)))'),
        app.run('JSON.stringify(sectionSong)')
    );
    assert.match(
        app.run('SongText.stringify(sectionSong)'),
        /\[Right Hand\][\s\S]+\[Left Hand\][\s\S]+\[Both Hands\]/
    );
});

test('a single-hand section supplies the optional hand column across keyboard registers', () => {
    const app = loadGame();
    const song = app.run('SongText.parse("[Left Hand]\\n0,C4,.2\\n[Right Hand]\\n0,C2,.2")');
    assert.equal(song.sections.bass[0].clef, 'bass');
    assert.equal(song.sections.treble[0].clef, 'treble');
    assert.throws(
        () => app.run('SongText.parse("[Left Hand]\\n0,C4,.2,right")'),
        /does not match its section/
    );
});

test('hand selection chooses a full section rather than merging the three arrangements', () => {
    const app = loadGame();
    app.context.sectionText = text;
    app.run('var sectionSong=SongText.parse(sectionText);');
    for (const [hand, expected] of [
        ['treble', [60, 62]],
        ['bass', [48, 50]],
        ['both', [60, 50]]
    ]) {
        app.context.selectedHand = hand;
        assert.equal(
            app.run(
                'JSON.stringify(new SongSequence(sectionSong,selectedHand).notes.map(note=>note.m))'
            ),
            JSON.stringify(expected)
        );
    }
    app.element('middleCLabel').value = '4';
    assert.equal(app.run('SongText.notesFor(sectionSong,"bass")[0].m'), 48);
    assert.equal(app.run('nameOf(SongText.notesFor(sectionSong,"bass")[0].m)'), 'C3');
});

test('the chosen hand section plays completely in both views and both timing modes', async () => {
    for (const hand of ['treble', 'bass', 'both'])
        for (const mode of ['timed', 'wait']) {
            const app = loadGame();
            app.context.sectionText = text;
            app.context.selectedHand = hand;
            app.run('SongBook.load(sectionText);setPracticeHand(selectedHand);');
            app.element('practiceInput').value = 'touch';
            app.element('mode').value = mode;
            app.element('autoRetry').checked = true;
            await app.element('chooseTraditional').onclick();
            const notes = app.run('traditionalSong.notes.slice()');
            assert.equal(notes.length, 2);
            for (const note of notes) {
                app.context.target = note;
                assert.equal(
                    app.run('beat=target.at;lastTime=100;fill();play(target.m,100);'),
                    true
                );
            }
            assert.equal(app.run('correct'), 2);
            assert.equal(app.run('wrong+missed'), 0);
            app.element('gameHome').onclick();
            await app.element('chooseModern').onclick();
            const session = app.run('new ModernSession(practiceOptions())');
            session.lastTime = 100;
            for (const note of session.song.notes) {
                session.beat = note.at;
                session.fill();
                assert.equal(session.press(note.m, 100).kind, 'correct');
            }
            assert.equal(session.score.correct, 2);
            assert.equal(session.score.wrong + session.score.missed, 0);
            app.element('modernHome').onclick();
        }
});

test('saving and app restart preserve every section, and the preview follows the chosen hand', () => {
    const values = new Map();
    const storage = {
        getItem: (key) => values.get(key),
        setItem: (key, value) => values.set(key, value)
    };
    const app = loadGame(undefined, { storage });
    app.context.sectionText = text;
    app.run('SongBook.load(sectionText);setPracticeHand("bass");');
    app.element('openSongs').onclick();
    assert.match(app.element('songSummary').textContent, /Left Hand section/);
    assert.match(app.element('songPreview').textContent, /C2/);
    assert.doesNotMatch(app.element('songPreview').textContent, /C3/);
    let saved = '';
    app.context.AndroidSongs = { save: (value) => (saved = value) };
    app.element('saveSong').onclick();
    assert.match(saved, /\[Both Hands\]/);
    const restarted = loadGame(undefined, { storage });
    assert.equal(restarted.run('SongBook.current().sections.both[1].m'), 50);
    assert.equal(restarted.run('SongBook.current().sections.treble[1].m'), 62);
});

test('invalid or missing sections cannot replace a loaded song or silently choose another arrangement', () => {
    const app = loadGame();
    app.context.sectionText = text;
    app.run('SongBook.load(sectionText);');
    for (const bad of [
        text + '\n[Right Hand]\n0,C3,1,right',
        text.replace('[Left Hand]', '[Unknown]'),
        text.replace('0.000,C2,0.400,left', '0.000,C2,0.400,right'),
        'PIANO_SONG 2\n0,C3,1,right',
        text.replace('[Left Hand]', '[Left Hand]\n[Both Hands]')
    ]) {
        app.context.bad = bad;
        assert.throws(() => app.run('SongBook.load(bad)'));
        assert.equal(app.run('Object.keys(SongBook.current().sections).length'), 3);
    }
    app.run('SongBook.load("PIANO_SONG 2\\n[Right Hand]\\n0,C3,1,right");setPracticeHand("bass");');
    assert.equal(app.run('SongBook.canPractice()'), false);
    assert.match(app.element('songStatus').textContent, /Left Hand/);
});
