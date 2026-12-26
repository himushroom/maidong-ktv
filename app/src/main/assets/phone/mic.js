'use strict';
const el = id => document.getElementById(id);
const key = location.hash.slice(1);
const micId = Array.from(crypto.getRandomValues(new Uint8Array(8)),
  byte => byte.toString(16).padStart(2, '0')).join('');
const mic = el('mic');
const gain = el('gain');
const bars = Array.from({length: 35}, () => el('meter').appendChild(document.createElement('i')));
const levels = bars.map(() => 0);
let current = null;
let sequence = 0;
let lastPaint = 0;
let ready = false;
el('host').textContent = '电视 · ' + location.hostname;
gain.oninput = () => {
  el('value').textContent = gain.value + '%';
  gain.style.setProperty('--level', gain.value + '%');
};

function draw(peak) {
  if (peak == null) levels.fill(0);
  else {
    if (performance.now() - lastPaint < 50) return;
    lastPaint = performance.now();
    levels.shift();
    levels.push(Math.min(1, Math.sqrt(peak) * 1.6));
  }
  bars.forEach((bar,i) => {
    const resting = Math.pow(Math.cos(i * 0.58), 2) * Math.sin(Math.PI * i / bars.length) * 10;
    bar.style.height = (4 + (peak == null ? resting : levels[i] * 29)) + 'px';
  });
}

function display(label, status, message, live = false) {
  el('action').textContent = label;
  el('connection').textContent = status;
  el('message').textContent = message;
  mic.disabled = !label;
  mic.setAttribute('aria-pressed', live);
  document.body.classList.toggle('live', live);
  document.body.classList.toggle('ready', ready);
}
function stop(message = '已关麦，轻点即可继续') {
  const item = current;
  current = null;
  if (item) {
    clearTimeout(item.watchdog);
    item.abort.abort();
    item.stream?.getTracks().forEach(track => track.stop());
    item.source?.disconnect();
    item.node?.disconnect();
    item.ctx?.close().catch(() => {});
    item.lock?.release().catch(() => {});
  }
  draw(null);
  display(ready ? '点击开麦' : '重新连接', ready ? '已连接' : '连接中断', message);
}
function offline(message) {
  ready = false;
  stop(message || '电视未响应，请确认话筒已开启并重新扫码');
}

async function connect() {
  if (!/^[0-9a-f]{32}$/.test(key)) return offline('请扫描电视「手机话筒」里的二维码');
  mic.disabled = true;
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 4000);
  try {
    const reply = await fetch('/ready', {method:'POST', headers:{'X-Mic-Key':key}, signal:controller.signal});
    if (!reply.ok) return offline('本次连接已失效，请重新扫描话筒码');
    ready = true;
    stop('先调低电视音量，再轻点开麦');
  } catch (_) { offline(); }
  finally { clearTimeout(timer); }
}

async function send(item, samples) {
  if (current !== item || document.hidden) return;
  const scale = gain.valueAsNumber / 100;
  const pcm = new Int16Array(480);
  let peak = 0;
  for (let i = 0; i < 480; i++) {
    const sample = Math.min(1, Math.max(-1, samples[i] * scale));
    peak = Math.max(peak, Math.abs(sample));
    pcm[i] = Math.round(32767 * sample);
  }
  draw(peak);
  if (item.pending >= 3) return;
  item.pending++;
  try {
    const response = await fetch('/pcm', {
      method:'POST', signal:item.abort.signal,
      headers:{'Content-Type':'application/octet-stream','X-Mic-Key':key,'X-Mic-Id':micId,'X-Frame':String(++sequence)},
      body:pcm.buffer
    });
    const count = Number(await response.text());
    if (current !== item) return;
    if (response.status === 409) return stop(`已有 ${count} 人开麦，等有人关麦后再试`);
    if (!response.ok) return offline();
    if (item.count !== count) {
      item.count = count;
      display('点击关麦', count > 1 ? `${count} 人合唱` : '传声中',
        count > 1 ? '下方滑块只调节你的人声' : '电视已接收 · 请远离音箱', true);
    }
    clearTimeout(item.watchdog);
    item.watchdog = setTimeout(() => { if (current === item) offline(); }, 2500);
  } catch (_) { if (current === item) offline(); }
  finally { item.pending--; }
}

async function start() {
  if (!window.isSecureContext || !navigator.mediaDevices?.getUserMedia) {
    return stop('请用 Safari 或 Chrome 打开，核对电视上的「首次设置」');
  }
  const item = {pending:0, abort:new AbortController()};
  current = item;
  display('取消开麦', '准备中', '请允许使用麦克风');
  try {
    const Audio = window.AudioContext || window.webkitAudioContext;
    const ctx = item.ctx = new Audio({latencyHint:'interactive'});
    const resumed = ctx.resume().catch(() => {});
    const stream = await navigator.mediaDevices.getUserMedia({
      audio:{channelCount:1,echoCancellation:true,noiseSuppression:false,autoGainControl:false},video:false
    });
    if (current !== item) return stream.getTracks().forEach(t => t.stop());
    item.stream = stream;
    stream.getAudioTracks()[0].onended = () => { if (current === item) stop('麦克风已断开'); };
    item.watchdog = setTimeout(() => { if (current === item) stop('未收到音频，请检查麦克风权限后重试'); }, 5000);
    await resumed;
    if (current !== item) return;
    if (ctx.sampleRate < 24000) return stop('请断开蓝牙耳机，改用手机麦克风');
    item.source = ctx.createMediaStreamSource(stream);
    if (ctx.audioWorklet) {
      try {
        await Promise.race([
          ctx.audioWorklet.addModule('/capture.js'),
          new Promise((_, reject) => setTimeout(() => reject(new Error('audio module timeout')), 1500))
        ]);
        if (current !== item) return;
        item.node = new AudioWorkletNode(ctx, 'maidong-input');
        item.node.port.onmessage = event => send(item, event.data);
      } catch (_) { /* Older WebKit can use ScriptProcessor below. */ }
    }
    if (current !== item) return;
    if (!item.node) {
      const frames = new MicFramer(ctx.sampleRate, data => send(item, data));
      item.node = ctx.createScriptProcessor(1024, 1, 1);
      item.node.onaudioprocess = e => frames.push(e.inputBuffer.getChannelData(0));
    }
    item.source.connect(item.node);
    // Both processors leave the output silent. The phone never plays its own mic.
    item.node.connect(ctx.destination);
    display('点击关麦', '连接中', '正在等待电视确认…', true);
    if (navigator.wakeLock) {
      const lock = await navigator.wakeLock.request('screen').catch(() => null);
      if (current === item) item.lock = lock;
      else lock?.release();
    }
  } catch (error) {
    if (current === item) stop(error.name === 'NotAllowedError'
      ? '请检查浏览器麦克风权限和电视「首次设置」'
      : '无法打开麦克风，请关闭其他录音应用后重试');
  }
}
mic.onclick = () => current ? stop() : ready ? start() : connect();
document.addEventListener('visibilitychange', () => { if (document.hidden && current) stop(); });
window.addEventListener('pagehide', () => { if (current) stop(); });
draw(null);
connect();
