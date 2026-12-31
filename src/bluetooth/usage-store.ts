export interface DailyUsageEntry {
  day: string; // e.g. "Mon"
  dateKey: string; // YYYY-MM-DD
  seconds: number;
}

interface StoredUsage {
  totalConnectedSec: number;
  totalAudioSec: number;
  dailyConnected: Record<string, number>;
  dailyAudio: Record<string, number>;
}

const STORAGE_KEY = 't200_usage';
const DAY_LABELS = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];

function dateKey(date: Date = new Date()): string {
  const y = date.getFullYear();
  const m = String(date.getMonth() + 1).padStart(2, '0');
  const d = String(date.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

export class UsageStore {
  private data: StoredUsage;

  constructor() {
    this.data = this.load();
  }

  private load(): StoredUsage {
    try {
      if (typeof localStorage === 'undefined') {
        return { totalConnectedSec: 0, totalAudioSec: 0, dailyConnected: {}, dailyAudio: {} };
      }
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) {
        return { totalConnectedSec: 0, totalAudioSec: 0, dailyConnected: {}, dailyAudio: {} };
      }
      const parsed = JSON.parse(raw) as Partial<StoredUsage>;
      return {
        totalConnectedSec: Number(parsed.totalConnectedSec) || 0,
        totalAudioSec: Number(parsed.totalAudioSec) || 0,
        dailyConnected: parsed.dailyConnected && typeof parsed.dailyConnected === 'object' ? parsed.dailyConnected : {},
        dailyAudio: parsed.dailyAudio && typeof parsed.dailyAudio === 'object' ? parsed.dailyAudio : {},
      };
    } catch {
      return { totalConnectedSec: 0, totalAudioSec: 0, dailyConnected: {}, dailyAudio: {} };
    }
  }

  private save() {
    try {
      if (typeof localStorage !== 'undefined') {
        localStorage.setItem(STORAGE_KEY, JSON.stringify(this.data));
      }
    } catch {
      // ignore quota / private mode errors
    }
  }

  public addTick(seconds: number, audioActive: boolean = false) {
    const key = dateKey();
    this.data.totalConnectedSec += seconds;
    this.data.dailyConnected[key] = (this.data.dailyConnected[key] || 0) + seconds;
    if (audioActive) {
      this.data.totalAudioSec += seconds;
      this.data.dailyAudio[key] = (this.data.dailyAudio[key] || 0) + seconds;
    }
    this.save();
  }

  public totalConnectedSec(): number {
    return this.data.totalConnectedSec;
  }

  public totalAudioSec(): number {
    return this.data.totalAudioSec;
  }

  public todayConnectedSec(): number {
    return this.data.dailyConnected[dateKey()] || 0;
  }

  public todayAudioSec(): number {
    return this.data.dailyAudio[dateKey()] || 0;
  }

  public last7Days(): DailyUsageEntry[] {
    const out: DailyUsageEntry[] = [];
    const now = new Date();
    for (let i = 6; i >= 0; i--) {
      const d = new Date(now);
      d.setDate(now.getDate() - i);
      const k = dateKey(d);
      out.push({
        day: DAY_LABELS[d.getDay()],
        dateKey: k,
        seconds: this.data.dailyConnected[k] || 0,
      });
    }
    return out;
  }

  public reset() {
    this.data = { totalConnectedSec: 0, totalAudioSec: 0, dailyConnected: {}, dailyAudio: {} };
    this.save();
  }

  public static formatDuration(totalSeconds: number): string {
    const sec = Math.max(0, Math.floor(totalSeconds));
    const totalMin = Math.floor(sec / 60);
    const hours = Math.floor(totalMin / 60);
    const mins = totalMin % 60;
    if (hours > 0) return `${hours}h ${mins}m`;
    if (mins > 0) return `${mins}m`;
    return `${sec}s`;
  }
}
