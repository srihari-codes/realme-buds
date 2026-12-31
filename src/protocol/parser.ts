import {
  BatteryLevel,
  CustomEqPreset,
  GestureRow,
  LinkedHistoryEntry,
  MultipointDevice,
  RssiLevels,
  UseTime,
} from './types';
import { BATTERY_NAMES, SIDE_NAMES, GESTURE_TYPES, GESTURE_ACTIONS } from './constants';

function toSignedByte(b: number): number {
  const v = b & 0xFF;
  return v >= 128 ? v - 256 : v;
}

function formatReversedMac(wireMac: Uint8Array): string {
  const bytes = Array.from(wireMac).reverse();
  return bytes.map((b) => b.toString(16).padStart(2, '0').toUpperCase()).join(':');
}

/**
 * Parse a 0x8106 reply or a 0x0204 0x01 battery push.
 * Layout: status/type (1B), count (1B), (index, value) * count
 */
export function parseBattery(data: Uint8Array): BatteryLevel[] {
  if (data.length < 2) {
    return [];
  }
  const count = Math.min(data[1], Math.floor((data.length - 2) / 2));
  const levels: BatteryLevel[] = [];

  for (let n = 0; n < count; n++) {
    const index = data[2 + 2 * n];
    const raw = data[3 + 2 * n];
    const pct = raw & 0x7F;
    levels.push({
      index,
      name: BATTERY_NAMES[index] || `id${index}`,
      percent: pct > 100 ? 0 : pct,
      charging: Boolean(raw & 0x80) && pct <= 100,
    });
  }

  return levels;
}

/**
 * Parse comma-separated version tokens from a 0x8105 reply.
 */
export function parseFirmware(data: Uint8Array): string[] {
  if (data.length < 3) {
    return [];
  }
  const rawBytes = data.slice(2);
  const nullPos = rawBytes.indexOf(0x00);
  const textBytes = nullPos >= 0 ? rawBytes.slice(0, nullPos) : rawBytes;
  const text = new TextDecoder('ascii', { fatal: false }).decode(textBytes);
  return text.split(',').map((s) => s.trim()).filter(Boolean);
}

/**
 * Extract the primary firmware version string (e.g. "1.1.0.47") from 0x8105.
 */
export function parseFirmwareVersion(data: Uint8Array): string {
  const parts = parseFirmware(data);
  for (let i = 0; i + 2 < parts.length; i += 3) {
    if (parts[i + 1] === '2') return parts[i + 2];
  }
  return parts.join(', ') || '—';
}

export function parseProductId(data: Uint8Array): string {
  if (data.length < 4 || data[0] !== 0) return '065452';
  const id = data[1] | (data[2] << 8) | (data[3] << 16);
  return id.toString(16).toUpperCase().padStart(6, '0');
}

/**
 * Parse gesture configuration rows from a 0x8108 reply.
 * Layout: 00, count, (side 1B, type 2B le, action 1B) * count
 */
export function parseGestures(data: Uint8Array): GestureRow[] {
  if (data.length < 2) {
    return [];
  }
  const count = Math.min(data[1], Math.floor((data.length - 2) / 4));
  const rows: GestureRow[] = [];

  for (let n = 0; n < count; n++) {
    const off = 2 + 4 * n;
    const side = data[off];
    const gestureType = data[off + 1] | (data[off + 2] << 8);
    const action = data[off + 3];

    rows.push({
      side,
      sideName: SIDE_NAMES[side] || `side${side}`,
      gestureType,
      typeName: GESTURE_TYPES[gestureType] || `0x${gestureType.toString(16).padStart(4, '0')}`,
      action,
      actionName: GESTURE_ACTIONS[action] || `Action ${action}`,
    });
  }

  return rows;
}

/**
 * Parse the mode byte from a 0x810C reply (or the last byte of a push).
 */
export function parseAncMode(data: Uint8Array): number | null {
  if (!data || data.length === 0) {
    return null;
  }
  if (data.length >= 4 && data[1] === 0x01 && data[2] === 0x01) {
    return data[3];
  }
  return data[data.length - 1];
}

/**
 * Parse ANC or hold-cycle action/value from 0x810C or 0x0204 0x03 push.
 */
export function parseAnc(
  data: Uint8Array,
  hasStatusByte: boolean = true
): { action: number; value: number } | null {
  const start = hasStatusByte ? 1 : 0;
  if (hasStatusByte && (data.length === 0 || data[0] !== 0)) return null;
  if (data.length - start < 3) return null;
  return {
    action: data[start],
    value: data[start + 2],
  };
}

/**
 * Parse feature switch map from 0x810D or 0x0503 push.
 */
export function parseFeatures(
  data: Uint8Array,
  hasStatusByte: boolean = true
): Record<number, boolean> {
  const start = hasStatusByte ? 1 : 0;
  if (hasStatusByte && (data.length === 0 || data[0] !== 0)) return {};
  if (data.length <= start) return {};
  const count = data[start];
  const map: Record<number, boolean> = {};
  let p = start + 1;
  for (let i = 0; i < count; i++) {
    if (p + 2 > data.length) break;
    map[data[p]] = data[p + 1] === 1;
    p += 2;
  }
  return map;
}

/**
 * Parse custom EQ presets from 0x8122 or 0x0506 push.
 */
export function parseCustomEqs(
  data: Uint8Array,
  hasStatusByte: boolean = true
): CustomEqPreset[] {
  const start = hasStatusByte ? 1 : 0;
  if (hasStatusByte && (data.length === 0 || data[0] !== 0)) return [];
  if (data.length <= start) return [];
  const count = data[start];
  const decoder = new TextDecoder('utf-8', { fatal: false });
  const out: CustomEqPreset[] = [];
  let p = start + 1;

  for (let i = 0; i < count; i++) {
    if (p + 5 > data.length) break;
    const selected = data[p] === 1;
    const minGain = toSignedByte(data[p + 1]);
    const maxGain = toSignedByte(data[p + 2]);
    const id = data[p + 3];
    const nameLen = data[p + 4];
    if (p + 5 + nameLen >= data.length) break;
    const name = decoder.decode(data.slice(p + 5, p + 5 + nameLen));
    const bandCount = data[p + 5 + nameLen];
    const freqs: number[] = [];
    const gains: number[] = [];
    let bp = p + 6 + nameLen;
    let truncated = false;
    for (let b = 0; b < bandCount; b++) {
      if (bp + 3 > data.length) {
        truncated = true;
        break;
      }
      freqs.push(data[bp] | (data[bp + 1] << 8));
      gains.push(toSignedByte(data[bp + 2]));
      bp += 3;
    }
    if (truncated) break;
    out.push({ id, name, selected, minGain, maxGain, freqs, gains });
    p = bp;
  }

  return out;
}

/**
 * Parse 3-band Dynamic Audio levels from 0x812C.
 */
export function parseBassBands(data: Uint8Array): Record<number, number> {
  if (data.length < 2 || data[0] !== 0) return {};
  const count = data[1];
  const out: Record<number, number> = {};
  let p = 2;
  for (let i = 0; i < count; i++) {
    if (p + 4 > data.length) break;
    const level = toSignedByte(data[p + 2]);
    const band = data[p + 3];
    out[band] = level;
    p += 4;
  }
  return out;
}

/**
 * Parse Dual Connection multipoint device list from 0x8112 or 0x0204 0x06 push.
 */
export function parseMultipointDevices(
  data: Uint8Array,
  hasStatusByte: boolean = true
): MultipointDevice[] {
  const start = hasStatusByte ? 1 : 0;
  if (hasStatusByte && (data.length === 0 || data[0] !== 0)) return [];
  if (data.length <= start) return [];
  const count = data[start];
  const decoder = new TextDecoder('utf-8', { fatal: false });
  const out: MultipointDevice[] = [];
  let p = start + 1;

  for (let i = 0; i < count; i++) {
    if (p + 10 > data.length) break;
    const wireMac = data.slice(p, p + 6);
    const mac = formatReversedMac(wireMac);
    const state = data[p + 7];
    const flags = data[p + 8];
    const nameLen = data[p + 9];
    const end = Math.min(p + 10 + nameLen, data.length);
    const name = decoder.decode(data.slice(p + 10, end));
    out.push({
      mac,
      wireMac,
      state,
      flags,
      name,
      isThisDevice: Boolean(flags & 0x01),
      isConnected: state === 0x02,
      isStandby: state === 0x01,
    });
    p = end;
  }

  return out;
}

/**
 * Parse linked device history from 0x0204 0xF2 push.
 */
export function parseLinkedHistory(data: Uint8Array): LinkedHistoryEntry[] {
  if (data.length < 2 || data[0] !== 0xF2) return [];
  const count = data[1];
  const decoder = new TextDecoder('utf-8', { fatal: false });
  const out: LinkedHistoryEntry[] = [];
  let p = 2;

  for (let i = 0; i < count; i++) {
    if (p + 9 > data.length) break;
    const mac = formatReversedMac(data.slice(p, p + 6));
    const times = data[p + 6] | (data[p + 7] << 8);
    const nameLen = data[p + 8];
    const end = Math.min(p + 9 + nameLen, data.length);
    const name = decoder.decode(data.slice(p + 9, end));
    out.push({ mac, times, name });
    p = end;
  }

  return out;
}

/**
 * Parse cumulative active-connected minute counters from 0x8128.
 */
export function parseUseTime(data: Uint8Array): UseTime | null {
  if (data.length < 2 || data[0] !== 0) return null;
  const count = data[1];
  let leftMinutes = 0;
  let rightMinutes = 0;
  let caseMinutes = 0;
  let p = 2;

  for (let i = 0; i < count; i++) {
    if (p + 5 > data.length) break;
    const part = data[p];
    const value =
      (data[p + 1] |
        (data[p + 2] << 8) |
        (data[p + 3] << 16) |
        (data[p + 4] << 24)) >>> 0;
    if (part === 1) leftMinutes = value;
    else if (part === 2) rightMinutes = value;
    else if (part === 3) caseMinutes = value;
    p += 5;
  }

  return { leftMinutes, rightMinutes, caseMinutes };
}

/**
 * Parse L/R RSSI (dBm) from 0x8129 diagnostic response (`... 08 01 <L s8> 02 <R s8> ...`).
 */
export function parseRssi(data: Uint8Array): RssiLevels {
  if (data.length < 6 || data[0] !== 0) return { left: null, right: null };
  for (let i = 2; i + 4 < data.length; i++) {
    if (data[i] === 0x08 && data[i + 1] === 0x01 && data[i + 3] === 0x02) {
      const left = toSignedByte(data[i + 2]);
      const right = toSignedByte(data[i + 4]);
      if (left >= -120 && left <= 0 && right >= -120 && right <= 0) {
        return { left, right };
      }
    }
  }
  return { left: null, right: null };
}

export function parseAscii(data: Uint8Array, skip: number = 1): string {
  if (data.length <= skip) {
    return '';
  }
  const rawBytes = data.slice(skip);
  const nullPos = rawBytes.indexOf(0x00);
  const textBytes = nullPos >= 0 ? rawBytes.slice(0, nullPos) : rawBytes;
  return new TextDecoder('ascii', { fatal: false }).decode(textBytes).trim();
}

export function formatBattery(levels: BatteryLevel[]): string {
  return levels
    .map((level) => `${level.name} ${level.percent}%${level.charging ? '+' : ''}`)
    .join('  ');
}

export function toHex(bytes: Uint8Array): string {
  return Array.from(bytes)
    .map((b) => b.toString(16).padStart(2, '0'))
    .join('');
}

export function fromHex(hex: string): Uint8Array {
  const clean = hex.replace(/[\s-]|0x/gi, '');
  if (clean.length % 2 !== 0) {
    throw new Error('Hex string must have an even number of digits');
  }
  const bytes = new Uint8Array(clean.length / 2);
  for (let i = 0; i < clean.length; i += 2) {
    bytes[i / 2] = parseInt(clean.substring(i, i + 2), 16);
  }
  return bytes;
}
