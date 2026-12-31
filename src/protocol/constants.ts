/**
 * Verified OPOv1 RFCOMM/SPP wire protocol constants for realme Buds T200
 * (productId 065452, firmware 1.1.0.47).
 */

export const SOF = 0xAA;
export const FLAG_COMMAND = 0x00;
export const FLAG_PUSH = 0x08;
export const RESPONSE_BIT = 0x8000;

export const FIXED_HEADER = 7;
export const MAX_VARINT_BYTES = 4;

/** Primary vendor RFCOMM channel (Ch 6 on T200 — also delivers 0x0500/0x0501). */
export const VENDOR_UUID = "0000079a-d102-11e1-9b23-00025b00a5a5";
/** Standard SPP fallback channel (Ch 1 on T200). */
export const SPP_UUID = "00001101-0000-1000-8000-00805f9b34fb";

// Read commands (0x01xx)
export const CMD_BITMAP = 0x0100;
export const CMD_PRODUCT_ID = 0x0103;
export const CMD_DEVICE_INFO = 0x0104;
export const CMD_FIRMWARE = 0x0105;
export const CMD_BATTERY = 0x0106;
export const CMD_GESTURES = 0x0108;
export const CMD_WEARING = 0x0109;
export const CMD_ANC_STATUS = 0x010C;
export const CMD_FEATURES_GET = 0x010D;
export const CMD_EQ_GET = 0x010F;
export const CMD_VOL_ENH_GET = 0x0110;
export const CMD_DEVICES_GET = 0x0112;
export const CMD_CODEC_GET = 0x0114;
export const CMD_REGION_GET = 0x0120;
export const CMD_CUSTOM_EQ_GET = 0x0122;
export const CMD_USE_TIME_GET = 0x0128;
export const CMD_DIAG_GET = 0x0129;
export const CMD_BASS_BANDS_GET = 0x012C;

// Notify subscriptions & pushes (0x02xx)
export const CMD_NOTIFY_OFFERED = 0x0200;
export const CMD_BATTERY_PUSH = 0x0204;
export const CMD_NOTIFY_SUB_MULTI = 0x0205;

// Write commands (0x04xx)
export const CMD_FIND_BUDS = 0x0400;
export const CMD_SETTINGS = 0x0401;
export const CMD_FEATURE_SET = 0x0403;
export const CMD_ANC_SET = 0x0404;
export const CMD_EQ_SET = 0x0406;
export const CMD_VOL_ENH_SET = 0x0407;
export const CMD_DEVICE_ACTION = 0x040B;
export const CMD_CUSTOM_EQ_SET = 0x0418;
export const CMD_BASS_BAND_SET = 0x041B;

// Buds-initiated requests & state pushes (0x05xx)
export const CMD_TIME_REQ = 0x0500;
export const CMD_FIND_PHONE_REQ = 0x0502;
export const CMD_FEATURE_PUSH = 0x0503;
export const CMD_EQ_PUSH = 0x0504;
export const CMD_CUSTOM_EQ_PUSH = 0x0506;
export const CMD_BASS_BAND_PUSH = 0x0508;
export const CMD_HEARTBEAT = 0x050E;

// Verified T200 feature switch IDs (0x010D / 0x0403)
export const FEAT_GAME_MODE = 0x06;
export const FEAT_VOCAL_ENHANCE = 0x09;
export const FEAT_DUAL_CONN = 0x11;
export const FEAT_HI_DEF = 0x18;
export const FEAT_SPATIAL = 0x1B;
export const FEAT_DYNAMIC_AUDIO = 0x1D;
export const FEAT_FIND_PHONE = 0x26;

export const T200_SWITCH_IDS = [
  FEAT_GAME_MODE,
  FEAT_VOCAL_ENHANCE,
  FEAT_DUAL_CONN,
  FEAT_HI_DEF,
  FEAT_SPATIAL,
  FEAT_DYNAMIC_AUDIO,
  FEAT_FIND_PHONE,
] as const;

export const DEFAULT_EQ_FREQS = [50, 250, 1000, 4000, 8000, 16000] as const;

export const COMMAND_NAMES: Record<number, string> = {
  [CMD_BITMAP]: "capabilities",
  [CMD_PRODUCT_ID]: "product id",
  [CMD_DEVICE_INFO]: "device info",
  [CMD_FIRMWARE]: "firmware",
  [CMD_BATTERY]: "battery",
  [CMD_GESTURES]: "gesture map",
  [CMD_WEARING]: "wearing",
  [CMD_ANC_STATUS]: "ANC status",
  [CMD_FEATURES_GET]: "features",
  [CMD_EQ_GET]: "EQ preset",
  [CMD_VOL_ENH_GET]: "volume enhancer",
  [CMD_DEVICES_GET]: "devices",
  [CMD_CODEC_GET]: "codec",
  [CMD_REGION_GET]: "region",
  [CMD_CUSTOM_EQ_GET]: "custom EQ",
  [CMD_USE_TIME_GET]: "use time",
  [CMD_DIAG_GET]: "diagnostics",
  [CMD_BASS_BANDS_GET]: "dynamic bands",
  [CMD_NOTIFY_OFFERED]: "notify list",
  [CMD_BATTERY_PUSH]: "event push",
  [CMD_NOTIFY_SUB_MULTI]: "subscribe",
  [CMD_FIND_BUDS]: "find buds",
  [CMD_SETTINGS]: "gesture set",
  [CMD_FEATURE_SET]: "feature set",
  [CMD_ANC_SET]: "ANC set",
  [CMD_EQ_SET]: "EQ set",
  [CMD_VOL_ENH_SET]: "volume enhancer set",
  [CMD_DEVICE_ACTION]: "device action",
  [CMD_CUSTOM_EQ_SET]: "custom EQ set",
  [CMD_BASS_BAND_SET]: "dynamic band set",
  [CMD_TIME_REQ]: "time sync",
  [CMD_FIND_PHONE_REQ]: "find phone",
  [CMD_FEATURE_PUSH]: "feature push",
  [CMD_EQ_PUSH]: "EQ push",
  [CMD_CUSTOM_EQ_PUSH]: "custom EQ push",
  [CMD_BASS_BAND_PUSH]: "dynamic band push",
  [CMD_HEARTBEAT]: "heartbeat",
};

/**
 * ANC mode byte values.
 * 0x01 (Off), 0x02 (Transparency), 0x08 (Deep ANC) verified;
 * 0x04 (Light), 0x10 (Medium), 0x20 (Smart) echoed back by firmware.
 */
export const ANC_MODES: Record<number, string> = {
  0x01: "off",
  0x02: "transparent",
  0x04: "ANC (light)",
  0x08: "ANC",
  0x10: "ANC (medium)",
  0x20: "ANC (smart)",
};

export const ANC_SET_VALUES: Record<string, number> = {
  off: 0x01,
  normal: 0x01,
  transparent: 0x02,
  trans: 0x02,
  light: 0x04,
  anc: 0x08,
  deep: 0x08,
  on: 0x08,
  medium: 0x10,
  smart: 0x20,
};

export const ANC_STRENGTH_OPTIONS = [
  { wireByte: 0x04, label: "Light" },
  { wireByte: 0x10, label: "Med" },
  { wireByte: 0x08, label: "Deep" },
  { wireByte: 0x20, label: "Smart" },
] as const;

export const BUILTIN_EQ_PRESETS = [
  { id: 0x02, label: "Serenade", subtitle: "Crisp vocals" },
  { id: 0x00, label: "Original sound", subtitle: "Balanced studio" },
  { id: 0x03, label: "Clear Bass", subtitle: "Punchy clarity" },
  { id: 0x01, label: "Deep Bass", subtitle: "Sub-bass boost" },
] as const;

export const BATTERY_NAMES: Record<number, string> = {
  1: "left",
  2: "right",
  3: "case",
};

export const GESTURE_TYPES: Record<number, string> = {
  0x0201: "double",
  0x0301: "triple",
  0x0401: "hold",
};

export const GESTURE_SLOTS = [
  { actionByte: 0x02, label: "Double-tap", subtitle: "Quick two-tap action" },
  { actionByte: 0x03, label: "Triple-tap", subtitle: "Quick three-tap action" },
  { actionByte: 0x04, label: "Touch & hold", subtitle: "Press and hold action" },
] as const;

export const SIDE_NAMES: Record<number, string> = {
  1: "left",
  2: "right",
};

export const GESTURE_ACTION_OPTIONS = [
  { code: 0x01, label: "Play / Pause", shortLabel: "Play/Pause", experimental: false },
  { code: 0x05, label: "Previous track", shortLabel: "Prev track", experimental: false },
  { code: 0x06, label: "Next track", shortLabel: "Next track", experimental: false },
  { code: 0x0B, label: "Volume up", shortLabel: "Vol +", experimental: false },
  { code: 0x0C, label: "Volume down", shortLabel: "Vol −", experimental: false },
  { code: 0x04, label: "Voice Assistant", shortLabel: "Assistant", experimental: false },
  { code: 0x11, label: "Game mode", shortLabel: "Game mode", experimental: false },
  { code: 0x08, label: "Switch noise control", shortLabel: "Noise ctrl", experimental: false },
  { code: 0x00, label: "None", shortLabel: "None", experimental: false },
  { code: 0x0D, label: "Switch device", shortLabel: "Switch dev", experimental: true },
  { code: 0x03, label: "Voice Assistant (Alt)", shortLabel: "Assist alt", experimental: true },
  { code: 0x1D, label: "Answer / End call", shortLabel: "Answer/End", experimental: true },
  { code: 0x1C, label: "Decline call", shortLabel: "Decline", experimental: true },
] as const;

export const GESTURE_ACTIONS: Record<number, string> = {
  0x00: "None",
  0x01: "Play / Pause",
  0x03: "Voice Assistant (Alt)",
  0x04: "Voice Assistant",
  0x05: "Previous track",
  0x06: "Next track",
  0x08: "ANC / Transparency Toggle",
  0x0B: "Volume up",
  0x0C: "Volume down",
  0x0D: "Switch device",
  0x11: "Game mode",
  0x1C: "Decline call",
  0x1D: "Answer / End call",
};

export function gestureShortLabel(code: number): string {
  return GESTURE_ACTION_OPTIONS.find((o) => o.code === code)?.shortLabel ?? "Custom";
}
