'use strict';

class MicrophoneTestHistory {
    constructor() {
        this.clear(0);
    }

    clear(startTime) {
        this.startTime = startTime;
        this.events = [];
        this.total = 0;
    }

    add(midi, time) {
        const seconds = Math.max(0, time - this.startTime) / 1000;
        this.events.push({ midi, seconds });
        this.total++;
        if (this.events.length > 500) {
            this.events.shift();
        }
    }

    lines() {
        return this.events.slice().reverse().map((event) => {
            return event.seconds.toFixed(3) + 's   ' + nameOf(event.midi) + '   MIDI ' + event.midi;
        }).join('\n');
    }
}
