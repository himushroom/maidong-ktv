// Average adjacent input samples into 20 ms, mono 24 kHz PCM16 blocks.
class MicFramer {
  constructor(rate, send) {
    this.rate = rate;
    this.send = send;
    this.phase = this.sum = this.count = this.index = 0;
    this.samples = new Float32Array(480);
  }
  push(input) {
    for (const sample of input) {
      this.sum += sample;
      this.count++;
      this.phase += 24000;
      if (this.phase < this.rate) continue;
      this.phase -= this.rate;
      this.samples[this.index++] = this.sum / this.count;
      this.sum = this.count = 0;
      if (this.index === 480) {
        this.send(this.samples);
        this.samples = new Float32Array(480);
        this.index = 0;
      }
    }
  }
}
if (typeof registerProcessor === 'function') {
  registerProcessor('maidong-input', class extends AudioWorkletProcessor {
    constructor() {
      super();
      this.frames = new MicFramer(sampleRate, data => this.port.postMessage(data, [data.buffer]));
    }
    process(inputs) {
      if (inputs[0][0]) this.frames.push(inputs[0][0]);
      return true;
    }
  });
}
