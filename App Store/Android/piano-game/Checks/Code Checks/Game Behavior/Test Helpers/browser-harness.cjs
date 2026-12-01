const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const assets = path.join(__dirname, '../../../../Actual Android App/Source Code/Game Screens and Logic');

function loadGame(bridge, options = {}) {
    const elements = new Map();
    function element(id) {
        if (!elements.has(id))
            elements.set(id, {
                hidden: !['home'].includes(id),
                value: '',
                checked: false,
                disabled: false,
                style: {},
                dataset: {},
                clientWidth: 400,
                setAttribute(name, value) {
                    this[name] = value;
                },
                replaceChildren(...children) {
                    this.children = children;
                }
            });
        return elements.get(id);
    }
    for (const [id, value] of Object.entries({
        bpm: '75',
        density: '1',
        mode: 'timed',
        range: 'beginner',
        acc: 'natural',
        middleCLabel: '3',
        micSensitivity: 'high',
        practiceInput: 'microphone',
        rightStartingC: '60',
        leftStartingC: '48'
    }))
        element(id).value = value;
    element('hintToggle').checked = true;
    for (const id of ['rightStartingC', 'leftStartingC'])
        element(id).options = [36, 48, 60, 72].map((value) => ({ value: String(value) }));
    function node() {
        return {
            dataset: {},
            style: {},
            children: [],
            setAttribute(name, value) {
                this[name] = value;
            },
            replaceChildren(...children) {
                this.children = children;
            }
        };
    }
    const hands = ['treble', 'bass', 'both'].map((clef) =>
        Object.assign(node(), { dataset: { clef } })
    );
    const studyHands = ['treble', 'bass', 'both'].map((studyHand) =>
        Object.assign(node(), { dataset: { studyHand } })
    );
    const studyRanges = [node()];
    const studyAccidentals = [node()];
    const selectors = {
        '[data-clef]': hands,
        '[data-study-hand]': studyHands,
        '[data-study-range]': studyRanges,
        '[data-study-acc]': studyAccidentals
    };
    const events = {};
    function listen(name, callback) {
        const previous = events[name];
        events[name] = previous
            ? (...args) => {
                  previous(...args);
                  callback(...args);
              }
            : callback;
    }
    const animations = new Map();
    let nextAnimation = 1;
    let clock = 100;
    const document = {
        hidden: false,
        getElementById: element,
        querySelectorAll: (selector) => selectors[selector] || [],
        createElement: node,
        addEventListener: listen
    };
    const context = vm.createContext({
        document,
        AndroidMic: bridge,
        localStorage: options.storage,
        Float32Array,
        console,
        performance: { now: () => clock },
        setTimeout,
        clearTimeout,
        requestAnimationFrame(callback) {
            const id = nextAnimation++;
            animations.set(id, callback);
            return id;
        },
        cancelAnimationFrame(id) {
            animations.delete(id);
        },
        addEventListener: listen,
        atob: (value) => {
            if (!/^[A-Za-z0-9+/]*={0,2}$/.test(value)) throw new Error('Invalid base64');
            return Buffer.from(value, 'base64').toString('binary');
        }
    });
    context.window = context;
    const bundle = JSON.parse(fs.readFileSync(path.join(assets, 'App Startup and Navigation/bundle.json'), 'utf8'));
    for (const file of bundle.scripts) {
        vm.runInContext(fs.readFileSync(path.join(assets, file), 'utf8'), context, {
            filename: file
        });
    }
    if (options.hand !== null) vm.runInContext("setPracticeHand('treble');", context);
    function frame(time) {
        clock = time;
        const current = [...animations.entries()];
        for (const [id, callback] of current) {
            animations.delete(id);
            callback(time);
        }
    }
    return {
        context,
        element,
        events,
        document,
        frame,
        activeFrames: () => animations.size,
        run: (code) => vm.runInContext(code, context)
    };
}

function keyboardKey(svg, midi) {
    const start = svg.indexOf(`<g class="study-piano-key" data-key-midi="${midi}"`);
    assert.ok(start >= 0, `Key ${midi} is present`);
    const next = svg.indexOf('<g class="study-piano-key"', start + 1);
    return svg.slice(start, next < 0 ? svg.length : next);
}

module.exports = { loadGame, keyboardKey };
