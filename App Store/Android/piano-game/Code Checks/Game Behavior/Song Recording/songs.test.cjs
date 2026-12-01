const assert = require('node:assert/strict');
const test = require('node:test');
const { loadGame } = require('../Test Helpers/browser-harness.cjs');
const { fakeBridge, keyboardRecording } = require('../Test Helpers/audio-fixtures.cjs');

const sample =
    'PIANO_SONG 1\ntitle=My song\nbpm=120\nmiddleC=C3\n# start_seconds,note,duration_seconds,hand\n0.000,C3,0.4,right\n0.500,D3,0.3,right\n1.000,F#2,0.6,left\n';

test('song TXT round-trips times, durations, hands, accidentals and middle-C naming', () => {
    const app = loadGame();
    app.context.songText = sample;
    app.run('var parsedSong=SongText.parse(songText);');
    assert.equal(app.run('JSON.stringify(parsedSong.notes.map(note=>note.m))'), '[60,62,54]');
    assert.equal(
        app.run('SongText.stringify(parsedSong)'),
        sample
            .replace('0.4,right', '0.400,right')
            .replace('0.3,right', '0.300,right')
            .replace('0.6,left', '0.600,left')
    );
    assert.equal(
        app.run('JSON.stringify(SongText.parse(SongText.stringify(parsedSong)))'),
        app.run('JSON.stringify(parsedSong)')
    );
    assert.equal(app.run("SongText.parse('0,C4,1').notes[0].m"), 60);
    assert.equal(app.run("SongText.parse('middleC=C3\\n0,Db3,1').notes[0].m"), 61);
});

test('bad TXT never replaces the loaded song, and text stays out of HTML', () => {
    const app = loadGame();
    app.context.songText = sample.replace('My song', '<script>alert(1)</script>');
    app.run('SongBook.load(songText)');
    assert.equal(app.element('songTitle').textContent, '<script>alert(1)</script>');
    for (const text of [
        '',
        '0,C3,0',
        '-1,C3,1',
        'Infinity,C3,1',
        '0,Q3,1',
        '0,C3,1,alien',
        'bpm=0\n0,C3,1',
        'middleC=C9\n0,C3,1',
        '0,60,1\n0,60,2'
    ]) {
        app.context.invalidSong = text;
        assert.throws(() => app.run('SongBook.load(invalidSong)'));
        assert.equal(app.run('SongBook.current().notes.length'), 3);
    }
});

test('the same song drives both views, honors hands and keeps pitch independent of display labels', async () => {
    const app = loadGame();
    app.context.songText = sample;
    app.run('SongBook.load(songText);setPracticeHand("both");');
    app.element('practiceInput').value = 'touch';
    app.element('practiceSong').onclick();
    await app.element('chooseTraditional').onclick();
    const traditional = app.run(
        'JSON.stringify(queue.map(({m,at,duration,clef})=>({m,at,duration,clef})))'
    );
    assert.equal(app.run('queue[1].at-queue[0].at'), 1);
    assert.deepEqual(
        app.element('testkeys').children.map((key) => key.textContent),
        ['F♯2', 'C3', 'D3']
    );
    app.element('gameHome').onclick();
    await app.element('chooseModern').onclick();
    assert.equal(app.element('modernLegend').textContent, 'My song');
    const modern = app.run('new ModernSession({...practiceOptions(),input:"touch"})');
    assert.equal(
        JSON.stringify(
            modern.queue.map(({ m, at, duration, clef }) => ({ m, at, duration, clef }))
        ),
        traditional
    );
    const note = modern.queue[0];
    assert.equal(modern.barBounds(note).length, note.duration * modern.fallLayout.scale);
    app.element('modernHome').onclick();
    app.element('middleCLabel').value = '4';
    app.element('middleCLabel').onchange();
    assert.equal(app.run('SongBook.current().notes[0].m'), 60);
    assert.equal(app.run('nameOf(SongBook.current().notes[0].m)'), 'C4');
});

test('recording keeps the first onset, repeated keys and estimated releases, then exports a reusable song', () => {
    const app = loadGame();
    const recorder = app.run('new SongRecorder({bpm:90,middleC:3})');
    recorder.observe({ midi: 60, clear: true }, 1000, 950);
    recorder.observe({ midi: null, clear: true }, 1200, 950);
    recorder.observe({ midi: null, clear: false }, 1340, 950);
    recorder.observe({ midi: 60, clear: true }, 1600, 1550);
    recorder.observe({ midi: 62, clear: true }, 2000, 1950);
    recorder.observe({ midi: null, clear: true }, 2200, 1950);
    const song = recorder.stop(2250);
    assert.deepEqual(
        Array.from(song.notes, (n) => [n.m, n.start, n.duration]),
        [
            [60, 0, 0.25],
            [60, 0.6, 0.4],
            [62, 1, 0.25]
        ]
    );
    app.context.recordedSong = song;
    assert.equal(app.run('SongText.parse(SongText.stringify(recordedSong)).notes.length'), 3);
});

test('Record uses native microphone input, saves detected notes, releases input and starts song practice', async () => {
    const bridge = fakeBridge();
    const app = loadGame(bridge);
    app.element('openSongs').onclick();
    assert.equal(app.element('songsScreen').hidden, false);
    await app.element('recordSong').onclick();
    assert.equal(bridge.starts, 1);
    const audio = keyboardRecording(
        [
            { m: 60, time: 0.3, duration: 0.15 },
            { m: 62, time: 0.9, duration: 0.15 }
        ],
        { amplitude: 0.01, hiss: 0.00001, length: 1.7 }
    );
    for (let time = 100; time < 1700; time += 20) {
        bridge.packet = audio.packet(time, (time - 100) / 1000);
        app.frame(time);
    }
    app.element('stopSongRecording').onclick();
    assert.equal(bridge.state, 'stopped');
    assert.equal(app.run('JSON.stringify(SongBook.current().notes.map(n=>n.m))'), '[60,62]');
    assert.equal(app.element('practiceSource').value, 'song');
    app.element('practiceSong').onclick();
    assert.equal(app.element('modeChooser').hidden, false);
    app.element('practiceInput').value = 'touch';
    await app.element('chooseTraditional').onclick();
    assert.equal(app.run('queue[0].m'), 60);
    assert.equal(app.run('queue[1].m'), 62);
});

test('backgrounding stops recording and cancelled permission cannot reopen it', async () => {
    const bridge = fakeBridge();
    bridge.start = function () {
        this.state = 'starting';
        this.starts++;
    };
    const app = loadGame(bridge);
    const pending = app.element('recordSong').onclick();
    app.element('songsHome').onclick();
    bridge.state = 'ready';
    await pending;
    assert.equal(app.element('home').hidden, false);
    assert.equal(app.element('recordSong').disabled, false);
    assert.equal(app.element('stopSongRecording').disabled, true);
});

test('file actions use the Android song bridge and surface import and save results', () => {
    const app = loadGame();
    let loads = 0;
    let saved = '';
    let loadRequest;
    let saveRequest;
    app.context.AndroidSongs = {
        load(requestId) {
            loads++;
            loadRequest = requestId;
        },
        save(text, requestId) {
            saved = text;
            saveRequest = requestId;
        }
    };
    app.element('openSongs').onclick();
    app.element('loadSong').onclick();
    assert.equal(loads, 1);
    assert.equal(typeof loadRequest, 'string');
    app.events['piano-song-file']({ detail: { text: sample, requestId: loadRequest } });
    app.element('saveSong').onclick();
    assert.match(saved, /middleC=C3/);
    assert.equal(typeof saveRequest, 'string');
    app.events['piano-song-file']({ detail: { saved: true, requestId: saveRequest } });
    assert.equal(app.element('songStatus').textContent, 'Song TXT saved.');
    app.element('loadSong').onclick();
    app.events['piano-song-file']({ detail: { cancelled: true, requestId: loadRequest } });
    assert.match(app.element('songStatus').textContent, /still in the app/);
});

test('the latest song survives a new app instance using local storage', () => {
    const values = new Map();
    const storage = {
        getItem: (key) => values.get(key),
        setItem: (key, value) => values.set(key, value)
    };
    const first = loadGame(undefined, { storage });
    first.context.songText = sample;
    first.run('SongBook.load(songText)');
    const second = loadGame(undefined, { storage });
    second.element('openSongs').onclick();
    assert.equal(second.run('SongBook.current().notes.length'), 3);
    assert.equal(second.element('songTitle').textContent, 'My song');
    assert.equal(second.element('practiceSong').disabled, false);
});

test('another pitch between duplicate key onsets cannot bypass song validation', () => {
    const app = loadGame();
    assert.throws(
        () => app.run('SongText.parse("0,C4,.1\\n0.0004,D4,.1\\n0.0005,C4,.1")'),
        /same key is listed twice/
    );
    assert.equal(app.run('SongText.parse("0,C4,.1\\n0,D4,.1\\n0.002,C4,.1").notes.length'), 3);
});

test('recordings stopped at the one-hour limit still export and reload', () => {
    for (const finalInput of [
        { midi: 64, clear: true },
        { midi: null, clear: true }
    ]) {
        const app = loadGame();
        const recorder = app.run('new SongRecorder()');
        recorder.observe({ midi: 60, clear: true }, 1000, 1000);
        recorder.observe({ midi: 62, clear: true }, 3600950, 3600900);
        assert.throws(() => recorder.observe(finalInput, 3601100, 3601050), /reached one hour/);
        const song = recorder.stop(3601150);
        app.context.boundarySong = song;
        const restored = app.run('SongText.parse(SongText.stringify(boundarySong))');
        assert.deepEqual(
            Array.from(restored.notes, (note) => note.m),
            [60, 62]
        );
        for (const note of restored.notes) {
            assert.ok(note.start + note.duration <= 3600);
        }
    }
});

test('millisecond TXT formatting preserves valid notes at the end of an hour', () => {
    const app = loadGame();
    app.run('var edgeSong=SongText.parse("3599.9985,C4,0.0015");');
    const restored = app.run('SongText.parse(SongText.stringify(edgeSong))');
    assert.equal(restored.notes.length, 1);
    assert.ok(restored.notes[0].start + restored.notes[0].duration <= 3600);
    assert.throws(() => app.run('SongText.parse("0,C4,0.0001")'), /duration/);
});

test('a failed local song save cannot be replaced by a success message', () => {
    const storage = {
        getItem: () => null,
        setItem() {
            throw new Error('Storage full');
        }
    };
    const app = loadGame(undefined, { storage });
    app.run('SongBook.load("0,C4,.2,right");');
    assert.equal(app.run('SongBook.current().notes.length'), 1);
    assert.match(app.element('songStatus').textContent, /could not.*save/i);
    assert.match(app.element('songStatus').textContent, /TXT/);
});

test('recording uses the chosen hand and its own title and tempo', async () => {
    const bridge = fakeBridge();
    const storage = {
        getItem: () => null,
        setItem() {
            throw new Error('Storage full');
        }
    };
    const app = loadGame(bridge, { storage });
    app.run(
        'SongBook.load("title=Previous song\\nbpm=120\\n0,C4,.2,right");setPracticeHand("bass");setPracticeTempo(90);'
    );
    await app.element('recordSong').onclick();
    assert.equal(app.element('songTitle').textContent, 'My recording');
    assert.match(app.element('songSummary').textContent, /90 BPM/);
    const audio = keyboardRecording([{ m: 72, time: 0.15, duration: 0.2 }], {
        amplitude: 0.01,
        hiss: 0.000001,
        length: 0.8
    });
    for (let time = 100; time <= 850; time += 20) {
        bridge.packet = audio.packet(time, (time - 100) / 1000);
        app.frame(time);
    }
    app.element('stopSongRecording').onclick();
    assert.equal(app.run('SongBook.current().notes.length'), 1);
    assert.equal(app.run('SongBook.current().notes[0].clef'), 'bass');
    assert.equal(app.run('SongBook.canPractice()'), true);
    assert.match(app.element('songStatus').textContent, /could not.*save/i);
});

test('a right-hand recording can contain low keys and Both Hands keeps its pitch estimate', () => {
    const app = loadGame();
    const right = app.run('new SongRecorder({hand:"treble"})');
    right.observe({ midi: 48, clear: true }, 1000, 950);
    assert.equal(right.stop(1100).notes[0].clef, 'treble');
    const both = app.run('new SongRecorder({hand:"both"})');
    both.observe({ midi: 48, clear: true }, 1000, 950);
    both.observe({ midi: 72, clear: true }, 1300, 1250);
    assert.deepEqual(
        Array.from(both.stop(1400).notes, (note) => note.clef),
        ['bass', 'treble']
    );
});

test('distinct one-millisecond onsets remain valid after TXT export and reload', () => {
    const app = loadGame();
    app.context.millisecondSong = Array.from({ length: 1000 }, (_, index) =>
        [(index / 1000).toFixed(3), 'C4', '0.001', 'right'].join(',')
    ).join('\n');
    assert.equal(
        app.run('SongText.parse(SongText.stringify(SongText.parse(millisecondSong))).notes.length'),
        1000
    );
    assert.throws(
        () => app.run('SongText.parse("0.0005000000001,C4,.1\\n0.0014999999999,C4,.1")'),
        /same key is listed twice/
    );
});

test('a last-clear timestamp of zero remains valid when recording stops', () => {
    const app = loadGame();
    const recorder = app.run('new SongRecorder()');
    recorder.observe({ midi: 60, clear: true }, 0, 0);
    recorder.observe({ midi: null, clear: false }, 40, 0);
    assert.equal(recorder.stop(60).notes[0].duration, 0.001);
});

test('Unicode title limits preserve whole characters through UTF-8 saving and reloading', () => {
    const app = loadGame();
    for (const title of ['A'.repeat(119) + '🎹', '🎹'.repeat(120)]) {
        app.context.titleSong = 'title=' + title + '\n0,C4,.2,right';
        app.run('var unicodeSong=SongText.parse(titleSong);');
        assert.equal(app.run('unicodeSong.title'), title);
        const saved = app.run('SongText.stringify(unicodeSong)');
        app.context.utf8Song = Buffer.from(saved, 'utf8').toString('utf8');
        assert.equal(app.run('SongText.parse(utf8Song).title'), title);
    }
});

test('3000 generated valid songs preserve pitch, hand and metadata through UTF-8 round trips', () => {
    const app = loadGame();
    for (let index = 0; index < 3000; index++) {
        const section = ['', '[Right Hand]', '[Left Hand]', '[Both Hands]'][index % 4];
        const hand =
            section === '[Right Hand]'
                ? 'right'
                : section === '[Left Hand]'
                  ? 'left'
                  : index % 2
                    ? 'left'
                    : 'right';
        const midi = 21 + (index % 88);
        const start = (index * 1.200000000000001) % 3599;
        const duration = 0.001 + (index % 100) / 1000;
        const bpm = 30 + (index % 151);
        const middleC = index % 2 ? 3 : 4;
        app.context.generatedSong = [
            'title=Generated ' + index + ' 🎹',
            'bpm=' + bpm,
            'middleC=C' + middleC,
            section,
            [start, midi, duration, hand].join(',')
        ].join('\n');
        const original = app.run('SongText.parse(generatedSong)');
        app.context.originalSong = original;
        const saved = app.run('SongText.stringify(originalSong)');
        app.context.utf8Song = Buffer.from(saved, 'utf8').toString('utf8');
        const restored = app.run('SongText.parse(utf8Song)');
        assert.equal(restored.title, original.title);
        assert.equal(restored.bpm, bpm);
        assert.equal(restored.middleC, middleC);
        assert.equal(restored.notes.length, 1);
        assert.equal(restored.notes[0].m, midi);
        assert.equal(restored.notes[0].clef, hand === 'left' ? 'bass' : 'treble');
        assert.ok(Math.abs(restored.notes[0].start - start) <= 0.001);
        assert.ok(Math.abs(restored.notes[0].duration - duration) <= 0.001);
    }
});
