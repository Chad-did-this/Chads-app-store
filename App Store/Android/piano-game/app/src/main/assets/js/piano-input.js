'use strict';

const MICROPHONE_TIMING = Object.freeze({delay:75, confirmation:50, retry:180});

class PianoNoteTracker {
    constructor() {
        this.reset();
    }

    reset() {
        this.candidate = null;
        this.count = 0;
        this.candidateTime = 0;
        this.sounding = null;
        this.lastEvent = 0;
        this.eventTime = 0;
        this.priorRms = 0;
        this.quietFrames = 0;
        this.peak = 0;
        this.armed = false;
        this.attack = 0;
    }

    accept(result, minimum, time) {
        if (!result) return null;
        const rms = result.rms;
        if (!result.frequency || result.confidence < .85) {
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
            this.peak = Math.max(this.peak,rms);
            if (rms < this.peak*.6) this.armed = true;
        }
        if ((midi !== this.sounding || this.armed)
            && rms > Math.max(minimum*.3,this.priorRms*1.65) && time-this.lastEvent > 85) {
            this.attack = time;
        }
        if (midi === this.candidate) this.count++;
        else {
            this.candidate = midi;
            this.count = 1;
            this.candidateTime = time;
        }
        const changed = midi !== this.sounding;
        const repeated = !changed && this.armed && this.attack > this.lastEvent
            && time-this.attack < 130 && time-this.lastEvent > 85;
        this.priorRms = rms;
        if (this.count < 2 || (!changed && !repeated)) return null;
        this.eventTime = repeated ? this.attack : this.candidateTime;
        this.sounding = midi;
        this.lastEvent = time;
        this.attack = 0;
        this.peak = rms;
        this.armed = false;
        return midi;
    }
}


class PianoMicrophoneInput {
    constructor() {
        this.tracker = new PianoNoteTracker();
        this.pending = null;
    }

    reset() {
        this.tracker.reset();
        this.pending = null;
    }

    analyze(samples, sampleRate, minimum, time, tryHit, reject) {
        const pitch = detectPitch(samples,sampleRate,minimum);
        if (!pitch) return null;
        const midi = this.tracker.accept(pitch,minimum,time);
        if (midi !== null) {
            if (this.pending) reject(this.pending.m,time,this.pending.at);
            this.pending = {m:midi,at:this.tracker.eventTime,expires:time+MICROPHONE_TIMING.retry};
        }
        const pending = this.pending;
        const clear = Boolean(pitch.frequency && pitch.confidence >= .85);
        if (pending && time > pending.expires) {
            reject(pending.m,time,pending.at);
            this.pending = null;
        } else if (pending && clear && this.tracker.sounding === pending.m
            && Math.round(69+12*Math.log2(pitch.frequency/440)) === pending.m
            && tryHit(pending.m,time,pending.at)) {
            this.pending = null;
        }
        return {pitch,midi,clear};
    }
}
