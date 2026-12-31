import {
  ancFrame,
  ancStatusFrame,
  ancCycleFrame,
  ancCycleStatusFrame,
  batteryFrame,
  firmwareFrame,
  productIdFrame,
  regionFrame,
  gesturesFrame,
  gestureSetFrame,
  deviceInfoFrame,
  featuresQueryFrame,
  featureSetFrame,
  eqGetFrame,
  eqSetFrame,
  customEqGetFrame,
  customEqSetFrame,
  bassBandsGetFrame,
  bassBandSetFrame,
  volEnhGetFrame,
  volEnhSetFrame,
  devicesGetFrame,
  deviceActionFrame,
  useTimeGetFrame,
  diagGetFrame,
  findBudsFrame,
  subscribeAllFrame,
  timeReplyFrame,
  encode,
} from './encoder';
import {
  CMD_ANC_SET,
  CMD_ANC_STATUS,
  CMD_BATTERY,
  CMD_FIRMWARE,
  CMD_PRODUCT_ID,
  CMD_REGION_GET,
  CMD_GESTURES,
  CMD_SETTINGS,
  CMD_DEVICE_INFO,
  CMD_FEATURES_GET,
  CMD_FEATURE_SET,
  CMD_EQ_GET,
  CMD_EQ_SET,
  CMD_CUSTOM_EQ_GET,
  CMD_CUSTOM_EQ_SET,
  CMD_BASS_BANDS_GET,
  CMD_BASS_BAND_SET,
  CMD_VOL_ENH_GET,
  CMD_VOL_ENH_SET,
  CMD_DEVICES_GET,
  CMD_DEVICE_ACTION,
  CMD_USE_TIME_GET,
  CMD_DIAG_GET,
  CMD_FIND_BUDS,
  CMD_NOTIFY_SUB_MULTI,
  ANC_MODES,
  T200_SWITCH_IDS,
} from './constants';
import {
  parseBattery,
  parseFirmware,
  parseFirmwareVersion,
  parseProductId,
  parseGestures,
  parseAncMode,
  parseAnc,
  parseFeatures,
  parseCustomEqs,
  parseBassBands,
  parseMultipointDevices,
  parseUseTime,
  parseRssi,
  parseAscii,
} from './parser';
import {
  DecodedFrame,
  BatteryLevel,
  GestureRow,
  CustomEqPreset,
  MultipointDevice,
  UseTime,
  RssiLevels,
  ProtocolError,
} from './types';

export interface TransportSender {
  send(data: Uint8Array): Promise<void>;
  onFrame(listener: (frame: DecodedFrame) => void): () => void;
}

interface PendingRequest {
  baseCmd: number;
  seq: number;
  resolve: (frame: DecodedFrame) => void;
  reject: (err: Error) => void;
  timer: ReturnType<typeof setTimeout>;
}

/**
 * ProtocolController handles serialized request queuing, sequence-aware
 * response matching (with baseCmd fallback for delayed T200 replies),
 * 3200ms timeouts, and push/request fan-out.
 */
export class ProtocolController {
  private seq = 0x10;
  private pushListeners: Set<(frame: DecodedFrame) => void> = new Set();
  private pendingQueue: Promise<unknown> = Promise.resolve();
  private pending: PendingRequest[] = [];

  constructor(private transport: TransportSender) {
    this.transport.onFrame((frame) => {
      if (frame.isPush || (!frame.isResponse && frame.cmd >= 0x0500)) {
        this.notifyPush(frame);
        return;
      }
      if (frame.isResponse) {
        this.resolveResponse(frame);
      }
    });
  }

  public nextSeq(): number {
    this.seq = (this.seq + 1) & 0xFF;
    return this.seq;
  }

  public onPush(listener: (frame: DecodedFrame) => void): () => void {
    this.pushListeners.add(listener);
    return () => this.pushListeners.delete(listener);
  }

  private notifyPush(frame: DecodedFrame) {
    for (const listener of this.pushListeners) {
      try {
        listener(frame);
      } catch (err) {
        console.error('Error in push listener:', err);
      }
    }
  }

  private resolveResponse(frame: DecodedFrame) {
    let idx = this.pending.findIndex(
      (req) => req.baseCmd === frame.baseCmd && req.seq === frame.seq
    );
    if (idx < 0) {
      // Fallback for devices replying out of order / mismatched seq
      idx = this.pending.findIndex((req) => req.baseCmd === frame.baseCmd);
    }
    if (idx >= 0) {
      const req = this.pending.splice(idx, 1)[0];
      clearTimeout(req.timer);
      req.resolve(frame);
    }
  }

  public cancelAll(reason: string = 'Connection closed') {
    const items = this.pending.splice(0, this.pending.length);
    for (const req of items) {
      clearTimeout(req.timer);
      req.reject(new ProtocolError(reason));
    }
  }

  public async executeCommand(
    frameBytes: Uint8Array,
    expectedBaseCmd: number,
    expectedSeq: number = -1,
    timeoutMs: number = 3200
  ): Promise<DecodedFrame> {
    const run = () =>
      new Promise<DecodedFrame>((resolve, reject) => {
        const timer = setTimeout(() => {
          const i = this.pending.indexOf(req);
          if (i >= 0) this.pending.splice(i, 1);
          reject(
            new ProtocolError(
              `Timeout waiting for response to 0x${expectedBaseCmd.toString(16)} after ${timeoutMs}ms`
            )
          );
        }, timeoutMs);

        const req: PendingRequest = {
          baseCmd: expectedBaseCmd,
          seq: expectedSeq >= 0 ? expectedSeq : frameBytes.length > 6 ? frameBytes[6] : -1,
          resolve,
          reject,
          timer,
        };
        this.pending.push(req);

        this.transport.send(frameBytes).catch((err) => {
          clearTimeout(timer);
          const i = this.pending.indexOf(req);
          if (i >= 0) this.pending.splice(i, 1);
          reject(err);
        });
      });

    const nextPromise = this.pendingQueue.then(run, run);
    this.pendingQueue = nextPromise.catch(() => {});
    return nextPromise;
  }

  public async subscribeAll(): Promise<boolean> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(subscribeAllFrame(seq), CMD_NOTIFY_SUB_MULTI, seq);
    return resp.data.length > 0 && resp.data[0] === 0;
  }

  public async replyTime(unixSeconds: number, seq: number): Promise<void> {
    await this.transport.send(timeReplyFrame(unixSeconds, seq));
  }

  public async setAnc(mode: number | string): Promise<{ success: boolean; status: number }> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(ancFrame(mode, seq), CMD_ANC_SET, seq);
    const status = resp.data.length > 0 ? resp.data[0] : -1;
    return { success: status === 0, status };
  }

  public async queryAncStatus(): Promise<{ mode: number | null; modeName: string }> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(ancStatusFrame(seq), CMD_ANC_STATUS, seq);
    const parsed = parseAnc(resp.data, true);
    const mode = parsed && parsed.action === 1 ? parsed.value : parseAncMode(resp.data);
    const modeName = mode !== null ? ANC_MODES[mode] || `0x${mode.toString(16)}` : 'unknown';
    return { mode, modeName };
  }

  public async queryAncCycleMask(): Promise<number | null> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(ancCycleStatusFrame(seq), CMD_ANC_STATUS, seq);
    const parsed = parseAnc(resp.data, true);
    return parsed && parsed.action === 2 ? parsed.value : null;
  }

  public async setAncCycleMask(mask: number): Promise<boolean> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(ancCycleFrame(mask, seq), CMD_ANC_SET, seq);
    return resp.data.length > 0 && resp.data[0] === 0;
  }

  public async queryBattery(): Promise<BatteryLevel[]> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(batteryFrame(seq), CMD_BATTERY, seq);
    return parseBattery(resp.data);
  }

  public async queryFirmware(): Promise<string[]> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(firmwareFrame(seq), CMD_FIRMWARE, seq);
    return parseFirmware(resp.data);
  }

  public async queryFirmwareVersion(): Promise<string> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(firmwareFrame(seq), CMD_FIRMWARE, seq);
    return parseFirmwareVersion(resp.data);
  }

  public async queryProductId(): Promise<string> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(productIdFrame(seq), CMD_PRODUCT_ID, seq);
    return parseProductId(resp.data);
  }

  public async queryRegion(): Promise<number> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(regionFrame(seq), CMD_REGION_GET, seq);
    return resp.data.length >= 2 && resp.data[0] === 0 ? resp.data[1] : 0;
  }

  public async queryFeatures(ids: readonly number[] = T200_SWITCH_IDS): Promise<Record<number, boolean>> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(featuresQueryFrame(ids, seq), CMD_FEATURES_GET, seq);
    return parseFeatures(resp.data, true);
  }

  public async setFeature(id: number, on: boolean): Promise<{ success: boolean; status: number }> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(featureSetFrame(id, on, seq), CMD_FEATURE_SET, seq);
    const status = resp.data.length > 0 ? resp.data[0] : -1;
    return { success: status === 0, status };
  }

  public async queryEqPreset(): Promise<number | null> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(eqGetFrame(seq), CMD_EQ_GET, seq);
    return resp.data.length >= 2 && resp.data[0] === 0 ? resp.data[1] : null;
  }

  public async setEqPreset(id: number): Promise<boolean> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(eqSetFrame(id, seq), CMD_EQ_SET, seq);
    return resp.data.length > 0 && resp.data[0] === 0;
  }

  public async queryCustomEqs(): Promise<CustomEqPreset[]> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(customEqGetFrame(seq), CMD_CUSTOM_EQ_GET, seq);
    return parseCustomEqs(resp.data, true);
  }

  public async writeCustomEq(
    action: 1 | 2 | 3,
    preset: CustomEqPreset
  ): Promise<{ success: boolean; status: number }> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(
      customEqSetFrame(action, preset, seq),
      CMD_CUSTOM_EQ_SET,
      seq
    );
    const status = resp.data.length > 0 ? resp.data[0] : -1;
    return { success: status === 0, status };
  }

  public async queryBassBands(): Promise<Record<number, number>> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(bassBandsGetFrame(seq), CMD_BASS_BANDS_GET, seq);
    return parseBassBands(resp.data);
  }

  public async setBassBand(band: number, level: number): Promise<boolean> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(bassBandSetFrame(band, level, seq), CMD_BASS_BAND_SET, seq);
    return resp.data.length > 0 && resp.data[0] === 0;
  }

  public async queryVolumeEnhancer(): Promise<boolean | null> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(volEnhGetFrame(seq), CMD_VOL_ENH_GET, seq);
    return resp.data.length >= 2 && resp.data[0] === 0 ? resp.data[1] === 1 : null;
  }

  public async setVolumeEnhancer(on: boolean): Promise<boolean> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(volEnhSetFrame(on, seq), CMD_VOL_ENH_SET, seq);
    return resp.data.length > 0 && resp.data[0] === 0;
  }

  public async queryDevices(): Promise<MultipointDevice[]> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(devicesGetFrame(seq), CMD_DEVICES_GET, seq);
    return parseMultipointDevices(resp.data, true);
  }

  public async setMultipointDeviceConnected(wireMac: Uint8Array, connect: boolean): Promise<boolean> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(
      deviceActionFrame(wireMac, connect, seq),
      CMD_DEVICE_ACTION,
      seq
    );
    return resp.data.length > 0 && resp.data[0] === 0;
  }

  public async queryGestures(): Promise<GestureRow[]> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(gesturesFrame(seq), CMD_GESTURES, seq);
    return parseGestures(resp.data);
  }

  /**
   * Note: T200 0x8401 ACK contains 4 stale trailing TX bytes.
   * Only check byte[0] === 0 and re-read 0x0108 immediately after.
   */
  public async setGesture(
    side: number,
    actionByte: number,
    fnCode: number
  ): Promise<{ ok: boolean; rows: GestureRow[]; matched: boolean }> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(
      gestureSetFrame(side, actionByte, fnCode, seq),
      CMD_SETTINGS,
      seq
    );
    const ok = resp.data.length > 0 && resp.data[0] === 0;
    const rows = await this.queryGestures();
    const targetType = 0x01 | ((actionByte & 0xFF) << 8);
    const matched = rows.some(
      (r) => r.side === side && r.gestureType === targetType && r.action === fnCode
    );
    return { ok, rows, matched };
  }

  public async queryUseTime(): Promise<UseTime | null> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(useTimeGetFrame(seq), CMD_USE_TIME_GET, seq);
    return parseUseTime(resp.data);
  }

  public async queryRssi(): Promise<RssiLevels> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(diagGetFrame(seq), CMD_DIAG_GET, seq);
    return parseRssi(resp.data);
  }

  public async setFindBuds(on: boolean): Promise<boolean> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(findBudsFrame(on, seq), CMD_FIND_BUDS, seq);
    return resp.data.length > 0 && resp.data[0] === 0;
  }

  public async queryDeviceInfo(): Promise<string> {
    const seq = this.nextSeq();
    const resp = await this.executeCommand(deviceInfoFrame(seq), CMD_DEVICE_INFO, seq);
    return parseAscii(resp.data, 1);
  }

  public async sendRaw(cmd: number, payload: Uint8Array = new Uint8Array(0)): Promise<DecodedFrame> {
    const seq = this.nextSeq();
    const frame = encode(cmd, payload, seq);
    return this.executeCommand(frame, cmd, seq);
  }
}
