# Realme T200

A lightweight, zero-installation Progressive Web App (PWA) for controlling **realme Buds T200** directly over Bluetooth Classic RFCOMM / SPP using the browser Web Serial API — built with a minimal matte obsidian studio UI and backed by a live-verified protocol specification.

> Full reverse-engineering documentation: [T200_MASTER_REPORT.md](./T200_MASTER_REPORT.md) · Wire reference: [T200_PROTOCOL.md](./T200_PROTOCOL.md)

---

## Features

All 4 tabs mirror the companion native Android `v2-minimal-pro` app:

### Home
- **Live Battery & Signal Telemetry:** Left, Case, and Right charge arcs with charging indicators, tabular numerals, and mini L/R RSSI signal gauges (dBm).
- **Noise Control Switcher:** Instant switching between **ANC**, **Off**, and **Transparency**, with an ANC-only depth selector (**Light**, **Med**, **Deep**, **Smart**).
- **Quick Toggles (3×2):** Game Mode, Spatial Audio, Hi-Def LDAC *(warns on Bluetooth re-link)*, Volume Boost, **Enhance Voices** *(hidden T200 feature)*, and Dual Connect.
- **Total Listening Time Summary:** Combined local session totals, today's usage, hardware per-bud minute counters, and audio time — tap anywhere to jump to Devices & Stats.
- **Minimal Header Controls:** Spinning refresh button and single connect/disconnect/cancel power button.

### Sound Studio
- **Built-in EQ Presets (2×2):** Serenade, Original sound, Clear Bass, Deep Bass.
- **Custom Equalizer (Max 3 Slots):** Interactive 6-band cubic-Bézier curve (`50, 250, 1k, 4k, 8k, 16k Hz`), `±6 dB` / `±10 dB` range toggle, Create / Save / Reset / Delete presets via matte bottom sheets.
- **Dynamic Audio:** Dedicated toggle with 3-band (**Low / Mid / High**) center-zero sliders locked and dimmed when turned off.

### Button Controls
- **Per-Bud Customization:** Left / Right switcher with **Double-tap**, **Triple-tap**, and **Touch & hold** sheets covering all standard options plus extra firmware codes *(Note: single-tap is confirmed blocked in T200 firmware `1.1.0.47`)*.
- **Noise Control Cycle (Touch & Hold):** Select any subset of **ANC**, **Off**, and **Transparency**.
- **Macros:** Opt-in browser-side actions (Ring This Device, Chime Alert, Browser Notification) triggered by live tap events.

### Devices & Stats
- **Dual Connection Manager:** Toggle multipoint, view linked devices with active/standby status, and connect or disconnect peers *(destructive "forget" is hard-blocked in code)*.
- **Find My Devices:** Find My Phone (`4×` tap listener with Web Audio chime + vibration, auto-stops after 30 s), **Test Phone Ring**, and **Ring Buds** with an ear-safety confirmation sheet.
- **Total Usage Hours:** Local persistent connected/audio timers (`localStorage`), 7-day bar chart, hardware per-bud counter, and reset option.
- **Hardware Info & Log:** Firmware version badge, model, region, L/R signal levels, link history, and toggleable live protocol log.

---

## Architecture & Verified Protocol Highlights

```text
[ Chromium Browser (PWA) ]
          │
    (Web Serial API)
          │
Bluetooth Classic RFCOMM
  Primary: 0000079a-d102-11e1-9b23-00025b00a5a5  (Vendor Ch 6)
  Fallback: 00001101-0000-1000-8000-00805f9b34fb (SPP Ch 1)
          │
  [ realme Buds T200 ]
```

- **Framing (OPOv1):** `AA | LEN (LEB128) | FLAG | 00 | CMD (u16 LE) | SEQ | DLEN (u16 LE) | DATA`
- **T200 Hardware Quirks Handled:**
  - Serialized command queue with sequence-aware matching (`baseCmd + seq`, fallback `baseCmd`) and `3200 ms` timeout for delayed replies.
  - Dirty TX-buffer bytes in gesture-write (`0x8401`) ACKs are ignored; every write verifies via `0x0108` readback.
  - Enabling Hi-Def / LDAC (`0x0403 0x18 0x01`) resets RFCOMM on the earbuds; handled gracefully without crashing UI state.
  - Hard **safety blocklist** (`assertSafe` in `src/protocol/encoder.ts`) refuses OTA (`0x0300..0x0308`), debug memory (`0x0F00`), calibration writes (`0x040E`/`0x0411`/`0x0412`/`0x0415`), power-saving reboot (`0x0403 0x17`), and destructive unpair (`0x040B action 2`).

> **Note on browser & hardware verification:** Live RFCOMM wire framing and every command handler were verified directly on `realme Buds T200` (`fw 1.1.0.47`). The browser UI, TypeScript compilation, unit/capture-vector tests, and headless rendering were verified locally; physical Web Serial RFCOMM connection depends on Chromium's Web Serial Bluetooth support on your platform.

---

## Usage

### Android (Chrome 138+)
1. Pair and connect **realme Buds T200** in Android Bluetooth settings.
2. Enable Location if prompted for Bluetooth discovery.
3. Open the app over **HTTPS** (or localhost) and tap the power button (or **Devices → Pair / Pick**) to choose the earbuds.

### Desktop (Linux / Windows / macOS)
1. Pair the earbuds in system Bluetooth settings.
2. On Linux, if the chooser does not list the RFCOMM port directly, bind channel 6 (or fallback channel 1): `sudo rfcomm bind 0 <MAC> 6` and ensure your user is in the `dialout` group.
3. Open in Chrome / Chromium and connect.

---

## Project Structure

```text
├── src/
│   ├── bluetooth/           # Web Serial transport, discovery, connection, usage, ringer, macros
│   ├── components/          # Studio UI primitives + Home, Sound, Controls, Devices tabs
│   ├── hooks/               # Reactive useBuds hook
│   ├── protocol/            # OPOv1 framing, encoder w/ safety blocklist, parser, controller
│   ├── styles/              # Matte obsidian studio styling (Tailwind CSS)
│   ├── App.tsx              # 4-tab studio layout + single-border dock + bottom sheet host
│   └── main.tsx             # PWA entry point
├── public/                  # App icons and manifest.json
├── T200_MASTER_REPORT.md    # Complete reverse-engineering proof matrix
├── T200_PROTOCOL.md         # Wire-level protocol specification
├── index.html               # Viewport & theme configuration
└── vite.config.ts           # Vite + PWA build config
```

---

## Development

```bash
# Install dependencies
bun install

# Start local dev server
bun run dev

# Run unit & live-capture vector tests
bun run test

# Cross-verify wire frame encoding against Python test vectors
python3 tests/cross_verify.py

# Type-check and build production PWA bundle
bun run build
```

---

## License

MIT License.
