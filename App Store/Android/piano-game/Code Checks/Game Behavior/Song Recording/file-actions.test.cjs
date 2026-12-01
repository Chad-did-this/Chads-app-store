const assert = require('node:assert/strict');
const test = require('node:test');
const { loadGame } = require('../Test Helpers/browser-harness.cjs');

function fileApp() {
    const app = loadGame();
    const requests = [];
    app.context.AndroidSongs = {
        load(requestId) {
            requests.push(requestId);
        },
        save(text, requestId) {
            requests.push(requestId);
        }
    };
    app.run('SongBook.load("title=Original\\n0,C4,.2,right");');
    app.element('openSongs').onclick();
    return { app, requests };
}

test('a file result arriving after Home cannot replace a song during practice', () => {
    const { app, requests } = fileApp();
    app.element('loadSong').onclick();
    const requestId = requests[0];
    app.element('songsHome').onclick();
    app.element('demo').onclick();
    app.events['piano-song-file']({
        detail: {
            requestId,
            text: 'title=Late result\n0,D4,.2,right'
        }
    });
    assert.equal(app.run('SongBook.current().title'), 'Original');
    assert.equal(app.run('queue[0].m'), 60);
    assert.equal(app.run('game'), true);
    assert.equal(app.element('gameScreen').hidden, false);
});

test('an older import cannot finish or overwrite a newer import', () => {
    const { app, requests } = fileApp();
    app.element('loadSong').onclick();
    const first = requests[0];
    app.element('songsHome').onclick();
    app.element('openSongs').onclick();
    app.element('loadSong').onclick();
    const second = requests[1];
    assert.equal(typeof first, 'string');
    assert.notEqual(first, second);
    app.events['piano-song-file']({
        detail: { requestId: first, text: 'title=Old\n0,D4,.2,right' }
    });
    assert.equal(app.run('SongBook.current().title'), 'Original');
    assert.equal(app.element('loadSong').disabled, true);
    app.events['piano-song-file']({
        detail: { requestId: second, text: 'title=Current\n0,E4,.2,right' }
    });
    assert.equal(app.run('SongBook.current().title'), 'Current');
    assert.equal(app.element('loadSong').disabled, false);
});

test('a pending file operation blocks conflicting controls until cancelled', () => {
    const { app, requests } = fileApp();
    app.element('loadSong').onclick();
    for (const id of ['recordSong', 'loadSong', 'saveSong', 'practiceSong']) {
        assert.equal(app.element(id).disabled, true, id);
    }
    app.element('loadSong').onclick();
    assert.equal(requests.length, 1);
    app.events['piano-song-file']({ detail: { requestId: requests[0], cancelled: true } });
    assert.equal(app.run('SongBook.current().title'), 'Original');
    for (const id of ['recordSong', 'loadSong', 'saveSong', 'practiceSong']) {
        assert.equal(app.element(id).disabled, false, id);
    }
});

test('file errors and bad imports preserve the song and release busy controls', () => {
    for (const result of [{ error: 'File could not be read' }, { text: '0,Q4,1' }]) {
        const { app, requests } = fileApp();
        app.element('loadSong').onclick();
        app.events['piano-song-file']({ detail: { requestId: requests[0], ...result } });
        assert.equal(app.run('SongBook.current().title'), 'Original');
        assert.equal(app.element('loadSong').disabled, false);
        assert.equal(app.element('recordSong').disabled, false);
    }
    const { app } = fileApp();
    app.context.AndroidSongs.load = () => {
        throw new Error('Picker unavailable');
    };
    app.element('loadSong').onclick();
    assert.equal(app.element('loadSong').disabled, false);
    assert.match(app.element('songStatus').textContent, /Picker unavailable/);
});

test('malformed and unmatched callbacks cannot complete the current file request', () => {
    const { app, requests } = fileApp();
    app.element('loadSong').onclick();
    for (const detail of [null, {}, { requestId: 'unrelated', saved: true }]) {
        assert.doesNotThrow(() => app.events['piano-song-file']({ detail }));
        assert.equal(app.element('loadSong').disabled, true);
    }
    app.events['piano-song-file']({ detail: { requestId: requests[0], cancelled: true } });
    assert.equal(app.element('loadSong').disabled, false);
});

test('browser imports ignore an earlier file read that finishes after a newer selection', async () => {
    const app = loadGame();
    app.run('SongBook.load("title=Original\\n0,C4,.2,right");');
    app.element('openSongs').onclick();
    const pickers = [];
    const create = app.document.createElement;
    app.document.createElement = (tag) => {
        if (tag !== 'input') return create(tag);
        const picker = { files: [], click() {} };
        pickers.push(picker);
        return picker;
    };
    app.element('loadSong').onclick();
    let finishEarlier;
    pickers[0].files = [
        {
            size: 20,
            text: () =>
                new Promise((resolve) => {
                    finishEarlier = resolve;
                })
        }
    ];
    const earlier = pickers[0].onchange();
    app.element('songsHome').onclick();
    app.element('openSongs').onclick();
    app.element('loadSong').onclick();
    pickers[1].files = [{ size: 20, text: async () => 'title=Current\n0,E4,.2,right' }];
    await pickers[1].onchange();
    finishEarlier('title=Earlier\n0,D4,.2,right');
    await earlier;
    assert.equal(app.run('SongBook.current().title'), 'Current');
    assert.equal(app.element('loadSong').disabled, false);
});

test('cancelling the browser file picker releases its busy controls', () => {
    const app = loadGame();
    app.element('openSongs').onclick();
    let picker;
    app.document.createElement = () => (picker = { click() {} });
    app.element('loadSong').onclick();
    assert.equal(app.element('recordSong').disabled, true);
    picker.oncancel();
    assert.equal(app.element('recordSong').disabled, false);
    assert.equal(app.element('loadSong').disabled, false);
});
