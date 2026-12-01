const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const assets = path.join(__dirname, '../../../../Actual Android App/Source Code/Game Screens and Logic');
const bundle = JSON.parse(fs.readFileSync(path.join(assets, 'App Startup and Navigation/bundle.json'), 'utf8'));

async function boot(missing) {
    const app = { hidden: true, innerHTML: '' };
    const status = {
        textContent: 'Opening Piano Game…',
        removed: false,
        remove() {
            this.removed = true;
        }
    };
    const loaded = [];
    const errors = [];
    const document = {
        documentElement: { dataset: {} },
        getElementById: (id) => (id === 'app' ? app : status),
        createElement: (tagName) => ({ tagName }),
        head: {
            append(element) {
                const file = element.src || element.href;
                if (file === missing || !fs.existsSync(path.join(assets, file))) {
                    queueMicrotask(element.onerror);
                } else {
                    loaded.push(file);
                    queueMicrotask(element.onload);
                }
            }
        }
    };
    await vm.runInNewContext(fs.readFileSync(path.join(assets, 'App Startup and Navigation/bootstrap.js'), 'utf8'), {
        document,
        console: { error: (value) => errors.push(value) },
        fetch: async (file) => ({
            ok: file !== missing,
            text: async () => fs.readFileSync(path.join(assets, file), 'utf8')
        })
    });
    return { app, status, loaded, errors, ready: document.documentElement.dataset.ready };
}

test('feature screens and styles load before game scripts, then the app becomes visible', async () => {
    const result = await boot();
    assert.equal(result.ready, 'true');
    assert.equal(result.app.hidden, false);
    assert.equal(result.status.removed, true);
    assert.ok(result.app.innerHTML.includes('id="settings"'));
    assert.ok(result.app.innerHTML.includes('id="gameScreen"'));
    assert.ok(result.app.innerHTML.includes('id="modernScreen"'));
    assert.deepEqual(result.loaded, [...bundle.styles, ...bundle.scripts]);
    assert.equal(result.errors.length, 0);
});

for (const missing of ['Settings/screen.html', 'Shared Functions/Audio and Microphone/piano-input.js']) {
    test('a missing ' + missing + ' produces a visible startup error', async () => {
        const result = await boot(missing);
        assert.equal(result.ready, 'failed');
        assert.equal(result.app.hidden, true);
        assert.equal(result.status.removed, false);
        assert.match(result.status.textContent, /Close and reopen/);
        assert.equal(result.errors.length, 1);
    });
}
