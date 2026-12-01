function fakeBridge() {
    return {
        state: 'stopped',
        packet: '',
        stops: 0,
        starts: 0,
        start() {
            this.state = 'ready';
            this.starts++;
        },
        stop() {
            this.state = 'stopped';
            this.stops++;
        },
        status() {
            return this.state;
        },
        frame() {
            return this.packet;
        }
    };
}

function packet(sequence = 1, rate = 48000) {
    const bytes = Buffer.alloc(8192);
    bytes.writeInt16LE(-32768, 0);
    bytes.writeInt16LE(32767, 2);
    return `${sequence}:${rate}:${bytes.toString('base64')}`;
}

function quietPianoPacket(sequence, amplitude = 0.001, midi = 60, rate = 48000) {
    const bytes = Buffer.alloc(8192);
    const frequency = 440 * 2 ** ((midi - 69) / 12);
    for (let i = 0; i < 4096; i++) {
        const sample = amplitude * Math.sin((2 * Math.PI * frequency * i) / rate);
        bytes.writeInt16LE(Math.round(sample * 32767), 2 * i);
    }
    return `${sequence}:${rate}:${bytes.toString('base64')}`;
}

function noiseGenerator(seed) {
    let state = seed >>> 0;
    return () => {
        state = (Math.imul(state, 1664525) + 1013904223) >>> 0;
        return state / 2147483648 - 1;
    };
}

function keyboardRecording(
    notes,
    { rate = 48000, amplitude = 0.00007, harmonic = 0.35, hiss = 0.000025, length = 3.3 } = {}
) {
    const noise = noiseGenerator(271828 + rate);
    const pcm = new Int16Array(Math.ceil(length * rate));
    for (let i = 0; i < pcm.length; i++) {
        const time = i / rate;
        let sample = hiss * noise();
        for (const note of notes) {
            const age = time - note.time;
            const duration = note.duration ?? 0.14;
            if (age < 0 || age > duration + 0.2) continue;
            const envelope =
                (1 - Math.exp(-age / 0.007)) *
                (age > duration ? Math.exp(-(age - duration) / 0.035) : 1);
            const phase = 2 * Math.PI * 440 * 2 ** ((note.m - 69) / 12) * age;
            const spectrum = note.partials
                ? note.partials.reduce(
                      (sum, partial) =>
                          sum +
                          partial.level *
                              Math.exp(-age / partial.decay) *
                              Math.sin(partial.multiple * phase),
                      0
                  )
                : Math.exp(-age / 1.1) *
                  (Math.sin(phase) + harmonic * Math.sin(2 * phase) + 0.15 * Math.sin(3 * phase));
            sample += (note.amplitude ?? amplitude) * envelope * spectrum;
        }
        pcm[i] = Math.max(-32768, Math.min(32767, Math.round(sample * 32767)));
    }
    return {
        samples(time) {
            const end = Math.round(time * rate);
            return Float32Array.from(
                { length: 4096 },
                (_, i) => (pcm[end - 4096 + i] || 0) / 32768
            );
        },
        packet(sequence, time) {
            const end = Math.round(time * rate);
            const bytes = Buffer.alloc(8192);
            for (let i = 0; i < 4096; i++) bytes.writeInt16LE(pcm[end - 4096 + i] || 0, 2 * i);
            return `${sequence}:${rate}:${bytes.toString('base64')}`;
        }
    };
}

function heldPartials(partial) {
    return [
        { multiple: 1, level: 1, decay: 0.25 },
        { multiple: partial, level: 0.22, decay: 2 },
        { multiple: 3, level: 0.08, decay: 0.6 }
    ];
}

module.exports = {
    fakeBridge,
    packet,
    quietPianoPacket,
    noiseGenerator,
    keyboardRecording,
    heldPartials
};
