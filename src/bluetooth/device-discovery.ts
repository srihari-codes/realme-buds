import { VENDOR_UUID, SPP_UUID } from '../protocol/constants';
import { diagnostics } from './diagnostics';

export interface DiscoveredPortInfo {
  port: SerialPort;
  name: string;
  isBluetooth: boolean;
  serviceClassId?: string | number;
  usbVendorId?: number;
  usbProductId?: number;
}

const ALLOWED_SERVICE_IDS = [VENDOR_UUID, SPP_UUID, '1101'];

export class DeviceDiscovery {
  public static isSupported(): boolean {
    return typeof navigator !== 'undefined' && 'serial' in navigator;
  }

  public static async getAuthorizedPorts(): Promise<DiscoveredPortInfo[]> {
    if (!this.isSupported()) {
      return [];
    }
    try {
      const ports = await navigator.serial.getPorts();
      diagnostics.log('serial', 'info', `Found ${ports.length} previously authorized port(s)`);
      return ports.map((port) => this.formatPortInfo(port));
    } catch (err) {
      diagnostics.log('serial', 'error', 'Failed to retrieve authorized ports', err);
      return [];
    }
  }

  /**
   * Request a Bluetooth RFCOMM / serial port from the browser chooser.
   * Prioritizes the T200 vendor channel UUID (0000079a-...) with SPP fallback (00001101-...).
   */
  public static async requestPort(
    mode: 'auto' | 'filtered' | 'unfiltered' = 'auto',
    preferChooser: boolean = false
  ): Promise<SerialPort> {
    if (!this.isSupported()) {
      throw new Error(
        'Web Serial is not supported in this browser. Open this app in Chrome on Android (138+) or desktop.'
      );
    }

    if (mode === 'auto' && !preferChooser) {
      try {
        const authorized = await navigator.serial.getPorts();
        if (authorized.length > 0) {
          diagnostics.log('serial', 'info', `Using authorized port (${authorized.length} saved)`);
          return authorized[authorized.length - 1];
        }
      } catch {
        // continue to interactive chooser
      }
    }

    if (mode === 'unfiltered') {
      diagnostics.log('serial', 'info', 'Opening serial chooser with vendor + SPP UUIDs');
      try {
        return await navigator.serial.requestPort({
          allowedBluetoothServiceClassIds: ALLOWED_SERVICE_IDS,
        } as SerialPortRequestOptions);
      } catch {
        return await navigator.serial.requestPort();
      }
    }

    diagnostics.log('serial', 'info', 'Opening serial chooser (vendor Ch 6 primary, SPP Ch 1 fallback)');
    try {
      return await navigator.serial.requestPort({
        allowedBluetoothServiceClassIds: ALLOWED_SERVICE_IDS,
        filters: [
          { bluetoothServiceClassId: VENDOR_UUID },
          { bluetoothServiceClassId: SPP_UUID },
        ],
      } as SerialPortRequestOptions);
    } catch (firstErr: unknown) {
      const msg = firstErr instanceof Error ? firstErr.message : String(firstErr);
      if (msg.toLowerCase().includes('no port selected') || msg.toLowerCase().includes('cancelled')) {
        throw firstErr;
      }
      diagnostics.log('serial', 'warn', `Filtered chooser fallback: ${msg}`);
      try {
        return await navigator.serial.requestPort({
          allowedBluetoothServiceClassIds: ALLOWED_SERVICE_IDS,
        } as SerialPortRequestOptions);
      } catch {
        try {
          return await navigator.serial.requestPort();
        } catch {
          throw firstErr;
        }
      }
    }
  }

  public static formatPortInfo(port: SerialPort): DiscoveredPortInfo {
    const info = port.getInfo ? port.getInfo() : ({} as SerialPortInfo);
    const isBluetooth = Boolean(info.bluetoothServiceClassId);
    let name = 'Serial Device';

    if (info.bluetoothServiceClassId) {
      const idStr = String(info.bluetoothServiceClassId).toLowerCase();
      if (idStr.includes('079a')) {
        name = 'Realme T200 Vendor Channel';
      } else if (idStr.includes('1101')) {
        name = 'Bluetooth SPP Channel';
      } else {
        name = `Bluetooth Serial (${idStr.substring(0, 8)})`;
      }
    } else if (info.usbVendorId) {
      name = `USB Serial (0x${info.usbVendorId.toString(16)})`;
    }

    return {
      port,
      name,
      isBluetooth,
      serviceClassId: info.bluetoothServiceClassId,
      usbVendorId: info.usbVendorId,
      usbProductId: info.usbProductId,
    };
  }
}
