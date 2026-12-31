import React from 'react';
import { RotateCw, Power, AlertCircle } from 'lucide-react';
import { BudsState } from '../bluetooth/connection';
import { UsageStore } from '../bluetooth/usage-store';
import {
  ANC_STRENGTH_OPTIONS,
  FEAT_DUAL_CONN,
  FEAT_GAME_MODE,
  FEAT_HI_DEF,
  FEAT_SPATIAL,
  FEAT_VOCAL_ENHANCE,
} from '../protocol/constants';
import { accentForMode, STUDIO_COLORS, withAlpha } from './accent';
import { BatteryArc } from './BatteryArc';
import { MiniRssiGauge } from './MiniRssiGauge';
import { SegmentedBar } from './SegmentedBar';

interface HomeTabProps {
  state: BudsState;
  onConnectTap: () => void;
  onRefreshTap: () => void;
  onAncSelected: (modeByte: number) => void;
  onSwitchToggle: (id: number, on: boolean) => void;
  onVolumeEnhToggle: (on: boolean) => void;
  onOpenUsage: () => void;
}

interface QuickTileProps {
  title: string;
  subtitle: string;
  on: boolean;
  accent: string;
  onClick: () => void;
}

const QuickTile: React.FC<QuickTileProps> = ({ title, subtitle, on, accent, onClick }) => (
  <button
    type="button"
    onClick={onClick}
    className="w-full text-left studio-card-sm px-3.5 py-3 transition-colors duration-150 active:scale-[0.985]"
    style={{
      borderColor: on ? withAlpha(accent, 0.38) : STUDIO_COLORS.border,
      backgroundColor: on ? withAlpha(accent, 0.05) : STUDIO_COLORS.surface,
    }}
  >
    <div className="flex items-center justify-between gap-2">
      <span className="text-[13.5px] font-medium text-[#F2F4F8] truncate">{title}</span>
      <span
        className="text-[9.5px] font-semibold uppercase tracking-[0.06em] px-1.5 py-0.5 rounded-md shrink-0"
        style={{
          color: on ? accent : STUDIO_COLORS.textTertiary,
          backgroundColor: on ? withAlpha(accent, 0.14) : STUDIO_COLORS.elevated,
          border: `1px solid ${on ? withAlpha(accent, 0.42) : STUDIO_COLORS.border}`,
        }}
      >
        {on ? 'ON' : 'OFF'}
      </span>
    </div>
    <div className="text-[11px] text-[#636B78] mt-1">{subtitle}</div>
  </button>
);

export const HomeTab: React.FC<HomeTabProps> = ({
  state,
  onConnectTap,
  onRefreshTap,
  onAncSelected,
  onSwitchToggle,
  onVolumeEnhToggle,
  onOpenUsage,
}) => {
  const accent = accentForMode(state.ancMode);
  const isConnected = state.connectionState === 'connected';
  const isBusy = state.connectionState === 'connecting' || state.connectionState === 'reconnecting';

  const statusColor = isConnected
    ? STUDIO_COLORS.good
    : isBusy
      ? STUDIO_COLORS.warn
      : STUDIO_COLORS.textTertiary;

  const statusLabel = isConnected
    ? 'Connected'
    : state.connectionState === 'connecting'
      ? 'Connecting…'
      : state.connectionState === 'reconnecting'
        ? 'Reconnecting…'
        : state.statusMessage?.toLowerCase().includes('timed out')
          ? 'Connection timed out'
          : 'Disconnected';

  const powerBorder = isConnected
    ? withAlpha(STUDIO_COLORS.danger, 0.65)
    : isBusy
      ? withAlpha(STUDIO_COLORS.warn, 0.7)
      : STUDIO_COLORS.borderStrong;
  const powerColor = isConnected
    ? STUDIO_COLORS.danger
    : isBusy
      ? STUDIO_COLORS.warn
      : STUDIO_COLORS.textPrimary;

  const ancIndex = state.ancMode === 'anc' ? 0 : state.ancMode === 'off' ? 1 : 2;
  const strengthIndex = Math.max(
    0,
    ANC_STRENGTH_OPTIONS.findIndex((o) => o.wireByte === state.ancRaw)
  );
  const resolvedStrength =
    ANC_STRENGTH_OPTIONS.some((o) => o.wireByte === state.ancRaw) ? strengthIndex : 2;

  return (
    <div className="flex flex-col gap-3">
      {/* Header */}
      <header className="flex items-center justify-between pt-2 pb-1 px-0.5">
        <div className="min-w-0">
          <h1 className="text-[22px] font-bold tracking-tight text-[#F2F4F8] leading-tight truncate">
            Realme Buds T200
          </h1>
          <div className="flex items-center gap-1.5 mt-1">
            <span
              className="w-2 h-2 rounded-full shrink-0"
              style={{ backgroundColor: statusColor }}
            />
            <span
              className="text-[12.5px] font-medium"
              style={{
                color: isConnected
                  ? STUDIO_COLORS.good
                  : isBusy
                    ? STUDIO_COLORS.warn
                    : STUDIO_COLORS.textSecondary,
              }}
            >
              {statusLabel}
            </span>
          </div>
        </div>

        <div className="flex items-center gap-2 shrink-0">
          <button
            type="button"
            onClick={onRefreshTap}
            aria-label="Refresh status"
            className="w-9 h-9 rounded-[11px] bg-[#171A20] border border-[#323845] flex items-center justify-center text-[#F2F4F8] hover:bg-[#20242C] active:scale-95 transition-all"
          >
            <RotateCw
              className={`w-4 h-4 ${state.isRefreshing ? 'animate-spin opacity-75' : ''}`}
            />
          </button>
          <button
            type="button"
            onClick={onConnectTap}
            aria-label={isConnected ? 'Disconnect' : isBusy ? 'Cancel' : 'Connect'}
            className="w-9 h-9 rounded-[11px] bg-[#171A20] flex items-center justify-center hover:bg-[#20242C] active:scale-95 transition-all"
            style={{
              border: `1px solid ${powerBorder}`,
              color: powerColor,
            }}
          >
            <Power className="w-4 h-4" />
          </button>
        </div>
      </header>

      {/* Browser support notice (only when Web Serial unavailable) */}
      {!state.webSerialSupported && (
        <div className="flex items-start gap-2.5 px-3.5 py-2.5 rounded-xl bg-[#111317] border border-[#323845] text-[12px] text-[#9BA2AF]">
          <AlertCircle className="w-4 h-4 text-[#EAB308] shrink-0 mt-0.5" />
          <span>
            Web Serial requires Chrome on Android (138+) or desktop Chromium over HTTPS / localhost
            for live earbud control.
          </span>
        </div>
      )}

      {/* Battery Hero Card */}
      <section
        className="studio-card px-4 py-3.5"
        style={{ borderColor: isConnected ? withAlpha(accent, 0.2) : STUDIO_COLORS.border }}
      >
        <div className="flex items-center justify-between mb-1">
          <span className="text-[14px] font-medium text-[#9BA2AF]">Battery</span>
          <div className="flex items-center gap-1.5">
            <MiniRssiGauge side="L" dbm={state.rssiLeft} />
            <MiniRssiGauge side="R" dbm={state.rssiRight} />
          </div>
        </div>
        <div className="grid grid-cols-3 gap-2 pt-1">
          <BatteryArc
            label="Left"
            percent={state.batteryLeft ? state.batteryLeft.percent : null}
            charging={state.batteryLeft?.charging}
            accent={accent}
          />
          <BatteryArc
            label="Case"
            percent={state.batteryCase ? state.batteryCase.percent : null}
            charging={state.batteryCase?.charging}
            accent={accent}
          />
          <BatteryArc
            label="Right"
            percent={state.batteryRight ? state.batteryRight.percent : null}
            charging={state.batteryRight?.charging}
            accent={accent}
          />
        </div>
      </section>

      {/* Noise Control Card */}
      <section
        className="studio-card px-4 py-3.5"
        style={{ borderColor: isConnected ? withAlpha(accent, 0.24) : STUDIO_COLORS.border }}
      >
        <h2 className="text-[15px] font-medium text-[#F2F4F8] mb-2.5 pl-0.5">Noise Control</h2>
        <SegmentedBar
          labels={['ANC', 'Off', 'Transp']}
          selectedIndex={ancIndex}
          accent={accent}
          onSelect={(idx) => {
            onAncSelected(idx === 0 ? 0x08 : idx === 1 ? 0x01 : 0x02);
          }}
        />
        {state.ancMode === 'anc' && (
          <div className="pt-3 animate-fade-in">
            <div className="text-[10px] font-medium uppercase tracking-[0.08em] text-[#636B78] mb-1.5 pl-1">
              ANC Depth
            </div>
            <SegmentedBar
              labels={ANC_STRENGTH_OPTIONS.map((o) => o.label)}
              selectedIndex={resolvedStrength}
              accent={accent}
              compact
              onSelect={(idx) => onAncSelected(ANC_STRENGTH_OPTIONS[idx].wireByte)}
            />
          </div>
        )}
      </section>

      {/* Quick Toggles 3×2 */}
      <section>
        <div className="text-[11px] font-medium uppercase tracking-[0.08em] text-[#636B78] px-1 pt-1 pb-2">
          Quick Toggles
        </div>
        <div className="grid grid-cols-2 gap-2.5">
          <QuickTile
            title="Game Mode"
            subtitle="Low latency"
            on={state.gameModeOn}
            accent={STUDIO_COLORS.accentPrimary}
            onClick={() => onSwitchToggle(FEAT_GAME_MODE, !state.gameModeOn)}
          />
          <QuickTile
            title="Spatial Audio"
            subtitle="3D stage"
            on={state.spatialAudioOn}
            accent={STUDIO_COLORS.accentPrimary}
            onClick={() => onSwitchToggle(FEAT_SPATIAL, !state.spatialAudioOn)}
          />
          <QuickTile
            title="Hi-Def LDAC"
            subtitle="Re-links BT"
            on={state.hiDefOn}
            accent={STUDIO_COLORS.warn}
            onClick={() => onSwitchToggle(FEAT_HI_DEF, !state.hiDefOn)}
          />
          <QuickTile
            title="Volume Boost"
            subtitle="Sound enhancer"
            on={state.volumeEnhancerOn}
            accent={STUDIO_COLORS.accentTrans}
            onClick={() => onVolumeEnhToggle(!state.volumeEnhancerOn)}
          />
          <QuickTile
            title="Enhance Voices"
            subtitle="Vocal clarity"
            on={state.vocalEnhanceOn}
            accent={STUDIO_COLORS.accentPrimary}
            onClick={() => onSwitchToggle(FEAT_VOCAL_ENHANCE, !state.vocalEnhanceOn)}
          />
          <QuickTile
            title="Dual Connect"
            subtitle="Two devices"
            on={state.dualConnectionOn}
            accent={STUDIO_COLORS.accentAnc}
            onClick={() => onSwitchToggle(FEAT_DUAL_CONN, !state.dualConnectionOn)}
          />
        </div>
      </section>

      {/* Broader Total Listening Time Card (tap to open Devices, no "View" text) */}
      <button
        type="button"
        onClick={onOpenUsage}
        className="w-full text-left studio-card px-4 py-3.5 hover:border-[#323845] active:scale-[0.99] transition-all"
      >
        <div className="text-[12px] font-medium text-[#9BA2AF]">Total Listening Time</div>
        <div className="grid grid-cols-[1fr_auto_1fr] items-center gap-3.5 py-2">
          <div>
            <div className="text-[22px] font-bold text-[#F2F4F8] tabular-nums leading-tight">
              {UsageStore.formatDuration(state.localConnectedSec)}
            </div>
            <div className="text-[10.5px] text-[#636B78] mt-0.5">Total</div>
          </div>
          <div className="w-[1px] h-7 bg-[#22262E]" />
          <div>
            <div
              className="text-[22px] font-bold tabular-nums leading-tight"
              style={{ color: accent }}
            >
              {UsageStore.formatDuration(state.todayConnectedSec)}
            </div>
            <div className="text-[10.5px] text-[#636B78] mt-0.5">Today</div>
          </div>
        </div>
        <div className="grid grid-cols-3 items-center text-[11.5px] pt-0.5">
          <span className="font-medium text-[#9BA2AF] tabular-nums">
            {state.hwUseLeft > 0
              ? `Left ${UsageStore.formatDuration(state.hwUseLeft * 60)}`
              : 'Left —'}
          </span>
          <span className="font-medium text-[#9BA2AF] text-center tabular-nums">
            {state.hwUseRight > 0
              ? `Right ${UsageStore.formatDuration(state.hwUseRight * 60)}`
              : 'Right —'}
          </span>
          <span className="text-[#636B78] text-right tabular-nums">
            Audio {UsageStore.formatDuration(state.localAudioSec)}
          </span>
        </div>
      </button>
    </div>
  );
};
