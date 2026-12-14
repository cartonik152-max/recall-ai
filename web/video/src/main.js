// Bridge between the native app (speech in/out, teacher logic) and the Simli avatar (video only).
// Native → JS: window.recall.start(token, iceServersJson), sendAudio(base64Pcm16k), interrupt(), stop()
// JS → native: Android.onEvent(type, detail)
import { SimliClient, LogLevel } from "simli-client";

const emit = (type, detail = "") => { try { window.Android && window.Android.onEvent(type, String(detail)); } catch (e) {} };
let client = null;

function b64ToBytes(b64) {
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

window.recall = {
  async start(token, iceJson) {
    try {
      if (client) { try { await client.stop(); } catch (e) {} client = null; }
      const video = document.getElementById("v");
      const audio = document.getElementById("a");
      let ice = null;
      try { ice = JSON.parse(iceJson); } catch (e) {}
      client = new SimliClient(token, video, audio, ice, LogLevel.ERROR, "livekit");
      client.on("start", () => emit("connected"));
      client.on("stop", () => emit("disconnected"));
      client.on("error", (d) => emit("error", d));
      client.on("startup_error", (d) => emit("error", d));
      client.on("speaking", () => emit("speaking"));
      client.on("silent", () => emit("silent"));
      emit("connecting");
      await client.start();
    } catch (e) {
      emit("error", e && e.message ? e.message : e);
    }
  },
  sendAudio(b64) {
    if (!client) return;
    const bytes = b64ToBytes(b64);
    // Send in ~6000-byte chunks (≈190 ms at 16 kHz PCM16).
    for (let i = 0; i < bytes.length; i += 6000) client.sendAudioData(bytes.subarray(i, i + 6000));
  },
  interrupt() { if (client) { try { client.ClearBuffer(); } catch (e) {} } },
  async stop() { if (client) { try { await client.stop(); } catch (e) {} client = null; } },
};
emit("ready");
