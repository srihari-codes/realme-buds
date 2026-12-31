import { describe, it, expect } from 'vitest';
import * as p from '../src/protocol';

// Exact real captures from repo/tests/test_protocol.py
const ANC_SET = "aa0a00000404010300010108";
const ANC_ACK = "aa080000048401010000";
const ANC_QUERY = "aa0900000c011002000101";
const ANC_STATUS = "aa0b00000c8110040000010101";
const BATTERY_QUERY = "aa0700000601110000";
const BATTERY_REPLY = "aa0f000006811108000003026401640300";
const BATTERY_PUSH = "aa0f080004021b08000103015002500300";
const FIRMWARE_QUERY = "aa0700000501100000";
const FIRMWARE_REPLY =
  "aa2200000581101b000002312c322c312e312e302e34372c" +
  "322c322c312e312e302e3437";
const GESTURE_QUERY = "aa0700000801100000";
const GESTURE_REPLY =
  "aa2100000881101a000006010102010101030601010408" +
  "020102010201030602010408";
const DEVICE_INFO = "aa0b0000048105040000313134";

describe('Encode Tests', () => {
  it('encodes anc set frame correctly', () => {
    expect(p.toHex(p.ancFrame("anc", 0x01))).toBe(ANC_SET);
    expect(p.toHex(p.ancFrame(0x08, 0x01))).toBe(ANC_SET);
  });

  it('encodes battery query frame correctly', () => {
    expect(p.toHex(p.batteryFrame(0x11))).toBe(BATTERY_QUERY);
  });

  it('encodes firmware query frame correctly', () => {
    expect(p.toHex(p.firmwareFrame(0x10))).toBe(FIRMWARE_QUERY);
  });

  it('encodes gesture query frame correctly', () => {
    expect(p.toHex(p.gesturesFrame(0x10))).toBe(GESTURE_QUERY);
  });

  it('encodes ANC status query correctly', () => {
    expect(p.toHex(p.ancStatusFrame(0x10))).toBe(ANC_QUERY);
  });

  it('large payload uses two-byte varint', () => {
    // 256 bytes + 14 bytes = 270 bytes payload
    const payload = new Uint8Array(270);
    for (let i = 0; i < 256; i++) payload[i] = i;
    for (let i = 256; i < 270; i++) payload[i] = 0;

    const frame = p.encode(p.CMD_SETTINGS, payload, 0x10);
    expect(p.toHex(frame.slice(0, 4))).toBe("aa950200");
    expect(frame.length).toBe(280);

    const decoded = p.decode(frame);
    expect(p.toHex(decoded.data)).toBe(p.toHex(payload));
  });
});

describe('Decode Tests', () => {
  it('decodes ANC ack', () => {
    const frame = p.decode(p.fromHex(ANC_ACK));
    expect(frame.isResponse).toBe(true);
    expect(frame.isPush).toBe(false);
    expect(frame.baseCmd).toBe(p.CMD_ANC_SET);
    expect(frame.data).toEqual(new Uint8Array([0x00]));
    expect(frame.seq).toBe(0x01);
  });

  it('decodes battery reply', () => {
    const frame = p.decode(p.fromHex(BATTERY_REPLY));
    expect(frame.baseCmd).toBe(p.CMD_BATTERY);
    const levels = p.parseBattery(frame.data);
    expect(levels.map(x => ({ index: x.index, percent: x.percent, charging: x.charging }))).toEqual([
      { index: 2, percent: 100, charging: false },
      { index: 1, percent: 100, charging: false },
      { index: 3, percent: 0, charging: false },
    ]);
  });

  it('decodes battery push', () => {
    const frame = p.decode(p.fromHex(BATTERY_PUSH));
    expect(frame.isPush).toBe(true);
    expect(frame.baseCmd).toBe(p.CMD_BATTERY_PUSH);
    const levels = p.parseBattery(frame.data);
    expect(levels.map(x => ({ index: x.index, percent: x.percent, charging: x.charging }))).toEqual([
      { index: 1, percent: 80, charging: false },
      { index: 2, percent: 80, charging: false },
      { index: 3, percent: 0, charging: false },
    ]);
  });

  it('decodes firmware reply', () => {
    const frame = p.decode(p.fromHex(FIRMWARE_REPLY));
    expect(frame.baseCmd).toBe(p.CMD_FIRMWARE);
    expect(p.parseFirmware(frame.data)).toEqual([
      "1", "2", "1.1.0.47", "2", "2", "1.1.0.47"
    ]);
  });

  it('decodes gesture reply', () => {
    const frame = p.decode(p.fromHex(GESTURE_REPLY));
    expect(frame.baseCmd).toBe(p.CMD_GESTURES);
    const rows = p.parseGestures(frame.data);
    expect(rows.length).toBe(6);
    expect(rows[0]).toEqual({
      side: 1,
      sideName: 'left',
      gestureType: 0x0201,
      typeName: 'double',
      action: 1,
      actionName: 'Play / Pause'
    });
    expect(rows[rows.length - 1]).toEqual({
      side: 2,
      sideName: 'right',
      gestureType: 0x0401,
      typeName: 'hold',
      action: 8,
      actionName: 'ANC / Transparency Toggle'
    });
  });

  it('decodes ANC status', () => {
    const frame = p.decode(p.fromHex(ANC_STATUS));
    expect(frame.baseCmd).toBe(p.CMD_ANC_STATUS);
    expect(p.parseAncMode(frame.data)).toBe(0x01);
  });

  it('decodes device info', () => {
    const frame = p.decode(p.fromHex(DEVICE_INFO));
    expect(frame.baseCmd).toBe(p.CMD_DEVICE_INFO);
    expect(p.parseAscii(frame.data, 1)).toBe("114");
  });

  it('handles partial stream and reassembly', () => {
    const first = p.fromHex(ANC_QUERY);
    const second = p.batteryFrame(0x11);

    // Feed first + partial 5 bytes of second
    const combined1 = new Uint8Array(first.length + 5);
    combined1.set(first);
    combined1.set(second.slice(0, 5), first.length);

    const { frames: frames1, remainder: rem1 } = p.decodeStream(combined1);
    expect(frames1.length).toBe(1);
    expect(frames1[0].baseCmd).toBe(p.CMD_ANC_STATUS);
    expect(p.toHex(rem1)).toBe(p.toHex(second.slice(0, 5)));

    // Feed remaining bytes of second
    const combined2 = new Uint8Array(rem1.length + (second.length - 5));
    combined2.set(rem1);
    combined2.set(second.slice(5), rem1.length);

    const { frames: frames2, remainder: rem2 } = p.decodeStream(combined2);
    expect(frames2.length).toBe(1);
    expect(frames2[0].baseCmd).toBe(p.CMD_BATTERY);
    expect(rem2.length).toBe(0);
  });

  it('skips garbage before SOF', () => {
    const garbage = new Uint8Array([0x00, 0xFF, 0x12, 0x34]);
    const frameBytes = p.fromHex(ANC_ACK);
    const stream = new Uint8Array(garbage.length + frameBytes.length);
    stream.set(garbage);
    stream.set(frameBytes, garbage.length);

    const { frames, remainder } = p.decodeStream(stream);
    expect(frames.length).toBe(1);
    expect(frames[0].baseCmd).toBe(p.CMD_ANC_SET);
    expect(remainder.length).toBe(0);
  });

  it('rejects frame with invalid length', () => {
    const bad = new Uint8Array(p.fromHex(ANC_ACK));
    bad[7] = 0x02; // payload length altered
    expect(() => p.decode(bad)).toThrow();
  });
});

describe('T200 Live Hardware Capture Vectors & Safety Blocklist', () => {
  it('parses firmware version string cleanly', () => {
    const frame = p.decode(p.fromHex(FIRMWARE_REPLY));
    expect(p.parseFirmwareVersion(frame.data)).toBe('1.1.0.47');
  });

  it('parses product id 0x8103', () => {
    const raw = p.fromHex('00525406204504');
    expect(p.parseProductId(raw)).toBe('065452');
  });

  it('parses custom EQ 0x8122 with 50Hz first band', () => {
    const raw = p.fromHex(
      '000101fa060407437573746f6d3106320000fa0000e80300a00f00401f00803e00'
    );
    const list = p.parseCustomEqs(raw, true);
    expect(list.length).toBe(1);
    expect(list[0].id).toBe(4);
    expect(list[0].name).toBe('Custom1');
    expect(list[0].selected).toBe(true);
    expect(list[0].minGain).toBe(-6);
    expect(list[0].maxGain).toBe(6);
    expect(list[0].freqs).toEqual([50, 250, 1000, 4000, 8000, 16000]);
    expect(list[0].gains).toEqual([0, 0, 0, 0, 0, 0]);
  });

  it('encodes custom EQ write round-trip', () => {
    const frame = p.customEqSetFrame(
      2,
      {
        id: 4,
        name: 'Custom1',
        selected: true,
        minGain: -6,
        maxGain: 6,
        freqs: [50, 250, 1000, 4000, 8000, 16000],
        gains: [2, -1, 0, 1, 3, -2],
      },
      0x20
    );
    const decoded = p.decode(frame);
    expect(decoded.baseCmd).toBe(p.CMD_CUSTOM_EQ_SET);
    expect(decoded.data[0]).toBe(2);
    expect(decoded.data[3]).toBe(4);
  });

  it('parses 3-band Dynamic Audio 0x812C', () => {
    const raw = p.fromHex('0003fb050201fb05ff02fb050303');
    expect(p.parseBassBands(raw)).toEqual({ 1: 2, 2: -1, 3: 3 });
  });

  it('parses multipoint devices 0x8112', () => {
    const raw = p.fromHex(
      '00024c496c3a05740a0201076b7562756e74752222cf63408309020006707265666978'
    );
    const devs = p.parseMultipointDevices(raw, true);
    expect(devs.length).toBe(2);
    expect(devs[0].name).toBe('kubuntu');
    expect(devs[0].isThisDevice).toBe(true);
    expect(devs[0].isConnected).toBe(true);
    expect(devs[0].mac).toBe('74:05:3A:6C:49:4C');
    expect(devs[1].name).toBe('prefix');
    expect(devs[1].isThisDevice).toBe(false);
    expect(devs[1].mac).toBe('83:40:63:CF:22:22');
  });

  it('parses hardware use time 0x8128', () => {
    const raw = p.fromHex('0003017a00000002790000000300000000');
    expect(p.parseUseTime(raw)).toEqual({
      leftMinutes: 122,
      rightMinutes: 121,
      caseMinutes: 0,
    });
  });

  it('parses RSSI L/R from 0x8129 diagnostics', () => {
    const raw = p.fromHex('000a01000801bc02c3090f');
    expect(p.parseRssi(raw)).toEqual({ left: -68, right: -61 });
  });

  it('parses linked history push 0x0204 F2', () => {
    const raw = p.fromHex('f2014c496c3a05740500076b7562756e7475');
    const hist = p.parseLinkedHistory(raw);
    expect(hist).toEqual([
      { mac: '74:05:3A:6C:49:4C', times: 5, name: 'kubuntu' },
    ]);
  });

  it('enforces hard safety blocklist in encode()', () => {
    expect(() => p.encode(0x0300, [])).toThrow();
    expect(() => p.encode(0x0308, [])).toThrow();
    expect(() => p.encode(0x0F00, [])).toThrow();
    expect(() => p.encode(0x040E, [])).toThrow();
    expect(() => p.encode(0x0403, [0x17, 0x01])).toThrow();
    expect(() => p.encode(0x040B, [0x01, 1, 2, 3, 4, 5, 6, 0x02])).toThrow();
    // Allowed multipoint disconnect/connect pass safety check
    expect(() => p.deviceActionFrame(new Uint8Array([1, 2, 3, 4, 5, 6]), false)).not.toThrow();
    expect(() => p.deviceActionFrame(new Uint8Array([1, 2, 3, 4, 5, 6]), true)).not.toThrow();
  });
});
