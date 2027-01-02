<div align="center">
  <img src="docs/banner.svg" alt="Realme T200 — Matte Obsidian Web Serial PWA Studio Controller" width="100%" />

  <p>
    <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-EAB308.svg?style=flat-square&labelColor=111317" alt="MIT License" /></a>
    <img src="https://img.shields.io/badge/transport-Web%20Serial%20RFCOMM-34D399.svg?style=flat-square&labelColor=111317" alt="Web Serial RFCOMM" />
    <img src="https://img.shields.io/badge/protocol-OPOv1-60A5FA.svg?style=flat-square&labelColor=111317" alt="OPOv1" />
    <img src="https://img.shields.io/badge/stack-React%20%2B%20TS%20%2B%20Vite%20PWA-E8EDF5.svg?style=flat-square&labelColor=111317" alt="React + TypeScript + Vite PWA" />
    <img src="https://img.shields.io/badge/firmware-1.1.0.47%20verified-22C55E.svg?style=flat-square&labelColor=111317" alt="Firmware 1.1.0.47 verified" />
  </p>

  <p>
    <strong>A lightweight, zero-installation Progressive Web App for controlling realme Buds T200 directly over Bluetooth Classic RFCOMM / SPP from your browser.</strong>
  </p>

  <p>
    <a href="#features">Features</a> •
    <a href="#architecture">Architecture</a> •
    <a href="#quick-start">Quick Start</a> •
    <a href="#safety-guardrails">Safety Guardrails</a> •
    <a href="#development">Development</a> •
    <a href="T200_PROTOCOL.md">Wire Spec</a>
  </p>
</div>

---

> Full reverse-engineering proof matrix: [T200_MASTER_REPORT.md](T200_MASTER_REPORT.md) · Wire-level reference: [T200_PROTOCOL.md](T200_PROTOCOL.md)

---

## Features

Four matte-obsidian studio tabs mirroring the companion native Android `v2-minimal-pro` app — running **100% locally** with no backend server, account, or telemetry.

| Tab | Capabilities |
|---|---|
| **Home** | Live L / Case / R charge arcs with charging indicators and tabular numerals · L/R RSSI signal gauges (dBm) · **ANC / Off / Transparency** switcher with depth selector (**Light / Med / Deep / Smart**) · 3×2 quick toggles (**Game Mode**, **Spatial Audio**, **Hi-Def LDAC**, **Volume Boost**, hidden **Enhance Voices**, **Dual Connect**) · Listening time summary · Minimal refresh & power header controls |
| **Sound Studio** | 2×2 built-in EQ presets (**Serenade**, **Original sound**, **Clear Bass**, **Deep Bass**) · Interactive **6-band cubic-Bézier custom EQ** (`50, 250, 1k, 4k, 8k, 16k Hz`), up to 3 slots, `±6 dB` / `±10 dB` range, matte bottom-sheet Create / Save / Reset / Delete · **Dynamic Audio** toggle with 3-band (**Low / Mid / High**) center-zero sliders |
| **Button Controls** | Per-bud (L/R) **Double-tap**, **Triple-tap**, and **Touch & hold** mapping including extra firmware codes *(single-tap is confirmed blocked in T200 fw `1.1.0.47`)* · Custom **ANC / Off / Transparency** cycle mask · Opt-in browser-side **Macros** (Ring This Device, Chime Alert, Browser Notification) |
| **Devices & Stats** | **Dual Connection** manager (toggle multipoint, view active/standby peers, connect/disconnect — destructive *forget* is hard-blocked) · **Find My Devices** (4× tap listener with Web Audio chime + vibration, 30 s auto-stop, **Test Phone Ring**, **Ring Buds** with ear-safety sheet) · Persistent `localStorage` usage timers & 7-day bar chart · Firmware badge, model, region, L/R signal, link history & toggleable live protocol log |

---

## Architecture

<p align="center">
  <img src="docs/architecture.svg" alt="Realme T200 Web Serial Architecture" width="100%" />
</p>

<p align="center">
  <img src="docs/protocol-frame.svg" alt="OPOv1 Wire Frame Format" width="100%" />
</p>

### T200 Hardware Quirks Handled Automatically
- **Sequence-aware command queue** — matches replies via `baseCmd + seq` (fallback `baseCmd`) with a `3200 ms` timeout for delayed earbud responses.
- **Dirty ACK protection** — ignores stale TX-buffer bytes inside gesture-write (`0x8401`) ACKs and verifies every write with a `0x0108` readback.
- **LDAC re-link recovery** — enabling Hi-Def / LDAC (`0x0403 0x18 0x01`) resets RFCOMM on the earbuds; handled cleanly without breaking UI state (warns before toggling).
- **Zero-install offline PWA** — built with Vite + `vite-plugin-pwa` for instant repeat loads and portrait standalone install.

---

## Safety Guardrails

Every outgoing frame passes through `assertSafe()` in [`src/protocol/encoder.ts`](src/protocol/encoder.ts) before leaving the browser:

| Blocked Range / Command | Reason |
|---|---|
| `0x0300` – `0x0308` | Unsafe OTA firmware flashing commands |
| `0x0F00` | Unsafe debug memory access |
| `0x0402`, `0x0408`, `0x0409` | Unverified / unsafe unknown commands |
| `0x040E`, `0x0411`, `0x0412`, `0x0415` | Calibration overwrite protection |
| `0x0403` (`0x17`) | Power-saving switch that restarts earbuds |
| `0x040B` (`action 2`) | Destructive multipoint *forget / unpair* |

> **Verification note:** Live RFCOMM wire framing and every command handler were verified directly on `realme Buds T200` (`fw 1.1.0.47`). The browser UI, TypeScript compilation, unit/capture-vector tests, and headless rendering were verified locally; physical Web Serial RFCOMM connectivity depends on Chromium's Web Serial Bluetooth support on your platform.

---

## Quick Start

### Android (Chrome 138+)
1. Pair and connect **realme Buds T200** in Android Bluetooth settings.
2. Enable Location if prompted for Bluetooth discovery.
3. Open the app over **HTTPS** (or `localhost`), tap the power button (or **Devices → Pair / Pick**), and select the earbuds.

### Desktop (Linux / Windows / macOS)
1. Pair the earbuds in your OS Bluetooth settings.
2. On Linux, if the chooser does not list the RFCOMM port directly, bind channel `6` (or fallback channel `1`):
   ```bash
   sudo rfcomm bind 0 <MAC> 6
   ```
   and ensure your user belongs to the `dialout` group.
3. Open in Chrome / Chromium and connect.

---

## Development

```bash
# Install dependencies
bun install

# Start local dev server (http://localhost:5173)
bun run dev

# Run unit & live-capture vector tests
bun run test

# Cross-verify wire frame encoding against Python test vectors
python3 tests/cross_verify.py

# Type-check and build production PWA bundle
bun run build
```

---

## Project Structure

```text
realme-buds/
├── src/
│   ├── bluetooth/            # Web Serial transport, discovery, connection, usage, ringer, macros
│   ├── components/           # Studio UI primitives + Home, Sound, Controls, Devices tabs
│   ├── hooks/                # Reactive useBuds hook
│   ├── protocol/             # OPOv1 framing, encoder w/ assertSafe(), parser, controller
│   ├── styles/               # Matte obsidian studio styling (Tailwind CSS)
│   ├── App.tsx               # 4-tab studio layout + single-border dock + bottom sheet host
│   └── main.tsx              # PWA entry point
├── docs/
│   ├── banner.svg            # README hero graphic & studio UI preview
│   ├── architecture.svg      # Web Serial & protocol architecture diagram
│   └── protocol-frame.svg    # OPOv1 wire frame byte layout
├── public/                   # App icons and manifest.json
├── T200_MASTER_REPORT.md     # Complete reverse-engineering proof matrix
├── T200_PROTOCOL.md          # Wire-level protocol specification
├── index.html                # Viewport & matte obsidian theme configuration
└── vite.config.ts            # Vite + PWA build config
```

---

## License

Released under the [MIT License](LICENSE).
