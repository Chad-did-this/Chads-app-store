'use strict';

class ModernSession {
    constructor(options = {}) {
        this.tempo = options.tempo || 75;
        this.hand = options.hand || 'treble';
        this.density = !options.song && options.density === 2 ? 2 : 1;
        this.range = options.range || 'beginner';
        this.accidentals = options.accidentals || 'natural';
        this.input = options.input || 'microphone';
        this.mode = options.mode === 'wait' ? 'wait' : 'timed';
        this.names = options.names !== false;
        this.retry = options.retry === true;
        this.judge = new TrackJudge();
        this.song = options.song ? new SongSequence(options.song, this.hand) : null;
        this.finished = false;
        this.lastRetry = null;
        this.viewportHeight = 360;
        this.beat = 0;
        this.lastTime = null;
        this.paused = false;
        this.queue = [];
        this.nextBeat = this.interval * 3;
        this.nextHand = 'treble';
        this.lastPitch = null;
        this.score = {
            correct: 0,
            wrong: 0,
            missed: 0,
            streak: 0
        };
        this.fill();
    }





    get interval() {
        return 1 / this.density;
    }





    get waiting() {
        return this.mode === 'wait' || Boolean(this.judge.recovery);
    }





    get window() {
        return Math.min(this.interval * 0.8, (this.tempo / 60) * 0.6);
    }





    get delay() {
        return this.input === 'microphone' && this.mode !== 'wait'
            ? (this.tempo / 60000) * MICROPHONE_TIMING.delay
            : 0;
    }





    get preview() {
        return Math.max(this.interval * 4, (this.tempo / 60) * 3.2);
    }





    setViewport(height) {
        const numeric = Number(height);
        if (Number.isFinite(numeric)) {
            this.viewportHeight = Math.max(120, numeric);
        }
    }





    get fallLayout() {
        const height = this.viewportHeight;
        const keyboardHeight = Math.min(96, Math.max(56, height * 0.23));
        const hit = height - keyboardHeight;
        const scale = Math.max(1, hit - 8) / this.preview;
        const length = Math.max(26, Math.min(76, this.interval * scale * 0.55));
        return {
            height,
            keyboardHeight,
            hit,
            scale,
            length,
            span: length / scale,
            margin: 2 / scale
        };
    }





    barBounds(note, atBeat = this.beat) {
        const layout = this.fallLayout;
        const bottom = layout.hit + (atBeat - note.at) * layout.scale;
        const length = note.duration ? Math.max(12, note.duration * layout.scale) : layout.length;
        return {
            top: bottom - length,
            bottom,
            length
        };
    }





    lineTouches(note, atBeat = this.beat) {
        const { span, margin } = this.fallLayout;
        const contact = this.song
            ? Math.min(this.window, this.barBounds(note).length / this.fallLayout.scale)
            : span;
        return atBeat >= note.at - margin - 1e-9 && atBeat <= note.at + contact + margin + 1e-9;
    }





    get lateWindow() {
        const { span, margin } = this.fallLayout;
        return Math.max(this.window, span + margin + (this.tempo / 60000) * 50);
    }





    notesFor(clef) {
        return poolFor(clef, this.range, this.accidentals);
    }





    pitches() {
        if (this.song && this.song.pitches.length) {
            return this.song.pitches;
        }
        const hands = this.hand === 'both' ? ['treble', 'bass'] : [this.hand];
        return [
            ...new Set(
                hands.flatMap((clef) => {
                    return this.notesFor(clef);
                })
            )
        ].sort((firstMidiNote, secondMidiNote) => {
            return firstMidiNote - secondMidiNote;
        });
    }





    activeNote() {
        return this.queue.find((note) => {
            return note.result === null;
        });
    }





    fill() {
        const limit = this.beat + this.preview + this.interval * 2;
        if (this.song) {
            this.song.fill(this.queue, limit);
            return;
        }
        while (this.nextBeat <= limit) {
            const clef = this.hand === 'both' ? this.nextHand : this.hand;
            if (this.hand === 'both') {
                this.nextHand = clef === 'treble' ? 'bass' : 'treble';
            }
            const pitches = this.notesFor(clef);
            const choices = pitches.filter((midi) => {
                return midi !== this.lastPitch;
            });
            const pool = choices.length ? choices : pitches;
            const midiNote = pool[Math.floor(Math.random() * pool.length)];
            this.queue.push({
                m: midiNote,
                clef,
                at: this.nextBeat,
                result: null
            });
            this.lastPitch = midiNote;
            this.nextBeat += this.interval;
        }
    }





    advance(time) {
        if (this.paused) {
            this.lastTime = null;
            return [];
        }
        if (this.lastTime === null) {
            this.lastTime = time;
            return [];
        }
        const elapsed = Math.max(0, Math.min(100, time - this.lastTime));
        this.lastTime = Math.max(this.lastTime, time);
        this.beat += (elapsed * this.tempo) / 60000;
        const missed = [];
        if (this.waiting) {
            const target = this.activeNote();
            if (target) {
                this.beat = Math.min(this.beat, target.at);
            }
        }
        const confirmation =
            this.input === 'microphone' ? (this.tempo / 60000) * MICROPHONE_TIMING.confirmation : 0;
        const deadline = (this.song ? this.window : this.lateWindow) + this.delay + confirmation;
        for (const note of this.queue) {
            if (!this.waiting && note.result === null && this.beat > note.at + deadline + 1e-9) {
                note.result = 'missed';
                this.score.missed++;
                this.score.streak = 0;
                missed.push(note);
                if (this.retry) {
                    this.rewind(note, time);
                    return missed;
                }
            }
        }
        const { length, keyboardHeight, scale } = this.fallLayout;
        const offscreen = (length + keyboardHeight) / scale;





        const visible = (note) => {
            const visible = note.duration
                ? (this.barBounds(note).length + keyboardHeight) / scale
                : offscreen;
            return this.beat <= note.at + visible + 1e-9;
        };
        this.queue = this.retry
            ? this.judge.retain(this.queue, this.beat, visible)
            : this.queue.filter((note) => {
                  return note.result === null || visible(note);
              });
        this.fill();
        this.finished = Boolean(
            this.song && this.song.done && !this.activeNote() && this.beat > this.song.end + 1
        );
        return missed;
    }





    rewind(note, time) {
        const retry = this.judge.rewind(
            this.queue,
            this.beat,
            note,
            Math.min(this.interval, this.tempo / 120)
        );
        this.beat = retry.beat;
        this.score.correct = Math.max(0, this.score.correct - retry.correct);
        this.score.streak = 0;
        this.lastTime = Math.max(this.lastTime ?? time, time);
        this.lastRetry = {
            m: note.m,
            time,
            epoch: this.judge.epoch,
            previous: retry.previous
        };
    }





    press(midiNote, time, source = 'touch', options = {}) {
        const { scoreErrors = true, heardAt = time, allowHit = true } = options;
        if (this.paused || this.finished) {
            return null;
        }
        const epoch = this.judge.epoch;
        this.advance(time);
        if (this.finished) {
            return null;
        }
        if (epoch !== this.judge.epoch) {
            return {
                kind: 'rewind',
                note: null
            };
        }
        const playedAt = this.beat - (source === 'microphone' ? this.delay : 0);
        const firstHeardAt =
            playedAt -
            (source === 'microphone' ? (Math.max(0, time - heardAt) * this.tempo) / 60000 : 0);
        const result = this.judge.inspect(this.queue, midiNote, playedAt, firstHeardAt, {
            window: this.window,
            lateWindow: this.song ? this.window : this.lateWindow,
            touches: (note) => {
                return this.lineTouches(note);
            },
            wait: this.waiting,
            beat: this.beat,
            strictOrder: this.retry && this.mode !== 'wait'
        });
        const matching = result.kind === 'correct' ? result.note : null;
        if ((matching && allowHit) || scoreErrors || result.kind === 'skipped') {
            this.judge.remember(result, midiNote, time, heardAt, firstHeardAt, this.queue);
        }
        if (result.kind === 'skipped' && allowHit) {
            this.score.missed++;
            this.rewind(result.note, time);
            return {
                kind: 'rewind',
                note: result.note
            };
        }
        if (matching && allowHit) {
            matching.result = 'correct';
            this.score.correct++;
            this.score.streak++;
            this.judge.resolve(this.queue);
            return {
                kind: 'correct',
                note: matching
            };
        }
        if (scoreErrors) {
            this.score.wrong++;
            this.score.streak = 0;
        }
        return {
            kind: result.kind === 'correct' ? 'wrong' : result.kind,
            reason: result.reason,
            note: null
        };
    }





    setTempo(value, time) {
        const numeric = Number(value);
        if (!Number.isFinite(numeric)) {
            return;
        }
        const next = Math.max(30, Math.min(180, Math.round(numeric / 5) * 5));
        if (next !== this.tempo) {
            this.advance(time);
        }
        this.tempo = next;
    }
}





function modernKeyboardLayout(pitches, availableWidth) {
    const first = Math.floor(Math.min(...pitches) / 12) * 12;
    const last = Math.max(first + 12, Math.ceil(Math.max(...pitches) / 12) * 12);
    const whites = [];
    for (let midiNote = first; midiNote <= last; midiNote++) {
        if (midiNote % 12 in naturalSteps) {
            whites.push(midiNote);
        }
    }
    const width = Math.max(availableWidth, whites.length * 22);
    const whiteWidth = width / whites.length;
    const keys = whites.map((midiNote, index) => {
        return {
            m: midiNote,
            x: index * whiteWidth,
            width: whiteWidth,
            black: false
        };
    });
    for (let midiNote = first; midiNote <= last; midiNote++) {
        if (midiNote % 12 in naturalSteps) {
            continue;
        }
        const boundary = whites.indexOf(midiNote - 1) + 1;
        keys.push({
            m: midiNote,
            x: boundary * whiteWidth - whiteWidth * 0.31,
            width: whiteWidth * 0.62,
            black: true
        });
    }
    return {
        width,
        keys
    };
}
