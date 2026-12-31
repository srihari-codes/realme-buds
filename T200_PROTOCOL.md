# realme Buds T200 — Verified Bluetooth Protocol Spec

Live-verified against connected hardware on **2026-12-31** over Bluetooth Classic RFCOMM.  
All write tests were read back to confirm and **restored to the exact initial state**.

> **Cross-reference:** Framing and command semantics cross-checked against public docs (`udaysinh-git/realme-buds-desktop`, `spizganed/QuickBuds`) and live TX/RX captures from this device.

---

## 1. Device Identity & RFCOMM Channels

- **Device Name:** `realme Buds T200`
- **Bluetooth MAC:** `88:0E:85:8F:70:C9`
- **Class:** `0x00240404`
- **Product ID (`0x0103`):** `065452` (wire bytes LE: `52 54 06`, trailing `20 45 04`)
- **Protocol Version (`0x0104`):** `"114"` (`31 31 34`)
- **Firmware (`0x0105`):** `1.1.0.47` (both buds: `1,2,1.1.0.47,2,2,1.1.0.47`)
- **Color ID (`0x010B`):** `0x06`
- **Language / Region (`0x0120`):** `0x03` (India — enables Volume Enhancer `0x0407`)
- **Vendor ID (`0x0102` with `FF FF`):** `0x079A` (`9a 07`)

### SDP RFCOMM Services

| Channel | UUID | Purpose | Live Status |
|---|---|---|---|
| **6** | `0000079a-d102-11e1-9b23-00025b00a5a5` | **OPPO/realme Vendor Control (Primary)** | **Confirmed** — answers all commands + sends unsolicited `0x0501` / `0x0500` on connect |
| **1** | `00001101-0000-1000-8000-00805f9b34fb` | Standard SPP (Fallback) | **Confirmed** — answers `0x0106` & `0x0128` identically (no `0x0501`/`0x0500` observed during short probe) |
| 5 | `df21fe2c-2515-4fdb-8886-f12c4d67927c` | Google Fast Pair Message Stream | Listed in SDP (unused by this protocol) |
| 2 | `0000111e-0000-1000-8000-00805f9b34fb` | Handsfree (HFP) | Audio/calls |

**Android app transport rule:** Connect to vendor UUID `0000079a-d102-11e1-9b23-00025b00a5a5` first; fall back to SPP `00001101-0000-1000-8000-00805f9b34fb` if needed.

---

## 2. Wire Framing (OPOv1)

```text
AA | LEN (LEB128 varint) | FLAG (1B) | 00 (1B) | CMD (u16 LE) | SEQ (u8) | DLEN (u16 LE) | DATA (DLEN bytes)
```

- `LEN` = `7 + DLEN` (bytes after the varint).
- `FLAG`: `0x00` = command/response, `0x08` = unsolicited push/request from buds.
- Response command ID = `CMD | 0x8000` (e.g., `0x0106` → `0x8106`, `0x0404` → `0x8404`).
- `0x81xx` replies start with status byte `0x00` (OK) or `0x01` (unsupported/rejected/error).
- `0x84xx` replies start with status byte `0x00` (OK) or `0x01` (rejected).
- **Important T200 quirks observed live:**
  1. **Match responses by `cmd | 0x8000` (and `seq`), not FIFO order.** Some replies (`0x8404`, `0x8406`, `0x8401`, `0x810C`, `0x810F`) can arrive **0.8–1.5 s later**, after a subsequent command was already sent. Use a serialized command queue with a **>= 2.5–3.5 s timeout**.
  2. **Ignore trailing bytes in `0x8401` (gesture write) ACKs.** Firmware returns `00` plus 4 leftover TX-buffer bytes (e.g. `00 bf 1f 5a 20`, `00 06 01 01 02`, `00 01 01 fa 06`). Only check `payload[0] == 0x00` and always re-read `0x0108`.
  3. **Toggling Hi-Def / LDAC (`0x0403 18 01`) resets the RFCOMM socket** (`ECONNRESET`) immediately after ACK `00`. The Android app must show a reconnecting state and auto-reconnect after ~3–5 s.

---

## 3. Capability Bitmap (`0x0100`)

- **TX:** `0x0100` (empty)
- **RX:** `00 bf 1f 5a 20 45 04 40 00`
- **Set bits:** `[0, 1, 2, 3, 4, 5, 7, 8, 9, 10, 11, 12, 17, 19, 20, 22, 29, 32, 34, 38, 42, 54]`
- **Decoded commands:** `0x0105`, `0x0106`, `0x0107`, `0x0108`, `0x0109`, `0x010C`, `0x010F`, `0x0110`, `0x0112`, `0x0114`, `0x0115`, `0x0116`, `0x0120`, `0x0122`, `0x0124` *(no reply on T200)*, `0x012C`, `0x0205`, `0x0400`, `0x0401`, `0x0403`, `0x0404`, `0x0405`, `0x0406`, `0x0407`, `0x040B`, `0x040D`, `0x040E`, `0x040F`, `0x0416`, `0x0418`, `0x041B`, `0xEF02`.
- **Notable extra command outside bitmap:** `0x0128` (use time) **works live** even though bit 46 is unset!

---

## 4. Feature-by-Feature Command Map (All 12 App Requirements + Extras)

| # | Requested Feature | Read Cmd | Write / Action Cmd | Live Status |
|---|---|---|---|---|
| 1 | **Case / Left / Right charge level** | `0x0106` (also `0x0204` push `0x01`) | — | **Confirmed** — `00 03 02 46 01 46 03 00` (R=70%, L=70%, Case=0/closed; bit 7 = charging) |
| 2 | **ANC / Off / Transparency switcher** | `0x010C [01, 01]` (also `0x0204` push `0x03`) | `0x0404 [01, 01, mode]` | **Confirmed** — `0x01` Off, `0x02` Transparency, `0x08` ANC (`0x04`/`0x10`/`0x20` also echoed back — audible difference untested) |
| 3a | **Built-in EQ presets** | `0x010F` | `0x0406 [id]` | **Confirmed** — `0x00` Original sound, `0x01` Deep Bass, `0x02` Serenade, `0x03` Clear Bass |
| 3b | **Custom Equalizer (6-band)** | `0x0122` | `0x0418 [action, min, max, id, nameLen, name, bandCount, (freq u16 LE, gain s8)*n]` | **Confirmed (modify/select `0x02`)** — 6 bands: **50, 250, 1000, 4000, 8000, 16000 Hz**, range **-6..+6 dB** (`FA 06`). Create `0x01` & Delete `0x03` follow same format (untested to protect `Custom1`) |
| 4 | **Spatial Audio (Off / On)** | `0x010D [01, 1B]` | `0x0403 [0x1B, 01/00]` | **Confirmed** — toggled ON/OFF & read back. `0x041E` (phone spatial priority) rejected `01` (buds render 3D locally) |
| 5 | **Volume Enhancer** | `0x0110` | `0x0407 [01/00]` | **Confirmed** — initially `01` (ON); toggled `00` → read `00`, restored `01` → read `01` (region `0x03`) |
| 6 | **Hi-Def Sound (Hi-Res / LDAC)** | `0x010D [01, 18]` | `0x0403 [0x18, 01/00]` | **Confirmed** — **Warning:** setting `0x01` resets RFCOMM (`ECONNRESET`)! Reconnect + re-read `0x010D` confirmed `18 01`, then restored `18 00` |
| 7 | **Dynamic Audio toggle + 3 sliders** | `0x010D [01, 1D]` + `0x012C` | `0x0403 [0x1D, 01/00]` + `0x041B [FB, 05, level s8, band]` | **Confirmed** — `0x012C` returns `00 03 fb 05 <val> 01 fb 05 <val> 02 fb 05 <val> 03`. Bands: `1`=Low, `2`=Mid, `3`=High (`-5..+5`). Tested `+2 / -1 / +3`, read back exact, restored `0 / 0 / 0` |
| 8 | **Game Mode toggle (Low Latency)** | `0x010D [01, 06]` | `0x0403 [0x06, 01/00]` | **Confirmed** — toggled ON/OFF & read back (note: re-read `0x010D` to confirm, no `0x0204 05` push emitted) |
| 9 | **Dual Connection + device list** | `0x010D [01, 11]` + `0x0112` | `0x0403 [0x11, 01/00]` + `0x040B [01, MAC_rev_6B, action]` | **Read + keep-ON confirmed** — listed both `kubuntu` (`state=02`, `flags=01`) and `prefix` (`state=02`/`01`, `flags=00`). `0x11=00` not run to avoid dropping phone; `0x040B` (`00` disc / `01` conn / `02` forget) not invoked destructively |
| 10 | **Button Settings + Hold Cycle** | `0x0108` + `0x010C [02, 01]` | `0x0401 [01, dev, btn, act, fn]` + `0x0404 [02, 01, mask]` | **Confirmed** — 6 slots (`L/R × double/triple/hold`), shared hold cycle mask `0x0B` (bits `0x01` Off, `0x02` Transparency, `0x08` ANC). All 11 tested `fn` codes stored & read back! |
| 11 | **Find My Phone toggle (4× tap)** | `0x010D [01, 26]` | `0x0403 [0x26, 01/00]` | **Toggle confirmed** — read back ON/OFF. Physical 4× tap ring trigger (`0x0502 05` start / `0x0502 06` stop) pending live phone test |
| 12 | **Total hours used** | `0x0128` | — | **Confirmed hardware counter!** Returns `00 03 01 <u32 LE> 02 <u32 LE> 03 <u32 LE>` (L, R, Case). Ticked `118 → 120 → 121 → 122` over ~5 min (~1-min ticks). Also track cumulative local hours in app storage! |
| + | **Vocal Enhancement** *(bonus!)* | `0x010D [01, 09]` | `0x0403 [0x09, 01/00]` | **Confirmed** — accepted `00`, read back `01`, restored `00` (speech boost in Transparency!) |
| + | **Find My Buds** *(bonus)* | — | `0x0400 [01/00]` | In bitmap (bit 5); **not triggered live** to avoid beeping in ears |
| + | **Diagnostics** *(bonus)* | `0x0129 [10, 1..10]` | — | **Confirmed** — returned RSSI L/R (`0x08`), etc. |

---

## 5. Exact Payload Details & Verified Live Captures

### 5.1 Read-Only Queries (`0x01xx` & `0x0200`)

| Cmd | TX Payload | Live RX Payload | Decoded Meaning |
|---|---|---|---|
| `0x0100` | — | `00 bf 1f 5a 20 45 04 40 00` | Capability bitmap (LSB-first) |
| `0x0101` | `00 02` | `00 0f 10` | Max packet/MTU info |
| `0x0102` | `ff ff` | `00 9a 07` | Vendor ID `0x079A` |
| `0x0103` | — | `00 52 54 06 20 45 04` | Product ID `065452` |
| `0x0104` | — (or `"0.0.1"`) | `00 31 31 34` | Protocol version `"114"` |
| `0x0105` | — | `00 02 31 2c 32 2c 31 2e 31 2e 30 2e 34 37 2c 32 2c 32 2c 31 2e 31 2e 30 2e 34 37` | Firmware `1.1.0.47` |
| `0x0106` | — | `00 03 02 46 01 46 03 00` | Count 3: R `0x46`=70%, L `0x46`=70%, Case `0x00` (closed/unknown). Bit 7 = charging |
| `0x0107` | — | `00 01 01 03` | OTA capability (read-only) |
| `0x0108` | — | `00 06 01 01 02 01 01 01 03 05 01 01 04 08 02 01 02 01 02 01 03 06 02 01 04 08` | 6 gesture entries `(dev, btn, act, fn)` |
| `0x0109` | — | `00 02 01 01 02 01` | Bud status (`1`=out of case; T200 has no in-ear sensor) |
| `0x010B` | — | `00 06` | Color ID `6` |
| `0x010C` | `01 01` | `00 01 01 01` | Active ANC mode (`01`=Off, `02`=Trans, `08`=ANC) |
| `0x010C` | `02 01` | `00 02 01 0b` | Shared hold cycle mask (`0x0B` = Off+Trans+ANC) |
| `0x010C` | `02 03` / `02 04` | `00 02 03` / `00 02 04` | Empty (confirms shared hold, not per-bud masks) |
| `0x010C` | `04 01` | `01` | Smart ANC level unsupported |
| `0x010D` | `count, ids...` | `00, count, (id, val)...` | Feature switch states (full `0x01..0x3F` scanned) |
| `0x010E` | — | `00 52 54 06` | Echoes product ID LE bytes |
| `0x010F` | — | `00 04` | Current EQ ID (`0..3` built-in, `04+` custom) |
| `0x0110` | — | `00 01` | Volume Enhancer (`00`=OFF, `01`=ON) |
| `0x0112` | — | `00 02 4c 49 6c 3a 05 74 0a 02 01 07 6b 75 62 75 6e 74 75 22 22 cf 63 40 83 09 02 00 06 70 72 65 66 69 78` | Multipoint devices (`<MAC rev 6><len><state><flags><nameLen><name UTF-8>`) |
| `0x0114` | — | `00 01` | Active codec (`1`) |
| `0x011B` | — | `00 01` | Undocumented read returning `01` |
| `0x0120` | — | `00 03` | Region `3` (India) |
| `0x0122` | — | `00 01 01 fa 06 04 07 "Custom1" 06 3200 00 fa00 00 e803 00 a00f 00 401f 00 803e 00` | Custom EQ list (note **50 Hz** first band, not 62 Hz!) |
| `0x0124` | — | *(no reply)* | Single-band bass unsupported — use `0x012C`! |
| `0x0128` | — | `00 03 01 7a 00 00 00 02 7a 00 00 00 03 00 00 00 00` | Use time counter (L=122, R=122, Case=0) |
| `0x0129` | `0a 01..0a` | `00 0a ... 08 01 bc 02 b3 ...` | Diagnostics (e.g. id `08` RSSI L=`0xBC`, R=`0xB3`) |
| `0x012C` | — | `00 03 fb 05 00 01 fb 05 00 02 fb 05 00 03` | 3-band Dynamic Audio (`min=-5, max=+5, val, band`) |
| `0x0200` | — | `00 09 01 02 03 04 05 06 0d f1 f4` | Offered push event IDs |

Queries returning status `01` (unsupported on T200): `0x010A`, `0x0111`, `0x0113`, `0x0115`, `0x0117`, `0x0118`, `0x0119`, `0x011A`, `0x011C`, `0x011D`, `0x011E`, `0x0121`, `0x0123`, `0x0125`, `0x0126`, `0x0127`, `0x012A`, `0x012B`, `0x012D`, `0x012E`, `0x0130`, `0x0131`, `0x0132`, `0x0133`, `0x0134`, `0x0135`, `0x0136`.

### 5.2 Multipoint Entry Layout (`0x0112` & `0x0204` subtype `0x06`)

```text
<count u8> [ <MAC 6B reversed> <len u8> <state u8> <flags u8> <nameLen u8> <name UTF-8> ] * count
```

- `len` = `3 + nameLen` (`state` + `flags` + `nameLen` + `name`).
- `state` observed on T200: `0x02` = connected (active), `0x01` = standby/connected link, `0x00` = disconnected.
- `flags`: bit 0 (`0x01`) = this host (`kubuntu` had `0x01`, `prefix` had `0x00`).
- `0x040B` action bytes (when invoked): `0x01 <MAC in reversed wire order> <00=disconnect | 01=connect | 02=forget>`.

### 5.3 Feature Switches (`0x010D` / `0x0403 [id, 01/00]`)

| Switch ID | Feature | Live Write + Readback | Notes |
|---|---|---|---|
| `0x06` | Game Mode (low latency) | **ACK `00` / Confirmed** | Re-read `0x010D` to confirm |
| `0x09` | Vocal Enhancement (strengthen voice) | **ACK `00` / Confirmed** | Bonus working switch! |
| `0x11` | Dual Connection (multipoint) | **Initially `01` / Keep-ON ACK `00`** | Off (`00`) not sent to avoid dropping phone |
| `0x18` | Hi-Def Sound (Hi-Res / LDAC) | **ACK `00` / Confirmed** | **Resets RFCOMM socket** when turned ON! Auto-reconnect needed |
| `0x1B` | Spatial Audio (3D sound) | **ACK `00` / Confirmed** | Handled on buds (`0x041E` returns `01`); did not turn off `0x18` on T200 in probe |
| `0x1D` | Dynamic Audio (3-band bass engine) | **ACK `00` / Confirmed** | Pair with `0x012C` / `0x041B` sliders |
| `0x26` | Find My Phone (4× tap) | **ACK `00` / Confirmed** | Enables buds emitting `0x0502 05` (ring) / `0x0502 06` (stop) |
| `0x1E` | Log collection (initial `01`) | *(Do not touch)* | Initially `01` |
| `0x04` | Wear detection (in-ear) | Rejected `01` | No in-ear sensor on T200 |
| `0x08` | Auto answer calls | Rejected `01` | Unsupported |
| `0x1A` | Wind noise reduction | Rejected `01` | Unsupported |
| `0x36` | Virtual bass | Rejected `01` | Unsupported |

### 5.4 ANC Modes & Hold Cycle Mask (`0x0404`)

- **Mode set:** `0x0404 [01, 01, mode]`
  - `0x01` = Off (verified)
  - `0x02` = Transparency (verified)
  - `0x08` = ANC On / Deep (verified)
  - `0x04` (Light), `0x10` (Medium), `0x20` (Smart) also returned `00` and echoed back in `0x810C`, though official T200 spec only exposes 3 modes (`Off`, `Transparency`, `ANC`).
  - Note: if buds are inside the charging case, earbuds typically return status `01` when enabling ANC/Transparency.
- **Hold cycle mask (shared across both buds):** `0x0404 [02, 01, mask]`
  - `0x0B` (`00001011`) = Off + Transparency + ANC (all 3) — **verified**
  - `0x0A` (`00001010`) = Transparency + ANC — **verified**
  - `0x09` (`00001001`) = Off + ANC — **verified**
  - `0x03` (`00000011`) = Off + Transparency — **verified**

### 5.5 Equalizer (`0x0406`, `0x0418`, `0x041B`)

- **Built-in presets:** `0x0406 [id]`
  - `0x00` = Original sound
  - `0x01` = Deep Bass
  - `0x02` = Serenade
  - `0x03` = Clear Bass
  - Note: switching built-in presets did **not** alter `0x012C` Dynamic Audio sliders on T200 (all stayed `0, 0, 0`).
- **Custom EQ (`0x0418`):**
  ```text
  action (1B: 01=create, 02=save+select, 03=delete) | min (0xFA = -6) | max (0x06 = +6) | id (u8) | nameLen (u8) | name (UTF-8) | bandCount (0x06) | [freq u16 LE, gain s8] * 6
  ```
  - T200 frequencies: **`50, 250, 1000, 4000, 8000, 16000 Hz`** (`32 00`, `fa 00`, `e8 03`, `a0 0f`, `40 1f`, `80 3e`).
  - Saving `Custom1` (`id=0x04`) with `+2 dB` on 50 Hz returned `00 04`, selected `0x04` in `0x010F`, and read back exact bytes via `0x0122`. Restored to `0 dB`.
- **Dynamic Audio 3-Band Sliders (`0x041B`):**
  ```text
  FB 05 <level s8: -5..+5> <band: 01=Low, 02=Mid, 03=High>
  ```
  - Tested `Low=+2 (02)`, `Mid=-1 (FF)`, `High=+3 (03)`; `0x012C` returned `00 03 fb 05 02 01 fb 05 ff 02 fb 05 03 03`. Restored to `0, 0, 0`.

### 5.6 Touch Gesture Customization (`0x0108` / `0x0401`)

- **Slot structure (6 fixed slots on T200):**
  - `dev`: `0x01` = Left, `0x02` = Right
  - `btn`: `0x01` = Touch surface
  - `act`: `0x02` = Double Tap, `0x03` = Triple Tap, `0x04` = Touch & Hold
  - Write **one entry per command**: `0x0401 [01, dev, 01, act, fn]`
- **Initial table on this unit:**
  - Left: Double=`0x01` (Play/Pause), Triple=`0x05` (Prev Track), Hold=`0x08` (Noise Control Cycle)
  - Right: Double=`0x01` (Play/Pause), Triple=`0x06` (Next Track), Hold=`0x08` (Noise Control Cycle)
- **Live write + readback matrix (Right bud `dev=0x02, btn=0x01`):**
  - **`act=0x02` (Double Tap):** ALL 11 accepted & read back: `0x00, 0x01, 0x03, 0x04, 0x05, 0x06, 0x08, 0x0B, 0x0C, 0x0D, 0x11`
  - **`act=0x03` (Triple Tap):** ALL 10 tested accepted & read back: `0x00, 0x01, 0x04, 0x05, 0x06, 0x08, 0x0B, 0x0C, 0x0D, 0x11`
  - **`act=0x04` (Touch & Hold):** ALL 10 tested accepted & read back: `0x00, 0x01, 0x04, 0x05, 0x06, 0x08, 0x0B, 0x0C, 0x0D, 0x11`
- **Function byte map:**
  - `0x00` None / Off
  - `0x01` Play / Pause
  - `0x03` Voice Assistant (alternate flag)
  - `0x04` Voice Assistant (realme default)
  - `0x05` Previous Track
  - `0x06` Next Track
  - `0x08` Noise Control Cycle (uses `0x0404 02 01 <mask>`)
  - `0x0B` Volume Up
  - `0x0C` Volume Down
  - `0x0D` Switch Connected Device
  - `0x11` Game Mode
  - *(Note: physically verify non-default bindings like `0x0B`/`0x0C`/`0x0D` on taps during app testing, since firmware stores them even outside realme Link's default UI mask.)*
- **Extra slots NOT supported (not added to `0x8108`):** Single tap (`act=0x01`), long hold (`act=0x06`), on-call double (`btn=0x06, act=0x02`), both-buds hold (`dev=0x04, act=0x04`).

---

## 6. Unsolicited Pushes & Requests Observed

- **Subscription command:** `0x0205 [07, 01, 02, 03, 04, 05, 06, 0D]` → ACK `00 07 01 00 02 00 03 00 04 00 05 00 06 00 0d 00`
- **Observed on connect (Ch 6):**
  - `flag=0x08 cmd=0x0501` (empty) — no reply required
  - `flag=0x08 cmd=0x0500` (empty) — reply with `0x8500` (same `seq`), payload `00 <unix_seconds u32 LE>`
- **Observed pushes (`0x0204`):**
  - `0x01`: Battery update (`01 03 02 46 01 46 03 00`)
  - `0xF2`: Linked device history (`f2 <count> [<MAC rev 6><times u16 LE><nameLen><name>]*count`), e.g. `prefix`, `kubuntu`
- **Find My Phone incoming request (`flag=0x08`, pending physical 4× tap test):**
  - `0x0502 [0x05]` → Start alarm/ringtone + vibration + Stop notification (auto-stop 30 s)
  - `0x0502 [0x06]` → Stop ringing

---

## 7. Safety Blocklist (Never Send)

| Command | Reason |
|---|---|
| `0x0300–0x0308` | OTA firmware flashing state machine |
| `0x0F00` | Firmware debug / memory read-write tool |
| `0x0403 [0x17, ...]` | Power saving mode — restarts buds |
| `0x040B [..., 0x02]` | Forgets/unpairs a device from multipoint list |
| `0x040E`, `0x0411`, `0x0412`, `0x0415` | Overwrites HearID / personalized ANC calibration |
| `0x0402`, `0x0408`, `0x0409` | Unused / unknown side effects |

---

## 8. Remaining Items to Confirm During App Build / On-Phone Test

1. **Physical 4× tap → `0x0502 05` / `06`** (Find My Phone) once app runs on Android phone.
2. **`0x0128` unit meaning:** confirmed ticking roughly every minute (`118 → 120 → 121 → 122`); verify whether it's lifetime minutes or resets on charge/disconnect — app should show **both** hardware `0x0128` and persistent local cumulative hours!
3. **`0x04` / `0x10` / `0x20` ANC strengths:** firmware echoes them back, verify audibly whether they differ from `0x08` or just map to standard ANC.
4. **`0x0418` `0x01` (create) and `0x03` (delete)** custom EQ preset lifecycle on a scratch preset.
5. **`0x040B` (`00` disconnect / `01` connect)** on the secondary multipoint device and **`0x0403 [0x11, 00]`** dual connection OFF.
6. **`0x0400 [01/00]`** Find My Buds ring tone (skipped while buds were worn).
