'use strict';

const MIC_SENSITIVITY = {
    low: 0.004,
    normal: 0.001,
    high: 0.00006,
    max: 0.00002
};
const down = new Float32Array(8192);
const diff = new Float32Array(4096);
const rawDiff = new Float32Array(4096);
const attackWindows = new Map();





function refinedPitchDifference(lag) {
    const previous = diff[lag - 1];
    const current = diff[lag];
    const next = diff[lag + 1];
    if (lag > 6 || previous < current || next < current) {
        return current;
    }
    const curvature = previous - 2 * current + next;
    if (curvature <= 1e-9) {
        return current;
    }
    return Math.max(0, current - (previous - next) ** 2 / (8 * curvature));
}





function pitchLevels(rate, count, rms) {
    const size = Math.floor(rate * 0.032);
    if (size < 16 || size > count) {
        return null;
    }
    if (!attackWindows.has(size)) {
        attackWindows.set(
            size,
            Float32Array.from(
                {
                    length: size
                },
                (_, sampleIndex) => {
                    return (1 - Math.cos((2 * Math.PI * sampleIndex) / (size - 1))) / 2;
                }
            )
        );
    }
    const window = attackWindows.get(size);
    const levels = new Float32Array(109);
    for (let midiNote = 21; midiNote <= 108; midiNote++) {
        const frequency = 440 * 2 ** ((midiNote - 69) / 12);
        const coefficient = 2 * Math.cos((2 * Math.PI * frequency) / rate);
        let prior = 0;
        let before = 0;
        for (let sampleIndex = 0; sampleIndex < size; sampleIndex++) {
            const value =
                down[count - size + sampleIndex] * window[sampleIndex] +
                coefficient * prior -
                before;
            before = prior;
            prior = value;
        }
        levels[midiNote] =
            (4 *
                rms *
                Math.sqrt(
                    Math.max(0, prior * prior + before * before - coefficient * prior * before)
                )) /
            size;
    }
    return levels;
}





function microphoneThreshold(level = 'high') {
    return MIC_SENSITIVITY[level] || MIC_SENSITIVITY.high;
}





function microphoneLevel(rms, minimumRms) {
    if (!Number.isFinite(rms) || rms <= 0) {
        return 0;
    }
    const relative = 20 * Math.log10(rms / minimumRms);
    return Math.max(0, Math.min(100, ((relative + 8) * 100) / 48));
}





function detectPitch(input, sampleRate, minimumRms = microphoneThreshold()) {
    const standard = estimatePianoPitch(input, sampleRate, minimumRms, false);
    if (!standard || standard.rms < Math.max(0.00001, minimumRms * 0.25)) {
        return standard;
    }
    const extended = estimatePianoPitch(input, sampleRate, minimumRms, true);
    if (extended?.frequency) {
        const midiNote = Math.round(69 + 12 * Math.log2(extended.frequency / 440));
        if (midiNote < 30 || midiNote > 96) {
            return extended;
        }
    }
    return standard;
}





function estimatePianoPitch(input, sampleRate, minimumRms, extendedRange) {
    if (!Number.isFinite(sampleRate) || sampleRate <= 0) {
        return null;
    }
    const stride = Math.max(1, Math.floor(sampleRate / (extendedRange ? 22000 : 11000)));
    const rate = sampleRate / stride;
    const samples = Math.min(input.length, Math.ceil(sampleRate * 0.096));
    const offset = input.length - samples;
    const count = Math.floor(samples / stride);
    if (count < 64 || count > down.length || !Number.isFinite(rate) || rate <= 0) {
        return null;
    }
    let mean = 0;
    for (let sampleIndex = offset; sampleIndex < input.length; sampleIndex++) {
        mean += input[sampleIndex];
    }
    mean /= samples;
    let power = 0;
    for (let sampleIndex = offset; sampleIndex < input.length; sampleIndex++) {
        power += (input[sampleIndex] - mean) ** 2;
    }
    const rms = Math.sqrt(power / samples);
    if (!Number.isFinite(rms)) {
        return {
            rms: 0,
            frequency: null,
            confidence: 0
        };
    }
    const floor =
        Number.isFinite(minimumRms) && minimumRms > 0 ? minimumRms : microphoneThreshold();
    if (rms < Math.max(0.00001, floor * 0.25)) {
        return {
            rms,
            frequency: null,
            confidence: 0
        };
    }
    const cutoff = extendedRange ? 5000 : 2400;
    const cutoffFraction = extendedRange ? 0.4 : 0.18;
    const omega = (2 * Math.PI * Math.min(cutoff, sampleRate * cutoffFraction)) / sampleRate;
    const cosine = Math.cos(omega);
    const alpha = Math.sin(omega) / Math.SQRT2;
    const edgeInputCoefficient = (1 - cosine) / 2 / (1 + alpha);
    const centerInputCoefficient = (1 - cosine) / (1 + alpha);
    const firstFeedbackCoefficient = (-2 * cosine) / (1 + alpha);
    const secondFeedbackCoefficient = (1 - alpha) / (1 + alpha);
    let previousInput = input[offset] - mean;
    let secondPreviousInput = previousInput;
    let previousOutput = previousInput;
    let secondPreviousOutput = previousInput;
    for (let sampleIndex = 0; sampleIndex < count; sampleIndex++) {
        let sum = 0;
        for (let subSampleIndex = 0; subSampleIndex < stride; subSampleIndex++) {
            const inputSample = input[offset + sampleIndex * stride + subSampleIndex] - mean;
            const filteredSample =
                edgeInputCoefficient * inputSample +
                centerInputCoefficient * previousInput +
                edgeInputCoefficient * secondPreviousInput -
                firstFeedbackCoefficient * previousOutput -
                secondFeedbackCoefficient * secondPreviousOutput;
            secondPreviousInput = previousInput;
            previousInput = inputSample;
            secondPreviousOutput = previousOutput;
            previousOutput = filteredSample;
            sum += filteredSample;
        }
        down[sampleIndex] = sum / stride / rms;
    }
    const levels = pitchLevels(rate, count, rms);
    const minLag = Math.max(2, Math.floor(rate / (extendedRange ? 4500 : 2200)));
    const maxLag = Math.min(
        diff.length - 2,
        Math.ceil(rate / (extendedRange ? 27.5 : 45)),
        Math.floor(count / 2) - 2
    );
    const start = Math.ceil(rate * 0.004);
    const window = count - maxLag - start;
    if (maxLag <= minLag + 2) {
        return {
            rms,
            frequency: null,
            confidence: 0,
            levels
        };
    }
    let sum = 0;
    diff[0] = 1;
    for (let lag = 1; lag <= maxLag + 1; lag++) {
        let difference = 0;
        for (let sampleIndex = start; sampleIndex < start + window; sampleIndex++) {
            const delta = down[sampleIndex] - down[sampleIndex + lag];
            difference += delta * delta;
        }
        sum += difference;
        rawDiff[lag] = difference;
        diff[lag] = sum ? (difference * lag) / sum : 1;
    }
    let best = -1;
    for (let lag = minLag; lag <= maxLag; lag++) {
        const difference = extendedRange ? refinedPitchDifference(lag) : diff[lag];
        if (difference < 0.16) {
            while (lag < maxLag && diff[lag + 1] < diff[lag]) {
                lag++;
            }
            best = lag;
            break;
        }
    }
    if (best < 0) {
        let value = 1;
        for (let lag = minLag; lag <= maxLag; lag++) {
            if (diff[lag] < value) {
                value = diff[lag];
                best = lag;
            }
        }
        if (value > 0.2) {
            return {
                rms,
                frequency: null,
                confidence: 0,
                levels
            };
        }
    }
    const difference = extendedRange ? refinedPitchDifference(best) : diff[best];
    const confidence = Math.max(0, Math.min(1, 1 - difference));
    if (rms < floor && confidence < 0.94) {
        return {
            rms,
            frequency: null,
            confidence,
            levels
        };
    }
    const previousDifference = rawDiff[best - 1];
    const currentDifference = rawDiff[best];
    const nextDifference = rawDiff[best + 1];
    const denominator = previousDifference - 2 * currentDifference + nextDifference;
    const refined =
        best +
        (Math.abs(denominator) > 1e-9
            ? Math.max(
                  -0.5,
                  Math.min(0.5, (0.5 * (previousDifference - nextDifference)) / denominator)
              )
            : 0);
    const frequency = rate / refined;
    return {
        rms,
        frequency,
        confidence,
        levels
    };
}
