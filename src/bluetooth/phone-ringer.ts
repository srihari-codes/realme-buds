/**
 * Web Audio + Vibration ringer for Find My Phone (0x0502 05/06) and Test Phone Ring.
 * Auto-stops after 30 seconds so the browser never rings indefinitely.
 */
class PhoneRingerManager {
  private audioCtx: AudioContext | null = null;
  private pulseTimer: ReturnType<typeof setInterval> | null = null;
  private stopTimer: ReturnType<typeof setTimeout> | null = null;
  private ringing = false;
  private listeners: Set<(ringing: boolean) => void> = new Set();

  public isRinging(): boolean {
    return this.ringing;
  }

  public onChange(listener: (ringing: boolean) => void): () => void {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  }

  private emit() {
    for (const l of this.listeners) {
      try {
        l(this.ringing);
      } catch {
        // ignore listener errors
      }
    }
  }

  private playChime() {
    try {
      const AudioCtor =
        window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      if (!AudioCtor) return;
      if (!this.audioCtx) {
        this.audioCtx = new AudioCtor();
      }
      if (this.audioCtx.state === 'suspended') {
        void this.audioCtx.resume();
      }
      const now = this.audioCtx.currentTime;
      const freqs = [880, 1174.66, 880];
      freqs.forEach((freq, idx) => {
        if (!this.audioCtx) return;
        const osc = this.audioCtx.createOscillator();
        const gain = this.audioCtx.createGain();
        osc.type = 'sine';
        osc.frequency.setValueAtTime(freq, now + idx * 0.14);
        gain.gain.setValueAtTime(0.0001, now + idx * 0.14);
        gain.gain.exponentialRampToValueAtTime(0.28, now + idx * 0.14 + 0.02);
        gain.gain.exponentialRampToValueAtTime(0.0001, now + idx * 0.14 + 0.13);
        osc.connect(gain);
        gain.connect(this.audioCtx.destination);
        osc.start(now + idx * 0.14);
        osc.stop(now + idx * 0.14 + 0.14);
      });
    } catch {
      // autoplay policies may block without user gesture
    }
    try {
      if (typeof navigator !== 'undefined' && 'vibrate' in navigator) {
        navigator.vibrate([250, 120, 250]);
      }
    } catch {
      // ignore unsupported vibrate
    }
  }

  public ring() {
    if (this.ringing) return;
    this.ringing = true;
    this.emit();
    this.playChime();
    this.pulseTimer = setInterval(() => this.playChime(), 1200);
    this.stopTimer = setTimeout(() => this.stop(), 30_000);
  }

  public stop() {
    if (this.pulseTimer) {
      clearInterval(this.pulseTimer);
      this.pulseTimer = null;
    }
    if (this.stopTimer) {
      clearTimeout(this.stopTimer);
      this.stopTimer = null;
    }
    try {
      if (typeof navigator !== 'undefined' && 'vibrate' in navigator) {
        navigator.vibrate(0);
      }
    } catch {
      // ignore
    }
    if (this.audioCtx) {
      void this.audioCtx.close().catch(() => {});
      this.audioCtx = null;
    }
    if (this.ringing) {
      this.ringing = false;
      this.emit();
    }
  }
}

export const phoneRinger = new PhoneRingerManager();
