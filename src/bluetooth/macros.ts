import { phoneRinger } from './phone-ringer';

export type MacroId = 'none' | 'ring' | 'beep' | 'notify';

export interface MacroOption {
  id: MacroId;
  label: string;
}

export const MACRO_OPTIONS: readonly MacroOption[] = [
  { id: 'none', label: 'Disabled' },
  { id: 'ring', label: 'Ring This Device' },
  { id: 'beep', label: 'Chime Alert' },
  { id: 'notify', label: 'Browser Notification' },
];

interface StoredMacros {
  enabled: boolean;
  bindings: Record<string, MacroId>;
}

const STORAGE_KEY = 't200_macros';

function playShortChime() {
  try {
    const AudioCtor =
      window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
    if (!AudioCtor) return;
    const ctx = new AudioCtor();
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = 'triangle';
    osc.frequency.setValueAtTime(1046.5, ctx.currentTime);
    gain.gain.setValueAtTime(0.0001, ctx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.22, ctx.currentTime + 0.02);
    gain.gain.exponentialRampToValueAtTime(0.0001, ctx.currentTime + 0.25);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + 0.27);
    setTimeout(() => void ctx.close().catch(() => {}), 350);
  } catch {
    // ignore autoplay restriction
  }
}

export class MacroRunner {
  private state: StoredMacros;

  constructor() {
    this.state = this.load();
  }

  private load(): StoredMacros {
    try {
      if (typeof localStorage === 'undefined') {
        return { enabled: false, bindings: {} };
      }
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return { enabled: false, bindings: {} };
      const parsed = JSON.parse(raw) as Partial<StoredMacros>;
      return {
        enabled: Boolean(parsed.enabled),
        bindings: parsed.bindings && typeof parsed.bindings === 'object' ? parsed.bindings : {},
      };
    } catch {
      return { enabled: false, bindings: {} };
    }
  }

  private save() {
    try {
      if (typeof localStorage !== 'undefined') {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(this.state));
      }
    } catch {
      // ignore
    }
  }

  public isEnabled(): boolean {
    return this.state.enabled;
  }

  public setEnabled(enabled: boolean) {
    this.state.enabled = enabled;
    this.save();
  }

  public getBinding(side: number, act: number): MacroId {
    const val = this.state.bindings[`${side}_${act}`];
    if (MACRO_OPTIONS.some((o) => o.id === val)) {
      return val as MacroId;
    }
    return 'none';
  }

  public setBinding(side: number, act: number, id: MacroId) {
    this.state.bindings[`${side}_${act}`] = id;
    this.save();
  }

  public getLabel(id: MacroId): string {
    return MACRO_OPTIONS.find((o) => o.id === id)?.label ?? 'Disabled';
  }

  public handleTapEvent(side: number, act: number): string | null {
    if (!this.state.enabled) return null;
    const type = this.getBinding(side, act);
    if (type === 'none') return null;

    if (type === 'ring') {
      if (phoneRinger.isRinging()) {
        phoneRinger.stop();
        return 'Stopped device ring';
      }
      phoneRinger.ring();
      return 'Ringing this device';
    }
    if (type === 'beep') {
      playShortChime();
      return 'Played chime alert';
    }
    if (type === 'notify') {
      if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
        new Notification('Realme T200', {
          body: `${side === 1 ? 'Left' : 'Right'} bud macro triggered`,
        });
        return 'Sent notification';
      }
      if (typeof Notification !== 'undefined' && Notification.permission === 'default') {
        void Notification.requestPermission();
      }
      return 'Allow browser notifications';
    }
    return null;
  }
}

export const macroRunner = new MacroRunner();
