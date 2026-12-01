'use strict';

const MICROPHONE_TIMING = Object.freeze({
    delay: 75,
    confirmation: 50,
    retry: 180
});





function pianoMidiFromFrequency(frequency) {
    if (!Number.isFinite(frequency) || frequency <= 0) {
        return null;
    }
    const midi = Math.round(69 + 12 * Math.log2(frequency / 440));
    return midi >= 21 && midi <= 108 ? midi : null;
}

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
        this.trough = Infinity;
        this.floorLevels = null;
        this.armed = false;
        this.attack = 0;
    }





    accept(result, minimum, time) {
        if (!result) {
            return null;
        }
        const rms = result.rms;
        const pitch = pianoMidiFromFrequency(result.frequency);
        let risingPitch = false;
        if (pitch !== null && result.levels && this.floorLevels) {
            const rises = (midi, relative, growth) => {
                return (
                    midi <= 108 &&
                    result.levels[midi] >
                        Math.max(minimum * 0.1, rms * relative, this.floorLevels[midi] * growth)
                );
            };
            risingPitch =
                rises(pitch, 0.25, 1.4) &&
                (rises(pitch, 0.25, 1.8) ||
                    [12, 19, 24].some((interval) => {
                        return rises(pitch + interval, 0.06, 2);
                    }));
        }
        if (result.levels && this.floorLevels) {
            for (let midi = 21; midi <= 108; midi++) {
                this.floorLevels[midi] = Math.min(this.floorLevels[midi], result.levels[midi]);
            }
        }
        if (this.sounding !== null && rms < this.peak * 0.6) {
            this.armed = true;
        }
        this.trough = Math.min(this.trough, rms);
        if (
            (risingPitch ||
                rms > Math.max(minimum * 0.3, this.priorRms * 1.65) ||
                (this.armed && rms > Math.max(minimum * 0.3, this.trough * 1.65))) &&
            time - this.lastEvent > 85
        ) {
            this.attack = time;
        }
        if (pitch === null || !Number.isFinite(result.confidence) || result.confidence < 0.85) {
            if (++this.quietFrames >= 2) {
                this.candidate = null;
                this.count = 0;
                if (rms < Math.max(0.00001, minimum * 0.25)) {
                    this.sounding = null;
                    this.peak = 0;
                    this.trough = Infinity;
                    this.floorLevels = null;
                    this.armed = false;
                    this.attack = 0;
                }
            }
            this.priorRms = rms;
            return null;
        }
        this.quietFrames = 0;
        const midiNote = pitch;
        if (midiNote === this.sounding) {
            this.peak = Math.max(this.peak, rms);
            if (rms < this.peak * 0.6) {
                this.armed = true;
            }
        }
        if (midiNote === this.candidate) {
            this.count++;
        } else {
            this.candidate = midiNote;
            this.count = 1;
            this.candidateTime = time;
        }
        const changed = midiNote !== this.sounding;
        const ratio = this.sounding === null ? 1 : 2 ** ((midiNote - this.sounding) / 12);
        let related = false;
        for (let divisor = 1; divisor <= 4; divisor++) {
            const partial = Math.round(ratio * divisor);
            if (
                partial > divisor &&
                partial <= 8 &&
                Math.abs(1200 * Math.log2((ratio * divisor) / partial)) < 35
            ) {
                related = true;
                break;
            }
        }
        const freshAttack = this.attack > this.lastEvent && time - this.attack < 130;
        if (changed && related && !freshAttack) {
            this.priorRms = rms;
            this.candidate = null;
            this.count = 0;
            return null;
        }
        const repeated =
            !changed &&
            this.armed &&
            this.attack > this.lastEvent &&
            time - this.attack < 130 &&
            time - this.lastEvent > 85;
        this.priorRms = rms;
        if (this.count < 2 || (!changed && !repeated)) {
            return null;
        }
        this.eventTime = repeated ? this.attack : this.candidateTime;
        this.sounding = midiNote;
        this.lastEvent = time;
        this.attack = 0;
        this.peak = rms;
        this.trough = rms;
        this.floorLevels = result.levels ? result.levels.slice() : null;
        this.armed = false;
        return midiNote;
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
        const pitch = detectPitch(samples, sampleRate, minimum);
        if (!pitch) {
            return null;
        }
        const midiNote = this.tracker.accept(pitch, minimum, time);
        if (midiNote !== null) {
            if (this.pending) {
                reject(this.pending.m, time, this.pending.at);
            }
            this.pending = {
                m: midiNote,
                at: this.tracker.eventTime,
                expires: time + MICROPHONE_TIMING.retry
            };
        }
        const pending = this.pending;
        const currentMidi = pianoMidiFromFrequency(pitch.frequency);
        const clear =
            currentMidi !== null && Number.isFinite(pitch.confidence) && pitch.confidence >= 0.85;
        if (pending && time > pending.expires) {
            reject(pending.m, time, pending.at);
            this.pending = null;
        } else if (
            pending &&
            clear &&
            this.tracker.sounding === pending.m &&
            currentMidi === pending.m &&
            tryHit(pending.m, time, pending.at)
        ) {
            this.pending = null;
        }
        return {
            pitch,
            midi: midiNote,
            clear
        };
    }
}
