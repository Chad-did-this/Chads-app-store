'use strict';

const MIC_SENSITIVITY = {low: 0.004, normal: 0.001, high: 0.00006, max: 0.00002};
const down = new Float32Array(8192);
const diff = new Float32Array(4096);
const rawDiff = new Float32Array(4096);
const attackWindows = new Map();

function pitchLevels(rate, count, rms) {
    const size = Math.floor(rate*.032);
    if (size < 16 || size > count) return null;
    if (!attackWindows.has(size)) {
        attackWindows.set(size,Float32Array.from({length:size},(_,i)=>(1-Math.cos(2*Math.PI*i/(size-1)))/2));
    }
    const window = attackWindows.get(size);
    const levels = new Float32Array(109);
    for (let midi=21;midi<=108;midi++) {
        const frequency = 440*2**((midi-69)/12);
        const coefficient = 2*Math.cos(2*Math.PI*frequency/rate);
        let prior = 0, before = 0;
        for (let i=0;i<size;i++) {
            const value = down[count-size+i]*window[i]+coefficient*prior-before;
            before=prior;prior=value;
        }
        levels[midi] = 4*rms*Math.sqrt(Math.max(0,prior*prior+before*before-coefficient*prior*before))/size;
    }
    return levels;
}


function microphoneThreshold(level = 'high') {
    return MIC_SENSITIVITY[level] || MIC_SENSITIVITY.high;
}

function microphoneLevel(rms, minimumRms) {
    if (!Number.isFinite(rms) || rms <= 0) return 0;
    const relative = 20 * Math.log10(rms / minimumRms);
    return Math.max(0, Math.min(100, (relative + 8) * 100 / 48));
}

function detectPitch(input, sampleRate, minimumRms = microphoneThreshold()) {
    if (!Number.isFinite(sampleRate) || sampleRate <= 0) return null;
    const stride = Math.max(1, Math.floor(sampleRate / 11000));
    const rate = sampleRate / stride;
    const samples = Math.min(input.length, Math.ceil(sampleRate * .096));
    const offset = input.length-samples;
    const count = Math.floor(samples / stride);
    if (count < 64 || count > down.length || !Number.isFinite(rate) || rate <= 0) return null;

    let mean = 0;
    for (let i = offset; i < input.length; i++) mean += input[i];
    mean /= samples;
    let power = 0;
    for (let i = offset; i < input.length; i++) power += (input[i]-mean)**2;

    const rms = Math.sqrt(power / samples);
    if (!Number.isFinite(rms)) return {rms: 0, frequency: null, confidence: 0};
    const floor = Number.isFinite(minimumRms) && minimumRms > 0 ? minimumRms : microphoneThreshold();
    if (rms < Math.max(0.00001,floor*.25)) return {rms, frequency: null, confidence: 0};

    const omega = 2*Math.PI*Math.min(2400,sampleRate*.18)/sampleRate;
    const cosine = Math.cos(omega), alpha = Math.sin(omega)/Math.SQRT2;
    const b0=(1-cosine)/2/(1+alpha), b1=(1-cosine)/(1+alpha);
    const a1=-2*cosine/(1+alpha), a2=(1-alpha)/(1+alpha);
    let x1=input[offset]-mean,x2=x1,y1=x1,y2=x1;
    for (let i=0;i<count;i++) {
        let sum=0;
        for (let j=0;j<stride;j++) {
            const x=input[offset+i*stride+j]-mean;
            const y=b0*x+b1*x1+b0*x2-a1*y1-a2*y2;
            x2=x1;x1=x;y2=y1;y1=y;sum+=y;
        }
        down[i]=sum/stride/rms;
    }

    const levels = pitchLevels(rate,count,rms);
    const minLag = Math.max(2, Math.floor(rate / 2200));
    const maxLag = Math.min(diff.length - 2, Math.ceil(rate / 45), Math.floor(count / 2) - 2);
    const start = Math.ceil(rate*.004);
    const window = count - maxLag-start;
    if (maxLag <= minLag + 2) return {rms, frequency: null, confidence: 0,levels};

    let sum = 0;
    diff[0] = 1;
    for (let lag = 1; lag <= maxLag + 1; lag++) {
        let difference = 0;
        for (let i = start; i < start+window; i++) {
            const delta = down[i] - down[i + lag];
            difference += delta * delta;
        }
        sum += difference;
        rawDiff[lag] = difference;
        diff[lag] = sum ? difference * lag / sum : 1;
    }

    let best = -1;
    for (let lag = minLag; lag <= maxLag; lag++) {
        if (diff[lag] < 0.16) {
            while (lag < maxLag && diff[lag + 1] < diff[lag]) lag++;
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
        if (value > 0.2) return {rms, frequency: null, confidence: 0,levels};
    }

    const confidence = Math.max(0,Math.min(1,1-diff[best]));
    if (rms < floor && confidence < .94) return {rms,frequency:null,confidence,levels};
    const a = rawDiff[best - 1];
    const b = rawDiff[best];
    const c = rawDiff[best + 1];
    const denominator = a - 2 * b + c;
    const refined = best + (Math.abs(denominator) > 1e-9
        ? Math.max(-0.5, Math.min(0.5, 0.5 * (a - c) / denominator)) : 0);
    const frequency = rate/refined;
    return {rms,frequency,confidence,levels};
}
