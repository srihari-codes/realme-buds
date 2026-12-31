import React, { useState } from 'react';
import { BudsState } from '../bluetooth/connection';
import { phoneRinger } from '../bluetooth/phone-ringer';
import { UsageStore } from '../bluetooth/usage-store';
import { FEAT_DUAL_CONN, FEAT_FIND_PHONE } from '../protocol/constants';
import { MultipointDevice } from '../protocol/types';
import { accentForMode, STUDIO_COLORS, withAlpha } from './accent';
import { SheetConfig } from './BottomSheet';
import { ToggleSwitch } from './ToggleSwitch';
import { UsageChart } from './UsageChart';

interface DevicesTabProps {
  state: BudsState;
  onSwitchToggle: (id: number, on: boolean) => void;
  onDeviceConnectToggle: (device: MultipointDevice, connect: boolean) => void;
  onFindBuds: (ring: boolean) => void;
  onResetUsage: () => void;
  onPickDevice: () => void;
  onOpenSheet: (sheet: SheetConfig) => void;
}

export const DevicesTab: React.FC<DevicesTabProps> = ({
  state,
  onSwitchToggle,
  onDeviceConnectToggle,
  onFindBuds,
  onResetUsage,
  onPickDevice,
  onOpenSheet,
}) => {
  const accent = accentForMode(state.ancMode);
  const [budsRinging, setBudsRinging] = useState(false);
  const [showLogs, setShowLogs] = useState(false);

  const histStr =
    state.linkedHistory.length > 0
      ? state.linkedHistory.map((h) => `${h.name} (${h.times}×)`).join(', ')
      : '—';

  const handleRingBuds = () => {
    if (!budsRinging) {
      onOpenSheet({
        kind: 'confirm',
        title: 'Remove earbuds first',
        message: 'Find My Buds plays a loud high-pitched beep from your earbuds.',
        confirmLabel: 'Play sound',
        accent: STUDIO_COLORS.warn,
        onConfirm: () => {
          setBudsRinging(true);
          onFindBuds(true);
        },
      });
    } else {
      setBudsRinging(false);
      onFindBuds(false);
    }
  };

  return (
    <div className="flex flex-col gap-3">
      {/* Header */}
      <div className="flex items-center justify-between pt-2 pb-1 px-0.5">
        <h1 className="text-[22px] font-bold tracking-tight text-[#F2F4F8]">Devices &amp; Stats</h1>
        <button
          type="button"
          onClick={onPickDevice}
          className="studio-pill-btn px-3 py-1.5 text-[11.5px] font-medium"
        >
          Pair / Pick
        </button>
      </div>

      {/* Dual Connection */}
      <section>
        <div className="text-[11px] font-medium uppercase tracking-[0.08em] text-[#636B78] px-1 pb-2">
          Dual Connection
        </div>
        <div className="studio-card px-4 py-3">
          <div className="flex items-center justify-between gap-3 py-1">
            <div>
              <div className="text-[14.5px] font-medium text-[#F2F4F8]">Dual Connection</div>
              <div className="text-[11.5px] text-[#636B78] mt-0.5">
                Connect two devices simultaneously
              </div>
            </div>
            <ToggleSwitch
              checked={state.dualConnectionOn}
              accent={accent}
              ariaLabel="Toggle Dual Connection"
              onChange={(on) => onSwitchToggle(FEAT_DUAL_CONN, on)}
            />
          </div>
          <div className="h-[1px] bg-[#22262E] my-2" />
          {state.multipointDevices.length === 0 ? (
            <div className="text-[12.5px] text-[#636B78] py-1">No linked devices reported yet</div>
          ) : (
            <div className="flex flex-col divide-y divide-[#22262E]">
              {state.multipointDevices.map((dev) => {
                const stText =
                  dev.state === 2 ? 'Connected' : dev.state === 1 ? 'Standby' : 'Disconnected';
                return (
                  <div
                    key={dev.mac}
                    className="flex items-center justify-between gap-2.5 py-2.5 first:pt-1 last:pb-1"
                  >
                    <div className="min-w-0">
                      <div className="text-[13.5px] font-medium text-[#F2F4F8] truncate">
                        {dev.name}
                        {dev.isThisDevice ? ' · This device' : ''}
                      </div>
                      <div
                        className="text-[11.5px] tabular-nums mt-0.5"
                        style={{
                          color: dev.isConnected ? STUDIO_COLORS.good : STUDIO_COLORS.textTertiary,
                        }}
                      >
                        {dev.mac} · {stText}
                      </div>
                    </div>
                    {dev.isThisDevice ? (
                      <span
                        className="text-[10px] font-semibold uppercase tracking-[0.06em] px-2 py-0.5 rounded-md shrink-0"
                        style={{
                          color: STUDIO_COLORS.good,
                          backgroundColor: withAlpha(STUDIO_COLORS.good, 0.14),
                          border: `1px solid ${withAlpha(STUDIO_COLORS.good, 0.4)}`,
                        }}
                      >
                        Active
                      </span>
                    ) : (
                      <button
                        type="button"
                        onClick={() => onDeviceConnectToggle(dev, !dev.isConnected)}
                        className="px-2.5 py-1.5 rounded-lg text-[11.5px] font-medium shrink-0 transition-colors"
                        style={{
                          backgroundColor: !dev.isConnected
                            ? withAlpha(accent, 0.16)
                            : STUDIO_COLORS.elevated,
                          border: `1px solid ${!dev.isConnected ? withAlpha(accent, 0.45) : STUDIO_COLORS.borderStrong}`,
                          color: STUDIO_COLORS.textPrimary,
                        }}
                      >
                        {dev.isConnected ? 'Disconnect' : 'Connect'}
                      </button>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </section>

      {/* Find My Devices */}
      <section>
        <div className="text-[11px] font-medium uppercase tracking-[0.08em] text-[#636B78] px-1 pt-1 pb-2">
          Find My Devices
        </div>
        <div className="studio-card px-4 py-3">
          <div className="flex items-center justify-between gap-3 py-1">
            <div>
              <div className="text-[14.5px] font-medium text-[#F2F4F8]">Find My Phone</div>
              <div className="text-[11.5px] text-[#636B78] mt-0.5">
                Press 4× on earbud to ring phone
              </div>
            </div>
            <ToggleSwitch
              checked={state.findPhoneOn}
              accent={accent}
              ariaLabel="Toggle Find My Phone"
              onChange={(on) => onSwitchToggle(FEAT_FIND_PHONE, on)}
            />
          </div>
          <div className="grid grid-cols-2 gap-2 pt-3">
            <button
              type="button"
              onClick={() => {
                if (phoneRinger.isRinging()) phoneRinger.stop();
                else phoneRinger.ring();
              }}
              className="studio-pill-btn py-2 px-3 text-[12.5px] font-medium"
            >
              {state.isRingingPhone ? 'Stop Ring' : 'Test Phone Ring'}
            </button>
            <button
              type="button"
              onClick={handleRingBuds}
              className="studio-pill-btn py-2 px-3 text-[12.5px] font-medium"
            >
              {budsRinging ? 'Stop Buds' : 'Ring Buds'}
            </button>
          </div>
        </div>
      </section>

      {/* Total Usage Hours */}
      <section>
        <div className="text-[11px] font-medium uppercase tracking-[0.08em] text-[#636B78] px-1 pt-1 pb-2">
          Total Usage Hours
        </div>
        <div className="studio-card px-4 py-4">
          <div className="grid grid-cols-2 gap-3">
            <div>
              <div className="text-[10.5px] font-medium uppercase tracking-[0.06em] text-[#636B78]">
                Connected
              </div>
              <div className="text-[22px] font-bold text-[#F2F4F8] tabular-nums mt-0.5">
                {UsageStore.formatDuration(state.localConnectedSec)}
              </div>
            </div>
            <div>
              <div className="text-[10.5px] font-medium uppercase tracking-[0.06em] text-[#636B78]">
                Active Audio
              </div>
              <div
                className="text-[22px] font-bold tabular-nums mt-0.5"
                style={{ color: accent }}
              >
                {UsageStore.formatDuration(state.localAudioSec)}
              </div>
            </div>
          </div>

          <div className="text-[12px] text-[#9BA2AF] tabular-nums pt-2 pb-2">
            Today: {UsageStore.formatDuration(state.todayConnectedSec)} connected ·{' '}
            {UsageStore.formatDuration(state.todayAudioSec)} audio
          </div>

          <UsageChart history={state.dailyHistory} accent={accent} />

          <div className="flex items-center justify-between gap-2 pt-3">
            <span className="text-[11.5px] text-[#636B78] tabular-nums">
              Buds total: L {UsageStore.formatDuration(state.hwUseLeft * 60)} · R{' '}
              {UsageStore.formatDuration(state.hwUseRight * 60)}
            </span>
            <button
              type="button"
              onClick={() =>
                onOpenSheet({
                  kind: 'confirm',
                  title: 'Reset local usage?',
                  message: 'Clears daily listening stats saved in this browser.',
                  confirmLabel: 'Reset',
                  destructive: true,
                  onConfirm: onResetUsage,
                })
              }
              className="studio-pill-btn px-2.5 py-1 text-[11px] font-medium"
            >
              Reset
            </button>
          </div>
        </div>
      </section>

      {/* Hardware Info & Log */}
      <section>
        <div className="text-[11px] font-medium uppercase tracking-[0.08em] text-[#636B78] px-1 pt-1 pb-2">
          Hardware Info &amp; Log
        </div>
        <div className="studio-card px-4 py-3.5">
          <div className="flex items-center justify-between gap-2 pb-2.5">
            <span className="text-[13.5px] font-medium text-[#F2F4F8]">Firmware Version</span>
            <span
              className="text-[10.5px] font-semibold tabular-nums px-2 py-0.5 rounded-md"
              style={{
                color: accent,
                backgroundColor: withAlpha(accent, 0.14),
                border: `1px solid ${withAlpha(accent, 0.4)}`,
              }}
            >
              FW {state.firmware}
            </span>
          </div>
          <div className="h-[1px] bg-[#22262E]" />
          <div className="text-[12px] text-[#9BA2AF] leading-relaxed pt-2.5 tabular-nums space-y-0.5">
            <div>Model: {state.deviceName}</div>
            <div>Region: {state.region || '—'}</div>
            <div>
              Signal: L {state.rssiLeft ?? '—'} dBm / R {state.rssiRight ?? '—'} dBm
            </div>
            <div className="truncate">Link history: {histStr}</div>
          </div>

          <button
            type="button"
            onClick={() => setShowLogs((v) => !v)}
            className="w-full mt-3 py-2 px-3 rounded-xl text-[12.5px] font-medium transition-colors"
            style={{
              backgroundColor: showLogs ? withAlpha(accent, 0.16) : STUDIO_COLORS.elevated,
              border: `1px solid ${showLogs ? withAlpha(accent, 0.45) : STUDIO_COLORS.borderStrong}`,
              color: STUDIO_COLORS.textPrimary,
            }}
          >
            {showLogs ? 'Hide Live Protocol Log' : 'Show Live Protocol Log'}
          </button>

          {showLogs && (
            <pre className="mt-2.5 p-2.5 rounded-xl bg-[#0B0D10] border border-[#22262E] text-[10.5px] text-[#9BA2AF] font-mono leading-relaxed whitespace-pre-wrap break-words max-h-48 overflow-y-auto">
              {state.logs.slice(-25).join('\n') || 'No logs yet'}
            </pre>
          )}
        </div>
      </section>
    </div>
  );
};
