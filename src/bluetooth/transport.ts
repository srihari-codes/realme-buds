import { decodeStream } from '../protocol/decoder';
import { DecodedFrame } from '../protocol/types';
import { diagnostics } from './diagnostics';

export class BluetoothSerialTransport {
  private port: SerialPort | null = null;
  private reader: ReadableStreamDefaultReader<Uint8Array> | null = null;
  private writer: WritableStreamDefaultWriter<Uint8Array> | null = null;
  private isReading = false;
  private rxBuffer = new Uint8Array(0);
  private frameListeners: Set<(frame: DecodedFrame) => void> = new Set();
  private disconnectListeners: Set<() => void> = new Set();
  private errorListeners: Set<(err: Error) => void> = new Set();

  constructor(port?: SerialPort) {
    if (port) {
      this.port = port;
    }
  }

  public setPort(port: SerialPort) {
    this.port = port;
  }

  public getPort(): SerialPort | null {
    return this.port;
  }

  public isConnected(): boolean {
    return this.port !== null && this.isReading;
  }

  public async open(baudRate: number = 115200): Promise<void> {
    if (!this.port) {
      throw new Error('No serial port selected');
    }
    diagnostics.log('serial', 'info', 'Opening Bluetooth serial port...');
    try {
      await this.port.open({ baudRate, bufferSize: 8192 });
      diagnostics.log('serial', 'success', 'Serial port opened');
    } catch (err) {
      diagnostics.log('serial', 'error', 'Failed to open serial port', err);
      throw err;
    }
    void this.startReadLoop();
  }

  private async startReadLoop() {
    if (!this.port || !this.port.readable) {
      diagnostics.log('serial', 'error', 'Port has no readable stream');
      return;
    }

    this.isReading = true;
    this.rxBuffer = new Uint8Array(0);

    try {
      this.reader = this.port.readable.getReader();
      while (this.isReading) {
        const { value, done } = await this.reader.read();
        if (done) {
          diagnostics.log('serial', 'warn', 'Serial stream closed');
          break;
        }
        if (value && value.length > 0) {
          this.handleIncomingChunk(value);
        }
      }
    } catch (err: unknown) {
      if (this.isReading) {
        const error = err instanceof Error ? err : new Error(String(err));
        diagnostics.log('serial', 'error', `Serial read error: ${error.message}`);
        this.notifyError(error);
      }
    } finally {
      if (this.reader) {
        try {
          this.reader.releaseLock();
        } catch {
          // ignore
        }
        this.reader = null;
      }
      this.isReading = false;
      this.notifyDisconnect();
    }
  }

  private handleIncomingChunk(chunk: Uint8Array) {
    const nextBuf = new Uint8Array(this.rxBuffer.length + chunk.length);
    nextBuf.set(this.rxBuffer);
    nextBuf.set(chunk, this.rxBuffer.length);
    this.rxBuffer = nextBuf;

    const { frames, remainder } = decodeStream(this.rxBuffer);
    this.rxBuffer = new Uint8Array(remainder);

    for (const frame of frames) {
      diagnostics.log('protocol', 'info', `RX ${frame.name} (${frame.data.length}B)`);
      this.notifyFrame(frame);
    }
  }

  public async send(data: Uint8Array): Promise<void> {
    if (!this.port || !this.port.writable) {
      throw new Error('Serial port is not connected');
    }

    try {
      this.writer = this.port.writable.getWriter();
      await this.writer.write(data);
    } catch (err) {
      diagnostics.log('serial', 'error', 'Serial write error', err);
      throw err;
    } finally {
      if (this.writer) {
        try {
          this.writer.releaseLock();
        } catch {
          // ignore
        }
        this.writer = null;
      }
    }
  }

  public async close(): Promise<void> {
    this.isReading = false;
    if (this.reader) {
      try {
        await this.reader.cancel();
      } catch {
        // ignore
      }
    }
    if (this.port) {
      try {
        await this.port.close();
      } catch {
        // ignore
      }
      this.port = null;
    }
    this.rxBuffer = new Uint8Array(0);
    diagnostics.log('serial', 'info', 'Serial connection closed');
  }

  public onFrame(listener: (frame: DecodedFrame) => void): () => void {
    this.frameListeners.add(listener);
    return () => this.frameListeners.delete(listener);
  }

  public onDisconnect(listener: () => void): () => void {
    this.disconnectListeners.add(listener);
    return () => this.disconnectListeners.delete(listener);
  }

  public onError(listener: (err: Error) => void): () => void {
    this.errorListeners.add(listener);
    return () => this.errorListeners.delete(listener);
  }

  private notifyFrame(frame: DecodedFrame) {
    for (const listener of this.frameListeners) {
      try {
        listener(frame);
      } catch (err) {
        console.error('Error in frame listener:', err);
      }
    }
  }

  private notifyDisconnect() {
    for (const listener of this.disconnectListeners) {
      try {
        listener();
      } catch (err) {
        console.error('Error in disconnect listener:', err);
      }
    }
  }

  private notifyError(err: Error) {
    for (const listener of this.errorListeners) {
      try {
        listener(err);
      } catch (e) {
        console.error('Error in error listener:', e);
      }
    }
  }
}
