import {
  SOF,
  FLAG_COMMAND,
  FLAG_PUSH,
  FIXED_HEADER,
  CMD_PRODUCT_ID,
  CMD_ANC_SET,
  CMD_ANC_STATUS,
  CMD_BATTERY,
  CMD_FIRMWARE,
  CMD_GESTURES,
  CMD_DEVICE_INFO,
  CMD_FEATURES_GET,
  CMD_FEATURE_SET,
  CMD_EQ_GET,
  CMD_EQ_SET,
  CMD_VOL_ENH_GET,
  CMD_VOL_ENH_SET,
  CMD_DEVICES_GET,
  CMD_DEVICE_ACTION,
  CMD_REGION_GET,
  CMD_CUSTOM_EQ_GET,
  CMD_CUSTOM_EQ_SET,
  CMD_USE_TIME_GET,
  CMD_DIAG_GET,
  CMD_BASS_BANDS_GET,
  CMD_BASS_BAND_SET,
  CMD_NOTIFY_SUB_MULTI,
  CMD_FIND_BUDS,
  CMD_SETTINGS,
  CMD_TIME_REQ,
  T200_SWITCH_IDS,
  ANC_SET_VALUES
} from './constants';
import { CustomEqPreset, ProtocolError } from './types';

/**
 * Hard safety blocklist against OTA, debug memory, calibration overwrite,
 * reboot/power-saving restart, and destructive unpair/forget actions.
 */
export function assertSafe(cmd: number, payload: Uint8Array): void {
  const base = cmd & 0x7FFF;
  if (base >= 0x0300 && base <= 0x0308) {
    throw new ProtocolError(`Blocked unsafe OTA command 0x${cmd.toString(16).padStart(4, '0')}`);
  }
  if (base === 0x0F00) {
    throw new ProtocolError('Blocked unsafe debug command 0x0f00');
  }
  if (base === 0x0402 || base === 0x0408 || base === 0x0409) {
    throw new ProtocolError(`Blocked unsafe unknown command 0x${cmd.toString(16).padStart(4, '0')}`);
  }
  if (base === 0x040E || base === 0x0411 || base === 0x0412 || base === 0x0415) {
    throw new ProtocolError(`Blocked calibration write 0x${cmd.toString(16).padStart(4, '0')}`);
  }
  if (base === CMD_FEATURE_SET && payload.length > 0 && payload[0] === 0x17) {
    throw new ProtocolError('Blocked power-saving switch 0x17 (restarts earbuds)');
  }
  if (base === CMD_DEVICE_ACTION && payload.length >= 8 && payload[7] === 0x02) {
    throw new ProtocolError('Blocked destructive multipoint forget action');
  }
}

/**
 * Write an unsigned integer as LEB128 varint bytes.
 */
export function writeVarint(value: number): Uint8Array {
  if (value < 0) {
    throw new Error("length cannot be negative");
  }
  const out: number[] = [];
  while (true) {
    const byte = value & 0x7F;
    value >>>= 7;
    if (value > 0) {
      out.push(byte | 0x80);
    } else {
      out.push(byte);
      return new Uint8Array(out);
    }
  }
}

/**
 * Build one AA frame:
 * AA | LEN (LEB128) | FLAG | 00 | CAT | SUB | SEQ | DLEN (u16le) | DATA
 */
export function encode(
  cmd: number,
  data: Uint8Array | number[] = new Uint8Array(0),
  seq: number = 0x01,
  flag: number = FLAG_COMMAND
): Uint8Array {
  if (cmd < 0 || cmd > 0xFFFF) {
    throw new Error(`command out of range: 0x${cmd.toString(16)}`);
  }
  if (seq < 0 || seq > 0xFF) {
    throw new Error("sequence byte must be 0..255");
  }
  if (flag !== FLAG_COMMAND && flag !== FLAG_PUSH) {
    throw new Error("flag must be 0x00 or 0x08");
  }

  const payload = data instanceof Uint8Array ? data : new Uint8Array(data);
  assertSafe(cmd, payload);

  const length = FIXED_HEADER + payload.length;
  const category = cmd & 0xFF;
  const subcommand = (cmd >> 8) & 0xFF;
  const varintBytes = writeVarint(length);

  const frame = new Uint8Array(1 + varintBytes.length + length);
  let pos = 0;

  frame[pos++] = SOF;
  frame.set(varintBytes, pos);
  pos += varintBytes.length;

  frame[pos++] = flag;
  frame[pos++] = 0x00;
  frame[pos++] = category;
  frame[pos++] = subcommand;
  frame[pos++] = seq & 0xFF;
  frame[pos++] = payload.length & 0xFF;
  frame[pos++] = (payload.length >> 8) & 0xFF;

  if (payload.length > 0) {
    frame.set(payload, pos);
  }

  return frame;
}

export function subscribeAllFrame(seq: number = 0x01): Uint8Array {
  return encode(
    CMD_NOTIFY_SUB_MULTI,
    [9, 0x01, 0x02, 0x03, 0x04, 0x05, 0x06, 0x0D, 0xF1, 0xF4],
    seq
  );
}

export function ancFrame(mode: number | string, seq: number = 0x01): Uint8Array {
  let modeByte: number;
  if (typeof mode === 'string') {
    const key = mode.toLowerCase();
    if (!(key in ANC_SET_VALUES)) {
      const choices = Object.keys(ANC_SET_VALUES).sort().join(', ');
      throw new Error(`unknown ANC mode ${JSON.stringify(mode)}; choose ${choices}`);
    }
    modeByte = ANC_SET_VALUES[key];
  } else {
    modeByte = mode & 0xFF;
  }
  return encode(CMD_ANC_SET, [0x01, 0x01, modeByte], seq);
}

export function ancStatusFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_ANC_STATUS, [0x01, 0x01], seq);
}

export function ancCycleFrame(mask: number, seq: number = 0x01): Uint8Array {
  return encode(CMD_ANC_SET, [0x02, 0x01, mask & 0xFF], seq);
}

export function ancCycleStatusFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_ANC_STATUS, [0x02, 0x01], seq);
}

export function batteryFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_BATTERY, [], seq);
}

export function firmwareFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_FIRMWARE, [], seq);
}

export function productIdFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_PRODUCT_ID, [], seq);
}

export function regionFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_REGION_GET, [], seq);
}

export function gesturesFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_GESTURES, [], seq);
}

export function gestureSetFrame(
  side: number,
  action: number,
  fnCode: number,
  seq: number = 0x01
): Uint8Array {
  return encode(CMD_SETTINGS, [0x01, side & 0xFF, 0x01, action & 0xFF, fnCode & 0xFF], seq);
}

export function deviceInfoFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_DEVICE_INFO, [], seq);
}

export function featuresQueryFrame(
  ids: readonly number[] = T200_SWITCH_IDS,
  seq: number = 0x01
): Uint8Array {
  const payload = new Uint8Array(1 + ids.length);
  payload[0] = ids.length & 0xFF;
  for (let i = 0; i < ids.length; i++) {
    payload[i + 1] = ids[i] & 0xFF;
  }
  return encode(CMD_FEATURES_GET, payload, seq);
}

export function featureSetFrame(id: number, on: boolean, seq: number = 0x01): Uint8Array {
  return encode(CMD_FEATURE_SET, [id & 0xFF, on ? 0x01 : 0x00], seq);
}

export function eqGetFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_EQ_GET, [], seq);
}

export function eqSetFrame(presetId: number, seq: number = 0x01): Uint8Array {
  return encode(CMD_EQ_SET, [presetId & 0xFF], seq);
}

export function customEqGetFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_CUSTOM_EQ_GET, [], seq);
}

/**
 * action: 1 = create, 2 = save & select, 3 = delete
 */
export function customEqSetFrame(
  action: 1 | 2 | 3,
  preset: CustomEqPreset,
  seq: number = 0x01
): Uint8Array {
  const textEnc = new TextEncoder();
  const fullName = textEnc.encode(preset.name);
  const nameBytes = fullName.length > 20 ? fullName.slice(0, 20) : fullName;
  const bandCount = Math.min(preset.freqs.length, preset.gains.length);

  const payload = new Uint8Array(6 + nameBytes.length + bandCount * 3);
  let p = 0;
  payload[p++] = action & 0xFF;
  payload[p++] = preset.minGain & 0xFF;
  payload[p++] = preset.maxGain & 0xFF;
  payload[p++] = (action === 1 ? 0 : preset.id) & 0xFF;
  payload[p++] = nameBytes.length & 0xFF;
  payload.set(nameBytes, p);
  p += nameBytes.length;
  payload[p++] = bandCount & 0xFF;
  for (let i = 0; i < bandCount; i++) {
    const f = preset.freqs[i];
    payload[p++] = f & 0xFF;
    payload[p++] = (f >> 8) & 0xFF;
    payload[p++] = preset.gains[i] & 0xFF;
  }
  return encode(CMD_CUSTOM_EQ_SET, payload, seq);
}

export function bassBandsGetFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_BASS_BANDS_GET, [], seq);
}

export function bassBandSetFrame(band: number, level: number, seq: number = 0x01): Uint8Array {
  return encode(CMD_BASS_BAND_SET, [0xFB, 0x05, level & 0xFF, band & 0xFF], seq);
}

export function volEnhGetFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_VOL_ENH_GET, [], seq);
}

export function volEnhSetFrame(on: boolean, seq: number = 0x01): Uint8Array {
  return encode(CMD_VOL_ENH_SET, [on ? 0x01 : 0x00], seq);
}

export function devicesGetFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_DEVICES_GET, [], seq);
}

/**
 * Connect (true -> action 1) or disconnect (false -> action 0) a multipoint peer.
 * Destructive forget (action 2) is intentionally impossible here and blocked in assertSafe.
 */
export function deviceActionFrame(
  wireMac: Uint8Array,
  connect: boolean,
  seq: number = 0x01
): Uint8Array {
  if (wireMac.length !== 6) {
    throw new Error('MAC address must be 6 bytes');
  }
  const payload = new Uint8Array(8);
  payload[0] = 0x01;
  payload.set(wireMac, 1);
  payload[7] = connect ? 0x01 : 0x00;
  return encode(CMD_DEVICE_ACTION, payload, seq);
}

export function useTimeGetFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_USE_TIME_GET, [], seq);
}

export function diagGetFrame(seq: number = 0x01): Uint8Array {
  return encode(CMD_DIAG_GET, [12, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12], seq);
}

export function findBudsFrame(on: boolean, seq: number = 0x01): Uint8Array {
  return encode(CMD_FIND_BUDS, [on ? 0x01 : 0x00], seq);
}

export function timeReplyFrame(unixSeconds: number, seq: number): Uint8Array {
  const s = Math.floor(unixSeconds) >>> 0;
  return encode(
    CMD_TIME_REQ | 0x8000,
    [0x00, s & 0xFF, (s >>> 8) & 0xFF, (s >>> 16) & 0xFF, (s >>> 24) & 0xFF],
    seq
  );
}
