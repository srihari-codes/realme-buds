# realme Buds T200 — Master Reverse-Engineering & Verification Report

**Date:** 2026-12-31  
**Device Tested:** `realme Buds T200` (`88:0E:85:8F:70:C9`)  
**Product ID:** `065452` | **Firmware:** `1.1.0.47` | **Protocol Ver:** `"114"` | **Region:** `0x03` (India) | **Color ID:** `0x06`  
**Total Live Frames Tested:** 449+ commands across 3 probe sessions (`t200_readonly_ch6.json`, `t200_write_verify.json`, `t200_write_verify_part2.json`, `t200_deep_probe.json`).  
**Device State After Testing:** 100% restored to exact initial snapshot (verified via readback).

---

## Proof-Level Legend

Every single claim below is tagged strictly by what was actually proven on hardware:

| Tag | Meaning |
|---|---|
| **`[PROVEN-LIVE]`** | Verified on hardware with real data, hardware limit enforcement, strict accept/reject filtering, or live link behavior |
| **`[STORED-READBACK]`** | Firmware returned `0x00` and echoed the byte back on read — **does NOT by itself prove audible DSP or tap execution** (human ear/tap test still needed) |
| **`[PENDING-PHYSICAL]`** | Toggle/subscription verified, awaiting a physical tap, ear test, phone test, or non-destructive secondary-device test |
| **`[REJECTED]`** | Explicitly refused (`status 0x01`), silent/no reply, or silently ignored on readback |
| **`[BLOCKED-UNSAFE]`** | Intentionally never sent (OTA, debug memory, unpair, calibration overwrite, reboot) |

---

## 1. Transport, Framing & Hardware Quirks

### SDP RFCOMM Channels (`sdptool browse 88:0E:85:8F:70:C9`)

| Ch | UUID | Role | Status |
|---|---|---|---|
| **6** | `0000079a-d102-11e1-9b23-00025b00a5a5` | **Vendor Control (Primary)** | `[PROVEN-LIVE]` Full protocol + unsolicited `0x0501`/`0x0500` on connect |
| **1** | `00001101-0000-1000-8000-00805f9b34fb` | Standard SPP (Fallback) | `[PROVEN-LIVE]` Answered `0x0106` & `0x0128` identically |
| 5 | `df21fe2c-2515-4fdb-8886-f12c4d67927c` | Google Fast Pair stream | Present in SDP (unused here) |
| 2 | `0000111e-0000-1000-8000-00805f9b34fb` | Handsfree (HFP) | Calls / audio |

### Wire Frame (OPOv1)

```text
AA | LEN (LEB128) | FLAG (1B) | 00 (1B) | CMD (u16 LE) | SEQ (u8) | DLEN (u16 LE) | DATA
```

- `LEN = 7 + DLEN` | `FLAG`: `0x00` cmd/reply, `0x08` push/request | Reply cmd = `CMD | 0x8000`.
- **Three real-hardware quirks proven live:**
  1. **Delayed replies (up to ~1.5 s):** `0x8404`, `0x8406`, `0x8401`, `0x810C`, `0x810F` can arrive after subsequent commands are already transmitted. App MUST serialize commands, match by `cmd | 0x8000` + `seq`, and use a **≥ 3.0 s timeout**.
  2. **Dirty TX buffer on `0x8401` ACKs:** Firmware returns `0x00` followed by 4 stale buffer bytes (e.g., `00 bf 1f 5a 20`, `00 06 01 01 02`). Parse **only** `payload[0]` for status, then re-read `0x0108`.
  3. **Hi-Def / LDAC (`0x0403 18 01`) resets RFCOMM:** Immediately after returning `0x00`, the buds drop the RFCOMM socket (`ECONNRESET`) to renegotiate codec. App MUST catch disconnect and auto-reconnect after ~3–5 s.

---

## 2. Capability Bitmap (`0x0100`)

- **RX:** `00 bf 1f 5a 20 45 04 40 00`
- **Set bits:** `[0, 1, 2, 3, 4, 5, 7, 8, 9, 10, 11, 12, 17, 19, 20, 22, 29, 32, 34, 38, 42, 54]`
- **Key surprises:**
  - Bit **11** (`0x0110`/`0x0407` Volume Enhancer) **IS set** (enabled for region `0x03`).
  - Bit **34** (`0x0122`/`0x0418` Custom EQ) **IS set**.
  - Bit **54** (`0x012C` 3-band Dynamic Audio) **IS set** (while `0x0124` gives **no reply**).
  - Bit **46** (`0x0128` Use Time) is **NOT set**, yet **`0x0128` works live!**

---

## 3. Master Feature Matrix (All 12 Requested + Bonus Discoveries)

### A. Requested Features

| # | Feature | Commands | Proof Level | Live Evidence & Exact Notes |
|---|---|---|---|---|
| 1 | **Battery (Case / L / R)** | `0x0106`, push `0x0204 01` | `[PROVEN-LIVE]` | `00 03 02 46 01 46 03 00` → R `70%`, L `70%`, Case `0` (closed/unknown). Bit 7 = charging. |
| 2 | **ANC / Off / Transparency** | `0x010C [01,01]`, `0x0404 [01,01,m]` | `[PROVEN-LIVE]` *(3 modes)* / `[STORED-READBACK]` *(strengths)* | `0x01` Off, `0x02` Transparency, `0x08` ANC confirmed. `0x04` (Light), `0x10` (Medium), `0x20` (Smart) also echo back — **audible difference not yet verified by ear**. |
| 3a | **Built-in EQ Presets** | `0x010F`, `0x0406 [id]` | `[PROVEN-LIVE]` | Strictly 4 built-ins: `0x00` Original sound, `0x01` Deep Bass, `0x02` Serenade, `0x03` Clear Bass. IDs `0x04..0x06` select custom presets. `0x07..0x0F` ACK `00` then fall back to `0x01`! |
| 3b | **Custom EQ (6-band)** | `0x0122`, `0x0418` | `[PROVEN-LIVE]` *(CRUD + limits)* | **Create (`01`), Save/Select (`02`), Delete (`03`) all proven.** Max **3 presets** (`id 04, 05, 06`; 4th & 5th returned `00 00`). Strictly **6 bands** (`50, 250, 1000, 4000, 8000, 16000 Hz` — note realme Link screenshot labels `50 Hz` as `"62"`!). Sending 10 bands silently stayed 6 bands. Gain range header locked to `FA 06` (`-6..+6 dB`), though raw gain bytes `+10`/`-10` (`0A`/`F6`) were stored & read back (`[STORED-READBACK]` — DSP clamp unverified). |
| 4 | **Spatial Audio (Off/On)** | `0x010D [01,1B]`, `0x0403 [1B, 0/1]` | `[PROVEN-LIVE]` | Toggle ON/OFF & readback confirmed. Does NOT turn off `0x18` in probe. `0x041E` (phone-side priority) `[REJECTED]` (`01`) — buds render 3D locally. |
| 5 | **Volume Enhancer** | `0x0110`, `0x0407 [0/1]` | `[PROVEN-LIVE]` | Initially `01` (ON, region `0x03`). Toggled `00` → read `00`, restored `01` → read `01`. |
| 6 | **Hi-Def Sound (LDAC)** | `0x010D [01,18]`, `0x0403 [18, 0/1]` | `[PROVEN-LIVE]` | `0x18=01` resets RFCOMM link (`ECONNRESET`), re-read after reconnect confirmed `18 01`, restored `18 00`. |
| 7 | **Dynamic Audio + 3 Sliders** | `0x010D [01,1D]`, `0x012C`, `0x041B [FB,05,val,band]` | `[PROVEN-LIVE]` *(3 bands)* / `[STORED-READBACK]` *(>±5)* | Switch `0x1D` confirmed. Strictly **3 bands**: `01` Low, `02` Mid, `03` High (`band 04` `[REJECTED]` `01`). Omitting band byte ACKs `00` and changes nothing. Header says `FB 05` (`-5..+5`), though `+6`, `+10`, `-6` stored & read back (DSP clamp unverified). |
| 8 | **Game Mode (Low Latency)** | `0x010D [01,06]`, `0x0403 [06, 0/1]` | `[PROVEN-LIVE]` | Toggle ON/OFF & readback confirmed. Re-read `0x010D` to confirm (no `0x0204 05` push seen). |
| 9 | **Dual Connection + List** | `0x010D [01,11]`, `0x0112`, `0x0403 [11,0/1]`, `0x040B` | `[PROVEN-LIVE]` *(read + keep ON)* / `[PENDING-PHYSICAL]` *(off + actions)* | Listed `kubuntu` (`state=02`, `flags=01`) and `prefix` (`state=02`/`01`, `flags=00`). `0x11=00` and `0x040B` (`00` disc / `01` conn) not fired to avoid dropping phone. **Never send `0x040B` action `02` (forget).** |
| 10 | **Button Settings + Cycle** | `0x0108`, `0x0401`, `0x0404 [02,01,mask]` | `[STORED-READBACK]` *(see §5!)* | 6 hardware slots (`L/R × double/triple/hold`). Shared hold mask (`0x0B` initial). **Critical finding in §5 below!** |
| 11 | **Find My Phone (4× tap)** | `0x010D [01,26]`, `0x0403 [26, 0/1]`, `0x0502 [05/06]` | `[PROVEN-LIVE]` *(toggle)* / `[PENDING-PHYSICAL]` *(ring)* | Toggle `0x26` ON/OFF & readback confirmed. Incoming `0x0502 05` (ring) / `06` (stop) pending live phone 4× tap test. |
| 12 | **Total Hours Used** | `0x0128` | `[PROVEN-LIVE]` *(counter exists)* / `[PENDING-PHYSICAL]` *(exact units)* | Returns `00 03 01 <u32 LE> 02 <u32 LE> 03 <u32 LE>`. **See §6 timeline!** Not simple wall-clock minutes — app should display **both** `0x0128` and persistent local cumulative hours. |

### B. Extra / Hidden Features Discovered Beyond Your Checklist

| Extra Feature | Command | Proof Level | Notes |
|---|---|---|---|
| **Vocal Enhancement (Enhance Voices)** | `0x0403 [0x09, 0/1]`, `0x010D [01, 09]` | `[STORED-READBACK]` / `[PENDING-PHYSICAL]` | **Hidden from realme Link T200 UI!** Unlike rejected switches, firmware strictly returned `00` and read back `01`. Test audibly in Transparency mode! |
| **Raw Button Gesture Stream (`F1`)** | `0x0205` includes `0xF1` → push `0x0204 F1 ...` | `[PROVEN-LIVE]` *(double-tap)* / `[REJECTED]` *(single-tap)* | Confirmed live on phone: double-tap emitted `F1 R btn=1 act=2 fn=0x01` twice (`01:08:59`, `01:09:04`). Physical single-taps emitted **no** `F1` events. |
| **Find My Buds** | `0x0400 [01/00]` | Bitmap bit 5 (`[PENDING-PHYSICAL]`) | Not triggered while buds were worn. |
| **Live Diagnostics (RSSI + Wind)** | `0x0129 [12, 1..12]` | `[PROVEN-LIVE]` | ID `08` returned RSSI L=`-68 dBm` (`0xBC`), R=`-61 dBm` (`0xC3`); ID `09` = `0x0F`. |
| **Linked Device History (`F2`)** | Push `0x0204 F2` | `[PROVEN-LIVE]` | Returns `<MAC rev><times u16 LE><name>` (saw `prefix` and `kubuntu`). |
| **Live Debug JSON (`F4`)** | `0x0205` includes `0xF4` → push `0x0204 F4` | `[PROVEN-LIVE]` | Emits real firmware telemetry JSON: `bt_acl` (conn timeout, reconnect stats) & `btad` (earside events). |
| **Bud/Case State (`0x0109`)** | `0x0109` | `[PROVEN-LIVE]` | `00 02 01 01 02 01` (`1`=out of case; T200 has no in-ear wear sensor). |
| **Active Codec (`0x0114`)** | `0x0114` | `[PROVEN-LIVE]` | Returned `00 01`. |

---

## 4. Complete `0x0403` Feature Switch Scan (31 Documented Switches)

T200 **strictly filters** `0x0403` (NOT a blind store-everything handler!):

- **Accepted (`0x00`) + Read back (`0x01`) — 7 controllable + 1 untouched:**
  - `0x06` Game Mode *(requested)*
  - `0x09` **Vocal Enhancement** *(hidden extra!)*
  - `0x11` Dual Connection *(requested; kept ON)*
  - `0x18` Hi-Def Sound / LDAC *(requested; resets RFCOMM when enabled)*
  - `0x1B` Spatial Audio *(requested)*
  - `0x1D` Dynamic Audio *(requested)*
  - `0x26` Find My Phone *(requested)*
  - `0x1E` *(already `01` initially — log collection, untouched)*
- **Explicitly Rejected (`0x01`) — 23 switches:**
  - `0x04` wear detection, `0x07` party mode, `0x08` auto-answer, `0x0B` golden sound, `0x0C` personal ANC, `0x0F` zen mode, `0x13` sound record, `0x16` lost reminder, `0x1A` wind noise, `0x1C` smart volume, `0x21` game EQ, `0x27` game sound, `0x28` game mode alt, `0x30` adaptive volume, `0x31` adaptive ear, `0x32` conversation awareness, `0x35` hold volume, `0x36` virtual bass, `0x37` Swift Pair, `0x38` hearing opt, `0x3A` pause when asleep, `0x3B` head gestures.
- **Read-only scan `0x40..0x5F`:** all returned `00` (inactive/absent).
- **Blocked/Skipped:** `0x05` (unknown), `0x17` (power saving — restarts buds).

---

## 5. Button Customizations — Screenshots vs Firmware Reality

### What realme Link UI Shows (from your 5 screenshots)

| Gesture | Options in realme Link UI |
|---|---|
| **Double-tap** (L / R) | Play/Pause (`0x01`), Next track (`0x06`), Voice Assistant (`0x04`), None (`0x00`) |
| **Triple-tap** (L / R) | Previous track (`0x05`), Next track (`0x06`), Volume up (`0x0B`), Volume down (`0x0C`), Voice Assistant (`0x04`), Game mode (`0x11`), None (`0x00`) |
| **Touch & hold** (L / R) | Switch noise control modes (`0x08` + checkboxes: ANC / Off / Transparency), Voice Assistant (`0x04`), Game mode (`0x11`), None (`0x00`) |

### What T200 Firmware Actually Allows & Stores (`0x0108` / `0x0401`)

- **Fixed 6-slot table only:** `L/R × {double (0x02), triple (0x03), hold (0x04)}` with `btn = 0x01`.
- **Rejected/ignored extra slots:** Single tap (`act=0x01`, `act=0x00`, `dev=0x04/act=0x01`, and full 7-entry table write), long hold (`act=0x06`), slide (`act=0x05`), `act=0x07/0x08`, `btn=0x02/0x03/0x04`, on-call double (`btn=0x06, act=0x02`), both-buds hold (`dev=0x04, act=0x04`). None changed the table count from 6. **Physical single-taps also emit zero `0x0204 F1` events** — single-tap is 100% suppressed in T200 firmware (`1.1.0.47`).
- **`[PROVEN-LIVE]` Important caveat — firmware stores ANY byte `0x00..0x25`!**
  - Testing `0x00..0x25` (all **38** values) on Right Double-Tap resulted in **all 38/38** returning `0x00` and reading back verbatim in `0x8108` — including unassigned/unused codes (`0x22..0x25`).
  - Therefore, **storing a code in `0x8108` does NOT prove the bud executes it!**
  - **What is realistically worth exposing in our app:**
    1. **Standard Verified Tier (clean default):** Play/Pause (`0x01`), Prev (`0x05`), Next (`0x06`), Vol+ (`0x0B`), Vol- (`0x0C`), Voice Assistant (`0x04`), Game Mode (`0x11`), Noise Control Cycle (`0x08`), None (`0x00`) — unlocked across **all 3 gestures** (Double, Triple, Hold)!
    2. **Experimental Firmware Tier (toggleable "Advanced"):** Switch Connected Device (`0x0D`), Voice Assistant alt (`0x03`), Call Answer/End (`0x1D`), Call Decline (`0x1C`) — clearly labeled until physically tap-tested!
    3. **Phone-Side Custom Action Engine (via `0x0204 F1` + `0x0502`):** Once `F1` tap events are confirmed on phone, ANY tap gesture can optionally trigger arbitrary Android actions (launch Spotify/app, toggle flashlight, DND, screenshot, ring phone, custom macros)!
- **Hold Cycle Mask (`0x0404 [02, 01, mask]`):**
  - Firmware stored **every tested mask** `0x00, 0x01, 0x02, 0x04, 0x08, 0x10, 0x20, 0x0F, 0x1B, 0x2B, 0x3B, 0x3F, 0x0B` (shared across both buds; `02 03` / `02 04` returned empty).
  - Recommended UI: toggle any subset of **ANC (`0x08`), Off (`0x01`), Transparency (`0x02`)** (default min 2, with optional "Allow 1-mode" & experimental `0x04`/`0x10`/`0x20` strength bits if ear tests confirm they differ).

---

## 6. Usage Counter (`0x0128`) Live Timeline

`0x0128` returned: `00 03 01 <L u32 LE> 02 <R u32 LE> 03 <Case u32 LE>` (Case always `0`).

| Timestamp (IST) | Left (`0x01`) | Right (`0x02`) | Delta vs prev | Wall-clock elapsed |
|---|---|---|---|---|
| `23:16:50` | `118` (`0x76`) | `118` (`0x76`) | — | — |
| `23:18:10` | `120` (`0x78`) | `119` (`0x77`) | +2 L / +1 R | ~1 min 20 s |
| `23:21:10` | `121` (`0x79`) | `121` (`0x79`) | +1 L / +2 R | ~3 min 00 s |
| `23:21:35` | `122` (`0x7A`) | `122` (`0x7A`) | +1 L / +1 R | ~0 min 25 s |
| `23:34:40` | `124` (`0x7C`) | `124` (`0x7C`) | +2 L / +2 R | ~13 min 05 s |
| `23:35:20` | `125` (`0x7D`) | `125` (`0x7D`) | +1 L / +1 R | ~0 min 40 s |
| `23:37:05` | `125` (`0x7D`) | `125` (`0x7D`) | +0 L / +0 R | ~1 min 45 s |

**Honest conclusion:** `0x0128` is `[PROVEN-LIVE]` as a real ticking per-bud counter, **NOT** plain wall-clock minutes (`+7` over `~20 min`, with `+2` in an idle 13-min gap and `+5` during active RFCOMM probes). That means it likely counts **active RFCOMM/audio/in-use ticks** (or resets/freezes in standby). **App design:** track **persistent local cumulative listening hours + connected hours** on-phone (100% accurate!), and show the hardware `0x0128` counter alongside it once verified against realme Link / music playback.

---

## 7. Rejected / Unsupported Read Commands (`status 0x01` or No Reply)

- **No reply:** `0x0124` (use `0x012C` instead).
- **Status `0x01`:** `0x010A`, `0x010C [03/04/05/06, 01]`, `0x0111`, `0x0113`, `0x0115`, `0x0117`, `0x0118`, `0x0119`, `0x011A`, `0x011C`, `0x011D`, `0x011E`, `0x0121`, `0x0123`, `0x0125`, `0x0126`, `0x0127`, `0x012A`, `0x012B`, `0x012D`, `0x012E`, `0x012F` *(batch query!)*, `0x0130`, `0x0131`, `0x0132`, `0x0133`, `0x0134`, `0x0135`, `0x0136`, `0x0137..0x0140`, `0x041E` *(spatial source)*.

---

## 8. Safety Blocklist (Never Send)

| Command | Reason |
|---|---|
| `0x0300–0x0308` | OTA firmware flashing state machine |
| `0x0F00` | Firmware debug / memory read-write tool |
| `0x0403 [0x17, ...]` | Power saving — restarts buds |
| `0x040B [..., 0x02]` | Forgets/unpairs a device from multipoint list |
| `0x040E`, `0x0411`, `0x0412`, `0x0415` | Overwrites HearID / personalized ANC calibration |
| `0x0402`, `0x0408`, `0x0409` | Unused / unknown side effects |

---

## 9. Final Live Checks Needed (Human Ear / Phone Tap)

1. **Physical ear test:** Do `0x04` (Light), `0x10` (Medium), `0x20` (Smart) ANC sound different from `0x08`?
2. **Physical ear test:** Does `0x0403 0x09 0x01` (Vocal Enhancement) audibly boost voices in Transparency mode?
3. **Physical ear test:** Do Dynamic Audio values `> ±5` (`0x041B`) and Custom EQ gains `> ±6` (`0x0418`) actually sound stronger, or clamp in DSP?
4. **Physical tap test:** Which non-default `0x0401` bindings actually execute when tapped (`0x0B/0x0C` Vol± on Double-Tap, `0x0D` Switch Device, `0x08` ANC on Double-Tap, `0x03` vs `0x04` Assistant), and does `0x0204 F1` fire on every tap?
5. **On-phone test:** 4× tap → `0x0502 05`/`06` (Find My Phone ring/stop), `0x040B` connect/disconnect secondary device, `0x0400` Find My Buds beep, and `0x0128` during 5 min of continuous music vs silence.
