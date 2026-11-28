'use strict';

class ModernSession {
    constructor(options = {}) {
        this.tempo = options.tempo || 75;
        this.hand = options.hand || 'treble';
        this.density = options.density === 2 ? 2 : 1;
        this.range = options.range || 'beginner';
        this.accidentals = options.accidentals || 'natural';
        this.input = options.input || 'microphone';
        this.viewportHeight = 360;
        this.beat = 0;
        this.lastTime = null;
        this.paused = false;
        this.queue = [];
        this.nextBeat = this.interval * 3;
        this.nextHand = 'treble';
        this.lastPitch = null;
        this.score = {correct:0, wrong:0, missed:0, streak:0};
        this.fill();
    }

    get interval() {
        return 1 / this.density;
    }

    get window() {
        return Math.min(this.interval * .8, this.tempo / 60 * .6);
    }

    get delay() {
        return this.input === 'microphone' ? this.tempo / 60000 * 75 : 0;
    }

    get preview() {
        return Math.max(this.interval * 4, this.tempo / 60 * 3.2);
    }

    setViewport(height) {
        const numeric = Number(height);
        if (Number.isFinite(numeric)) this.viewportHeight = Math.max(120,numeric);
    }

    get fallLayout() {
        const height = this.viewportHeight;
        const keyboardHeight = Math.min(96,Math.max(56,height*.23));
        const hit = height-keyboardHeight;
        const scale = Math.max(1,hit-8)/this.preview;
        const length = Math.max(26,Math.min(76,this.interval*scale*.55));
        return {height,keyboardHeight,hit,scale,length,span:length/scale,margin:2/scale};
    }

    barBounds(note, atBeat = this.beat) {
        const layout = this.fallLayout;
        const bottom = layout.hit+(atBeat-note.at)*layout.scale;
        return {top:bottom-layout.length,bottom,length:layout.length};
    }

    lineTouches(note, atBeat = this.beat) {
        const {span,margin} = this.fallLayout;
        return atBeat >= note.at-margin-1e-9 && atBeat <= note.at+span+margin+1e-9;
    }

    get lateWindow() {
        const {span,margin} = this.fallLayout;
        return Math.max(this.window,span+margin+this.tempo/60000*50);
    }

    notesFor(clef) {
        return poolFor(clef, this.range, this.accidentals);
    }

    pitches() {
        const hands = this.hand === 'both' ? ['treble','bass'] : [this.hand];
        return [...new Set(hands.flatMap(clef => this.notesFor(clef)))].sort((a,b) => a-b);
    }

    activeNote() {
        return this.queue.find(note => note.result === null);
    }

    fill() {
        const limit = this.beat + this.preview + this.interval * 2;
        while (this.nextBeat <= limit) {
            const clef = this.hand === 'both' ? this.nextHand : this.hand;
            if (this.hand === 'both') this.nextHand = clef === 'treble' ? 'bass' : 'treble';
            const pitches = this.notesFor(clef);
            const choices = pitches.filter(midi => midi !== this.lastPitch);
            const pool = choices.length ? choices : pitches;
            const m = pool[Math.floor(Math.random() * pool.length)];
            this.queue.push({m, clef, at:this.nextBeat, result:null});
            this.lastPitch = m;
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
        const elapsed = Math.max(0, Math.min(100, time-this.lastTime));
        this.lastTime = time;
        this.beat += elapsed * this.tempo / 60000;
        const missed = [];
        const deadline = this.lateWindow+this.delay;
        for (const note of this.queue) {
            if (note.result === null && this.beat > note.at+deadline+1e-9) {
                note.result = 'missed';
                this.score.missed++;
                this.score.streak = 0;
                missed.push(note);
            }
        }
        const {length,keyboardHeight,scale} = this.fallLayout;
        const offscreen = (length+keyboardHeight)/scale;
        this.queue = this.queue.filter(note => note.result === null || this.beat <= note.at+offscreen+1e-9);
        this.fill();
        return missed;
    }

    press(midi, time, source = 'touch') {
        if (this.paused) return null;
        this.advance(time);
        const playedAt = this.beat - (source === 'microphone' ? this.delay : 0);
        const eligible = this.queue.filter(note => note.result === null && (
            this.lineTouches(note) || (playedAt >= note.at-this.window-1e-9 && playedAt <= note.at+this.lateWindow+1e-9)
        ));
        const matching = eligible.filter(note => note.m === midi)
            .sort((a,b) => Number(this.lineTouches(b))-Number(this.lineTouches(a))
                || (this.lineTouches(a) && this.lineTouches(b) ? a.at-b.at
                    : Math.abs(a.at-playedAt)-Math.abs(b.at-playedAt)))[0];
        if (matching) {
            matching.result = 'correct';
            this.score.correct++;
            this.score.streak++;
            return {kind:'correct', note:matching};
        }
        this.score.wrong++;
        this.score.streak = 0;
        return {kind:eligible.length ? 'wrong' : 'timing', note:null};
    }

    setTempo(value, time) {
        const numeric = Number(value);
        if (!Number.isFinite(numeric)) return;
        const next = Math.max(30, Math.min(180, Math.round(numeric/5)*5));
        if (next !== this.tempo) this.advance(time);
        this.tempo = next;
    }
}


class ModernNoteTracker {
    constructor() {
        this.reset();
    }

    reset() {
        this.candidate = null;
        this.count = 0;
        this.sounding = null;
        this.lastEvent = 0;
        this.priorRms = 0;
        this.quietFrames = 0;
        this.peak = 0;
        this.armed = false;
        this.attack = 0;
    }

    accept(result, minimum, time) {
        if (!result) return null;
        const rms = result.rms;
        if (!result.frequency) {
            if (++this.quietFrames === 2) {
                this.candidate = null;
                this.count = 0;
                this.sounding = null;
                this.peak = 0;
                this.armed = false;
                this.attack = 0;
            }
            this.priorRms = rms;
            return null;
        }
        this.quietFrames = 0;
        const midi = Math.round(69+12*Math.log2(result.frequency/440));
        if (midi < 21 || midi > 108) {
            this.priorRms = rms;
            return null;
        }
        if (midi === this.sounding) {
            this.peak = Math.max(this.peak, rms);
            if (rms < this.peak*.6) this.armed = true;
        }
        if ((midi !== this.sounding || this.armed)
            && rms > Math.max(minimum*1.25, this.priorRms*1.65) && time-this.lastEvent > 85) {
            this.attack = time;
        }
        if (midi === this.candidate) this.count++;
        else {
            this.candidate = midi;
            this.count = 1;
        }
        const changed = midi !== this.sounding;
        const repeated = !changed && this.armed && this.attack > this.lastEvent
            && time-this.attack < 130 && time-this.lastEvent > 85;
        this.priorRms = rms;
        if (this.count < 2 || (!changed && !repeated)) return null;
        this.sounding = midi;
        this.lastEvent = time;
        this.attack = 0;
        this.peak = rms;
        this.armed = false;
        return midi;
    }
}


function modernKeyboardLayout(pitches, availableWidth) {
    const first = Math.floor(Math.min(...pitches)/12)*12;
    const last = Math.max(first+12, Math.ceil(Math.max(...pitches)/12)*12);
    const whites = [];
    for (let m=first; m<=last; m++) if (m%12 in naturalSteps) whites.push(m);
    const width = Math.max(availableWidth, whites.length*22);
    const whiteWidth = width/whites.length;
    const keys = whites.map((m,index) => ({m, x:index*whiteWidth, width:whiteWidth, black:false}));
    for (let m=first; m<=last; m++) {
        if (m%12 in naturalSteps) continue;
        const boundary = whites.indexOf(m-1)+1;
        keys.push({m, x:boundary*whiteWidth-whiteWidth*.31, width:whiteWidth*.62, black:true});
    }
    return {width, keys};
}
