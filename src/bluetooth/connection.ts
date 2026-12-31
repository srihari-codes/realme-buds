import { BluetoothSerialTransport } from './transport';
import { DeviceDiscovery } from './device-discovery';
import { UsageStore, DailyUsageEntry } from './usage-store';
import { phoneRinger } from './phone-ringer';
import { macroRunner } from './macros';
import { diagnostics } from './diagnostics';
import { ProtocolController } from '../protocol/commands';
import {
  AncModeKey,
  BatteryLevel,
  ConnectionState,
  CustomEqPreset,
  DecodedFrame,
  GestureRow,
  LinkedHistoryEntry,
  MultipointDevice,
  ancModeFromWire,
} from '../protocol/types';
import {
  CMD_BASS_BAND_PUSH,
  CMD_BATTERY_PUSH,
  CMD_CUSTOM_EQ_PUSH,
  CMD_EQ_PUSH,
  CMD_FEATURE_PUSH,
  CMD_FIND_PHONE_REQ,
  CMD_TIME_REQ,
  FEAT_DUAL_CONN,
  FEAT_DYNAMIC_AUDIO,
  FEAT_FIND_PHONE,
  FEAT_GAME_MODE,
  FEAT_HI_DEF,
  FEAT_SPATIAL,
  FEAT_VOCAL_ENHANCE,
} from '../protocol/constants';
import {
  parseAnc,
  parseBattery,
  parseCustomEqs,
  parseFeatures,
  parseLinkedHistory,
  parseMultipointDevices,
} from '../protocol/parser';

export interface BudsState {
  connectionState: ConnectionState;
  deviceName: string;
  firmware: string;
  productId: string;
  region: number;
  batteryLeft: BatteryLevel | null;
  batteryRight: BatteryLevel | null;
  batteryCase: BatteryLevel | null;
  ancRaw: number;
  ancMode: AncModeKey;
  ancCycleMask: number;
  eqCurrentId: number;
  customEqs: CustomEqPreset[];
  dynamicAudioOn: boolean;
  dynamicLow: number;
  dynamicMid: number;
  dynamicHigh: number;
  spatialAudioOn: boolean;
  volumeEnhancerOn: boolean;
  hiDefOn: boolean;
  gameModeOn: boolean;
  dualConnectionOn: boolean;
  findPhoneOn: boolean;
  vocalEnhanceOn: boolean;
  multipointDevices: MultipointDevice[];
  linkedHistory: LinkedHistoryEntry[];
  gestures: GestureRow[];
  hwUseLeft: number;
  hwUseRight: number;
  hwUseCase: number;
  localConnectedSec: number;
  localAudioSec: number;
  todayConnectedSec: number;
  todayAudioSec: number;
  dailyHistory: DailyUsageEntry[];
  rssiLeft: number | null;
  rssiRight: number | null;
  isRefreshing: boolean;
  isRingingPhone: boolean;
  lastConnectFailed: boolean;
  statusMessage: string | null;
  logs: string[];
  webSerialSupported: boolean;
}

export type StateChangeListener = (state: BudsState) => void;

function timeStamp(): string {
  const d = new Date();
  const hh = String(d.getHours()).padStart(2, '0');
  const mm = String(d.getMinutes()).padStart(2, '0');
  const ss = String(d.getSeconds()).padStart(2, '0');
  return `${hh}:${mm}:${ss}`;
}

export class BudsConnection {
  private static instance: BudsConnection;
  private transport: BluetoothSerialTransport;
  private controller: ProtocolController;
  private usageStore = new UsageStore();
  private pollInterval: ReturnType<typeof setInterval> | null = null;
  private listeners: Set<StateChangeListener> = new Set();
  private userDisconnected = false;
  private state: BudsState;

  private constructor() {
    this.transport = new BluetoothSerialTransport();
    this.controller = new ProtocolController(this.transport);
    this.state = {
      connectionState: 'disconnected',
      deviceName: 'Realme Buds T200',
      firmware: '—',
      productId: '065452',
      region: 0,
      batteryLeft: null,
      batteryRight: null,
      batteryCase: null,
      ancRaw: 0x01,
      ancMode: 'off',
      ancCycleMask: 0x0B,
      eqCurrentId: 0x00,
      customEqs: [],
      dynamicAudioOn: false,
      dynamicLow: 0,
      dynamicMid: 0,
      dynamicHigh: 0,
      spatialAudioOn: false,
      volumeEnhancerOn: false,
      hiDefOn: false,
      gameModeOn: false,
      dualConnectionOn: true,
      findPhoneOn: false,
      vocalEnhanceOn: false,
      multipointDevices: [],
      linkedHistory: [],
      gestures: [],
      hwUseLeft: 0,
      hwUseRight: 0,
      hwUseCase: 0,
      localConnectedSec: this.usageStore.totalConnectedSec(),
      localAudioSec: this.usageStore.totalAudioSec(),
      todayConnectedSec: this.usageStore.todayConnectedSec(),
      todayAudioSec: this.usageStore.todayAudioSec(),
      dailyHistory: this.usageStore.last7Days(),
      rssiLeft: null,
      rssiRight: null,
      isRefreshing: false,
      isRingingPhone: phoneRinger.isRinging(),
      lastConnectFailed: false,
      statusMessage: null,
      logs: [],
      webSerialSupported: DeviceDiscovery.isSupported(),
    };

    phoneRinger.onChange((ringing) => {
      this.updateState({ isRingingPhone: ringing });
    });

    this.setupTransportHandlers();
  }

  public static getInstance(): BudsConnection {
    if (!BudsConnection.instance) {
      BudsConnection.instance = new BudsConnection();
    }
    return BudsConnection.instance;
  }

  private setupTransportHandlers() {
    this.transport.onDisconnect(() => {
      this.controller.cancelAll('Link closed');
      this.stopPolling();
      this.appendLog(this.userDisconnected ? 'Disconnected by user' : 'Connection dropped');
      this.updateState({
        connectionState: 'disconnected',
        statusMessage: this.userDisconnected ? 'Disconnected' : 'Disconnected',
      });
    });

    this.transport.onError((err) => {
      diagnostics.log('bluetooth', 'error', err.message);
      this.appendLog(`Link error: ${err.message}`);
    });

    this.controller.onPush((frame) => {
      this.handleDevicePush(frame);
    });
  }

  private appendLog(message: string) {
    const line = `[${timeStamp()}] ${message}`;
    const nextLogs = [...this.state.logs, line].slice(-120);
    this.updateState({ logs: nextLogs });
  }

  private syncUsage() {
    this.updateState({
      localConnectedSec: this.usageStore.totalConnectedSec(),
      localAudioSec: this.usageStore.totalAudioSec(),
      todayConnectedSec: this.usageStore.todayConnectedSec(),
      todayAudioSec: this.usageStore.todayAudioSec(),
      dailyHistory: this.usageStore.last7Days(),
    });
  }

  public resetLocalUsage() {
    this.usageStore.reset();
    this.syncUsage();
    this.appendLog('Local usage history cleared');
  }

  public getState(): BudsState {
    return this.state;
  }

  public subscribe(listener: StateChangeListener): () => void {
    this.listeners.add(listener);
    listener(this.state);
    return () => this.listeners.delete(listener);
  }

  private updateState(partial: Partial<BudsState>) {
    const nextAncRaw = partial.ancRaw !== undefined ? partial.ancRaw : this.state.ancRaw;
    this.state = {
      ...this.state,
      ...partial,
      ancMode: ancModeFromWire(nextAncRaw),
    };
    for (const listener of this.listeners) {
      try {
        listener(this.state);
      } catch (err) {
        console.error('Error in state subscriber:', err);
      }
    }
  }

  private handleDevicePush(frame: DecodedFrame) {
    if (frame.cmd === CMD_TIME_REQ) {
      void this.controller.replyTime(Date.now() / 1000, frame.seq).catch(() => {});
      return;
    }

    if (frame.cmd === CMD_FIND_PHONE_REQ) {
      const sub = frame.data.length > 0 ? frame.data[0] : -1;
      if (sub === 0x05) {
        phoneRinger.ring();
        this.appendLog('Find My Phone triggered');
        this.updateState({ statusMessage: 'Find My Phone ringing!' });
      } else if (sub === 0x06) {
        phoneRinger.stop();
        this.appendLog('Find My Phone stopped');
        this.updateState({ statusMessage: 'Find My Phone stopped' });
      }
      return;
    }

    if (frame.cmd === CMD_FEATURE_PUSH) {
      this.applyFeatureMap(parseFeatures(frame.data, false));
      return;
    }

    if (frame.cmd === CMD_EQ_PUSH && frame.data.length > 0) {
      this.updateState({ eqCurrentId: frame.data[0] });
      return;
    }

    if (frame.cmd === CMD_CUSTOM_EQ_PUSH) {
      const list = parseCustomEqs(frame.data, false);
      if (list.length > 0) this.updateState({ customEqs: list });
      return;
    }

    if (frame.cmd === CMD_BASS_BAND_PUSH && frame.data.length >= 4) {
      const raw = frame.data[2];
      const level = raw >= 128 ? raw - 256 : raw;
      const band = frame.data[3];
      if (band === 1) this.updateState({ dynamicLow: level });
      else if (band === 2) this.updateState({ dynamicMid: level });
      else if (band === 3) this.updateState({ dynamicHigh: level });
      return;
    }

    if (frame.baseCmd === CMD_BATTERY_PUSH && frame.data.length > 0) {
      const subtype = frame.data[0];
      if (subtype === 0x01) {
        this.applyBattery(parseBattery(frame.data));
      } else if (subtype === 0x03) {
        const parsed = parseAnc(frame.data, false);
        if (parsed) {
          if (parsed.action === 1) this.updateState({ ancRaw: parsed.value });
          else if (parsed.action === 2) this.updateState({ ancCycleMask: parsed.value });
        }
      } else if (subtype === 0x05 && frame.data.length >= 2) {
        this.updateState({ gameModeOn: frame.data[1] === 1 });
      } else if (subtype === 0x06) {
        this.updateState({ multipointDevices: parseMultipointDevices(frame.data, false) });
      } else if (subtype === 0xF1 && frame.data.length >= 5) {
        const side = frame.data[1];
        const act = frame.data[3];
        const label = `${side === 1 ? 'Left' : 'Right'} bud tap event`;
        const ran = macroRunner.handleTapEvent(side, act);
        this.appendLog(ran ? `${label} → ${ran}` : label);
        if (ran) this.updateState({ statusMessage: ran });
      } else if (subtype === 0xF2) {
        const history = parseLinkedHistory(frame.data);
        if (history.length > 0) this.updateState({ linkedHistory: history });
      }
    }
  }

  private applyBattery(levels: BatteryLevel[]) {
    if (levels.length === 0) return;
    let left = this.state.batteryLeft;
    let right = this.state.batteryRight;
    let cse = this.state.batteryCase;
    for (const cell of levels) {
      if (cell.index === 1) left = cell;
      else if (cell.index === 2) right = cell;
      else if (cell.index === 3 && (cell.percent > 0 || cse === null)) cse = cell;
    }
    this.updateState({ batteryLeft: left, batteryRight: right, batteryCase: cse });
  }

  private applyFeatureMap(map: Record<number, boolean>) {
    const partial: Partial<BudsState> = {};
    if (FEAT_GAME_MODE in map) partial.gameModeOn = map[FEAT_GAME_MODE];
    if (FEAT_VOCAL_ENHANCE in map) partial.vocalEnhanceOn = map[FEAT_VOCAL_ENHANCE];
    if (FEAT_DUAL_CONN in map) partial.dualConnectionOn = map[FEAT_DUAL_CONN];
    if (FEAT_HI_DEF in map) partial.hiDefOn = map[FEAT_HI_DEF];
    if (FEAT_SPATIAL in map) partial.spatialAudioOn = map[FEAT_SPATIAL];
    if (FEAT_DYNAMIC_AUDIO in map) partial.dynamicAudioOn = map[FEAT_DYNAMIC_AUDIO];
    if (FEAT_FIND_PHONE in map) partial.findPhoneOn = map[FEAT_FIND_PHONE];
    if (Object.keys(partial).length > 0) {
      this.updateState(partial);
    }
  }

  public async connect(
    mode: 'auto' | 'filtered' | 'unfiltered' = 'auto',
    preferChooser: boolean = false
  ): Promise<void> {
    if (this.state.connectionState === 'connecting' || this.state.connectionState === 'connected') {
      return;
    }
    this.userDisconnected = false;
    this.updateState({
      connectionState: 'connecting',
      lastConnectFailed: false,
      statusMessage: 'Connecting…',
    });

    let openTimer: ReturnType<typeof setTimeout> | null = null;
    try {
      const port = await DeviceDiscovery.requestPort(mode, preferChooser || this.state.lastConnectFailed);
      const transport = new BluetoothSerialTransport(port);
      this.transport = transport;
      this.controller = new ProtocolController(transport);
      this.setupTransportHandlers();

      const openPromise = transport.open(115200);
      const timeoutPromise = new Promise<never>((_, reject) => {
        openTimer = setTimeout(() => reject(new Error('Connection timed out')), 7500);
      });
      await Promise.race([openPromise, timeoutPromise]);
      if (openTimer) clearTimeout(openTimer);

      this.updateState({
        connectionState: 'connected',
        lastConnectFailed: false,
        statusMessage: 'Connected',
      });
      this.appendLog('Connected to Realme Buds T200');

      await this.controller.subscribeAll().catch(() => {});
      await this.refreshAllInternal();
      this.startPolling();
    } catch (err: unknown) {
      if (openTimer) clearTimeout(openTimer);
      const msg = err instanceof Error ? err.message : String(err);
      const cancelled =
        msg.toLowerCase().includes('no port selected') || msg.toLowerCase().includes('cancelled');
      this.updateState({
        connectionState: 'disconnected',
        lastConnectFailed: !cancelled,
        statusMessage: cancelled
          ? 'Disconnected'
          : msg.toLowerCase().includes('timed out')
            ? 'Connection timed out'
            : 'Disconnected',
      });
      if (!cancelled) {
        this.appendLog(`Connect failed: ${msg}`);
        throw err;
      }
    }
  }

  public async disconnect(): Promise<void> {
    this.userDisconnected = true;
    this.stopPolling();
    this.controller.cancelAll('Disconnected');
    await this.transport.close();
    this.updateState({
      connectionState: 'disconnected',
      statusMessage: 'Disconnected',
    });
  }

  private startPolling() {
    this.stopPolling();
    this.pollInterval = setInterval(() => {
      if (this.state.connectionState !== 'connected') return;
      this.usageStore.addTick(15, false);
      this.syncUsage();
      void this.refreshLight();
    }, 15_000);
  }

  private stopPolling() {
    if (this.pollInterval) {
      clearInterval(this.pollInterval);
      this.pollInterval = null;
    }
  }

  public async refreshAll(): Promise<void> {
    const start = Date.now();
    this.updateState({ isRefreshing: true });
    try {
      if (this.state.connectionState === 'connected') {
        await this.refreshAllInternal();
      }
    } finally {
      const wait = Math.max(0, 650 - (Date.now() - start));
      if (wait > 0) await new Promise((r) => setTimeout(r, wait));
      this.updateState({ isRefreshing: false });
    }
  }

  private async refreshLight() {
    if (this.state.connectionState !== 'connected') return;
    await this.controller.queryBattery().then((l) => this.applyBattery(l)).catch(() => {});
    await this.controller
      .queryAncStatus()
      .then((res) => {
        if (res.mode !== null) this.updateState({ ancRaw: res.mode });
      })
      .catch(() => {});
    await this.controller
      .queryUseTime()
      .then((u) => {
        if (u) {
          this.updateState({
            hwUseLeft: u.leftMinutes,
            hwUseRight: u.rightMinutes,
            hwUseCase: u.caseMinutes,
          });
        }
      })
      .catch(() => {});
    await this.controller
      .queryRssi()
      .then((r) => {
        if (r.left !== null || r.right !== null) {
          this.updateState({ rssiLeft: r.left, rssiRight: r.right });
        }
      })
      .catch(() => {});
  }

  private async refreshAllInternal() {
    await this.controller.queryProductId().then((id) => this.updateState({ productId: id })).catch(() => {});
    await this.controller.queryFirmwareVersion().then((fw) => this.updateState({ firmware: fw })).catch(() => {});
    await this.controller.queryRegion().then((region) => this.updateState({ region })).catch(() => {});
    await this.controller.queryBattery().then((l) => this.applyBattery(l)).catch(() => {});
    await this.controller
      .queryAncStatus()
      .then((res) => {
        if (res.mode !== null) this.updateState({ ancRaw: res.mode });
      })
      .catch(() => {});
    await this.controller
      .queryAncCycleMask()
      .then((mask) => {
        if (mask !== null) this.updateState({ ancCycleMask: mask });
      })
      .catch(() => {});
    await this.controller.queryFeatures().then((m) => this.applyFeatureMap(m)).catch(() => {});
    await this.controller
      .queryEqPreset()
      .then((id) => {
        if (id !== null) this.updateState({ eqCurrentId: id });
      })
      .catch(() => {});
    await this.controller.queryCustomEqs().then((list) => this.updateState({ customEqs: list })).catch(() => {});
    await this.controller
      .queryBassBands()
      .then((m) => {
        this.updateState({
          dynamicLow: m[1] ?? this.state.dynamicLow,
          dynamicMid: m[2] ?? this.state.dynamicMid,
          dynamicHigh: m[3] ?? this.state.dynamicHigh,
        });
      })
      .catch(() => {});
    await this.controller
      .queryVolumeEnhancer()
      .then((on) => {
        if (on !== null) this.updateState({ volumeEnhancerOn: on });
      })
      .catch(() => {});
    await this.controller
      .queryDevices()
      .then((devs) => this.updateState({ multipointDevices: devs }))
      .catch(() => {});
    await this.controller
      .queryGestures()
      .then((rows) => {
        if (rows.length > 0) this.updateState({ gestures: rows });
      })
      .catch(() => {});
    await this.controller
      .queryUseTime()
      .then((u) => {
        if (u) {
          this.updateState({
            hwUseLeft: u.leftMinutes,
            hwUseRight: u.rightMinutes,
            hwUseCase: u.caseMinutes,
          });
        }
      })
      .catch(() => {});
    await this.controller
      .queryRssi()
      .then((r) => this.updateState({ rssiLeft: r.left, rssiRight: r.right }))
      .catch(() => {});
    this.appendLog(`State synced (firmware ${this.state.firmware})`);
  }

  // --- Controls ---
  public async setAncMode(modeByte: number): Promise<{ ok: boolean; message?: string }> {
    if (this.state.connectionState !== 'connected') return { ok: false, message: 'Connect earbuds first' };
    try {
      const res = await this.controller.setAnc(modeByte);
      if (res.success) {
        this.updateState({ ancRaw: modeByte });
        const check = await this.controller.queryAncStatus().catch(() => null);
        if (check?.mode !== null && check?.mode !== undefined) {
          this.updateState({ ancRaw: check.mode });
        }
        this.appendLog('Noise control updated');
        return { ok: true };
      }
      const message =
        res.status === 1
          ? 'Take both earbuds out of the case to switch Noise Control.'
          : 'Earbuds rejected this noise control mode.';
      this.appendLog(message);
      return { ok: false, message };
    } catch (err) {
      return { ok: false, message: err instanceof Error ? err.message : String(err) };
    }
  }

  public async setAncCycleMask(mask: number): Promise<boolean> {
    if (this.state.connectionState !== 'connected' || mask === 0) return false;
    try {
      const ok = await this.controller.setAncCycleMask(mask);
      if (ok) {
        const readback = await this.controller.queryAncCycleMask().catch(() => null);
        this.updateState({ ancCycleMask: readback ?? mask });
        this.appendLog('Hold cycle updated');
      }
      return ok;
    } catch {
      return false;
    }
  }

  public async setBuiltInEq(id: number): Promise<boolean> {
    if (this.state.connectionState !== 'connected') return false;
    try {
      const ok = await this.controller.setEqPreset(id);
      if (ok) {
        const cur = (await this.controller.queryEqPreset().catch(() => null)) ?? id;
        this.updateState({
          eqCurrentId: cur,
          customEqs: this.state.customEqs.map((p) => ({ ...p, selected: p.id === cur })),
        });
        this.appendLog('EQ preset updated');
      }
      return ok;
    } catch {
      return false;
    }
  }

  public async saveCustomEq(preset: CustomEqPreset, createNew: boolean = false): Promise<boolean> {
    if (this.state.connectionState !== 'connected') return false;
    try {
      const action = createNew ? 1 : 2;
      const res = await this.controller.writeCustomEq(action, preset);
      if (res.success) {
        const list = await this.controller.queryCustomEqs().catch(() => this.state.customEqs);
        const cur = (await this.controller.queryEqPreset().catch(() => null)) ?? this.state.eqCurrentId;
        this.updateState({ customEqs: list, eqCurrentId: cur });
        this.appendLog(`Custom EQ ${createNew ? 'created' : 'saved'}: ${preset.name}`);
        return true;
      }
      return false;
    } catch {
      return false;
    }
  }

  public async deleteCustomEq(preset: CustomEqPreset): Promise<boolean> {
    if (this.state.connectionState !== 'connected') return false;
    try {
      const res = await this.controller.writeCustomEq(3, preset);
      if (res.success) {
        const list = await this.controller.queryCustomEqs().catch(() => []);
        const cur = (await this.controller.queryEqPreset().catch(() => null)) ?? 0;
        this.updateState({ customEqs: list, eqCurrentId: cur });
        this.appendLog(`Deleted custom EQ: ${preset.name}`);
        return true;
      }
      return false;
    } catch {
      return false;
    }
  }

  public async setDynamicBand(band: number, level: number): Promise<boolean> {
    if (this.state.connectionState !== 'connected') return false;
    try {
      const ok = await this.controller.setBassBand(band, level);
      if (ok) {
        if (band === 1) this.updateState({ dynamicLow: level });
        else if (band === 2) this.updateState({ dynamicMid: level });
        else if (band === 3) this.updateState({ dynamicHigh: level });
        this.appendLog(`Dynamic audio band ${band} set to ${level > 0 ? `+${level}` : level}`);
      }
      return ok;
    } catch {
      return false;
    }
  }

  public async setVolumeEnhancer(on: boolean): Promise<boolean> {
    if (this.state.connectionState !== 'connected') return false;
    try {
      const ok = await this.controller.setVolumeEnhancer(on);
      if (ok) {
        const readback = await this.controller.queryVolumeEnhancer().catch(() => on);
        this.updateState({ volumeEnhancerOn: readback ?? on });
        this.appendLog(`Volume boost turned ${on ? 'on' : 'off'}`);
      }
      return ok;
    } catch {
      return false;
    }
  }

  public async setFeatureSwitch(id: number, on: boolean): Promise<{ ok: boolean; message?: string }> {
    if (this.state.connectionState !== 'connected') return { ok: false, message: 'Connect earbuds first' };
    try {
      const res = await this.controller.setFeature(id, on);
      if (id === FEAT_HI_DEF && on) {
        this.updateState({ hiDefOn: true, statusMessage: 'Switching codec — reconnect if dropped' });
        this.appendLog('Hi-Def enabled (earbuds may re-link Bluetooth)');
        return { ok: true, message: 'Switching codec — reconnect if dropped' };
      }
      if (res.success) {
        const map = await this.controller.queryFeatures([id]).catch(() => ({ [id]: on }));
        this.applyFeatureMap(map);
        this.appendLog(`Setting updated (${on ? 'on' : 'off'})`);
        return { ok: true };
      }
      return { ok: false, message: 'Earbuds rejected this setting.' };
    } catch (err) {
      return { ok: false, message: err instanceof Error ? err.message : String(err) };
    }
  }

  public async setGesture(side: number, actionByte: number, fnCode: number): Promise<boolean> {
    if (this.state.connectionState !== 'connected') return false;
    try {
      const res = await this.controller.setGesture(side, actionByte, fnCode);
      if (res.rows.length > 0) {
        this.updateState({ gestures: res.rows });
      }
      this.appendLog(
        `Button setting updated (${side === 1 ? 'Left' : 'Right'} · ${res.matched ? 'verified' : 'check readback'})`
      );
      return res.ok && res.matched;
    } catch {
      return false;
    }
  }

  public async setMultipointDeviceConnected(device: MultipointDevice, connect: boolean): Promise<boolean> {
    if (this.state.connectionState !== 'connected') return false;
    try {
      const ok = await this.controller.setMultipointDeviceConnected(device.wireMac, connect);
      const devs = await this.controller.queryDevices().catch(() => this.state.multipointDevices);
      this.updateState({ multipointDevices: devs });
      this.appendLog(`${device.name}: ${connect ? 'connect' : 'disconnect'} requested`);
      return ok;
    } catch {
      return false;
    }
  }

  public async setFindBuds(ring: boolean): Promise<boolean> {
    if (this.state.connectionState !== 'connected') return false;
    try {
      const ok = await this.controller.setFindBuds(ring);
      this.appendLog(ring ? 'Find My Buds ringing' : 'Find My Buds stopped');
      return ok;
    } catch {
      return false;
    }
  }

  public getController(): ProtocolController {
    return this.controller;
  }
}

export const budsConnection = BudsConnection.getInstance();
