import React, { useState } from 'react';
import { BudsState } from '../bluetooth/connection';
import { BUILTIN_EQ_PRESETS, DEFAULT_EQ_FREQS, FEAT_DYNAMIC_AUDIO } from '../protocol/constants';
import { CustomEqPreset } from '../protocol/types';
import { accentForMode, STUDIO_COLORS, withAlpha } from './accent';
import { SheetConfig } from './BottomSheet';
import { DynamicSlider } from './DynamicSlider';
import { EqCurve } from './EqCurve';
import { ToggleSwitch } from './ToggleSwitch';

interface SoundTabProps {
  state: BudsState;
  onSelectBuiltInEq: (id: number) => void;
  onSaveCustomEq: (preset: CustomEqPreset, createNew: boolean) => void;
  onDeleteCustomEq: (preset: CustomEqPreset) => void;
  onSwitchToggle: (id: number, on: boolean) => void;
  onDynamicBandChange: (band: number, level: number) => void;
  onOpenSheet: (sheet: SheetConfig) => void;
}

export const SoundTab: React.FC<SoundTabProps> = ({
  state,
  onSelectBuiltInEq,
  onSaveCustomEq,
  onDeleteCustomEq,
  onSwitchToggle,
  onDynamicBandChange,
  onOpenSheet,
}) => {
  const accent = accentForMode(state.ancMode);
  const [wideRange, setWideRange] = useState(false);
  const eqLim = wideRange ? 10 : 6;
  const bandLim = wideRange ? 10 : 5;

  const activePreset =
    state.customEqs.find((p) => p.id === state.eqCurrentId) ??
    state.customEqs.find((p) => p.selected) ??
    state.customEqs[0] ??
    null;

  const handleNewEq = () => {
    if (state.customEqs.length >= 3) {
      onOpenSheet({
        kind: 'confirm',
        title: 'Preset limit reached',
        message: 'Your earbuds support up to 3 custom EQ presets. Delete one first to add another.',
        confirmLabel: 'Got it',
        cancelLabel: null,
        accent,
        onConfirm: () => {},
      });
      return;
    }
    onOpenSheet({
      kind: 'input',
      title: 'New Custom EQ',
      subtitle: 'Give your equalizer preset a name',
      initial: `Custom${state.customEqs.length + 1}`,
      placeholder: 'Preset name',
      confirmLabel: 'Create',
      accent,
      onSubmit: (raw) => {
        const name = raw || 'Custom';
        onSaveCustomEq(
          {
            id: 0,
            name,
            selected: true,
            minGain: -6,
            maxGain: 6,
            freqs: [...DEFAULT_EQ_FREQS],
            gains: [0, 0, 0, 0, 0, 0],
          },
          true
        );
      },
    });
  };

  const handleDeleteEq = () => {
    if (!activePreset) return;
    onOpenSheet({
      kind: 'confirm',
      title: `Delete ${activePreset.name}?`,
      message: 'Removes this custom EQ preset from your earbuds.',
      confirmLabel: 'Delete',
      destructive: true,
      onConfirm: () => onDeleteCustomEq(activePreset),
    });
  };

  return (
    <div className="flex flex-col gap-3">
      <h1 className="text-[22px] font-bold tracking-tight text-[#F2F4F8] pt-2 pb-1 px-0.5">
        Sound Studio
      </h1>

      {/* 2×2 Built-in EQ Mode */}
      <section>
        <div className="text-[11px] font-medium uppercase tracking-[0.08em] text-[#636B78] px-1 pb-2">
          EQ Mode
        </div>
        <div className="grid grid-cols-2 gap-2.5">
          {BUILTIN_EQ_PRESETS.map((preset) => {
            const selected = state.eqCurrentId === preset.id;
            return (
              <button
                key={preset.id}
                type="button"
                onClick={() => onSelectBuiltInEq(preset.id)}
                className="text-left studio-card-sm px-3.5 py-3 transition-colors duration-150 active:scale-[0.985]"
                style={{
                  borderColor: selected ? withAlpha(accent, 0.45) : STUDIO_COLORS.border,
                  backgroundColor: selected ? withAlpha(accent, 0.06) : STUDIO_COLORS.surface,
                }}
              >
                <div className="text-[14px] font-medium text-[#F2F4F8]">{preset.label}</div>
                <div className="text-[11.5px] text-[#636B78] mt-0.5">{preset.subtitle}</div>
              </button>
            );
          })}
        </div>
      </section>

      {/* Custom Equalizer (Max 3, 6 bands 50Hz–16kHz) */}
      <section>
        <div className="text-[11px] font-medium uppercase tracking-[0.08em] text-[#636B78] px-1 pt-1 pb-2">
          Custom Equalizer (Max 3)
        </div>
        <div className="studio-card p-3.5">
          {/* Saved preset chips */}
          <div className="flex flex-wrap items-center gap-2 pb-2.5">
            {state.customEqs.length === 0 ? (
              <span className="text-[12px] text-[#636B78]">No custom presets yet — tap + New</span>
            ) : (
              state.customEqs.map((preset) => {
                const isSel = state.eqCurrentId === preset.id;
                return (
                  <button
                    key={preset.id}
                    type="button"
                    onClick={() => onSelectBuiltInEq(preset.id)}
                    className="px-3 py-1 rounded-lg text-[12px] font-medium transition-colors"
                    style={{
                      backgroundColor: isSel ? withAlpha(accent, 0.16) : STUDIO_COLORS.elevated,
                      border: `1px solid ${isSel ? withAlpha(accent, 0.45) : STUDIO_COLORS.borderStrong}`,
                      color: isSel ? accent : STUDIO_COLORS.textSecondary,
                    }}
                  >
                    {preset.name}
                  </button>
                );
              })
            )}
          </div>

          <div className="flex items-center justify-between gap-2 px-0.5 pb-1">
            <span className="text-[14px] font-medium text-[#F2F4F8] truncate">
              {activePreset ? `${activePreset.name} · 50Hz–16kHz` : 'Equalizer · 50Hz–16kHz'}
            </span>
            <button
              type="button"
              onClick={() => setWideRange((v) => !v)}
              className="studio-pill-btn px-2.5 py-1 text-[11px] font-medium tabular-nums shrink-0"
            >
              ±{eqLim} dB
            </button>
          </div>

          <EqCurve
            freqs={activePreset?.freqs ?? DEFAULT_EQ_FREQS}
            gains={(activePreset?.gains ?? [0, 0, 0, 0, 0, 0]).map((g) =>
              Math.max(-eqLim, Math.min(eqLim, g))
            )}
            minDb={-eqLim}
            maxDb={eqLim}
            accent={accent}
            onChange={(gains, isFinal) => {
              if (!isFinal) return;
              if (activePreset) {
                onSaveCustomEq({ ...activePreset, gains }, false);
              } else {
                onSaveCustomEq(
                  {
                    id: 0,
                    name: 'Custom1',
                    selected: true,
                    minGain: -6,
                    maxGain: 6,
                    freqs: [...DEFAULT_EQ_FREQS],
                    gains,
                  },
                  true
                );
              }
            }}
          />

          <div className="grid grid-cols-3 gap-2 pt-2">
            <button
              type="button"
              disabled={!activePreset}
              onClick={() => {
                if (!activePreset) return;
                onSaveCustomEq(
                  { ...activePreset, gains: activePreset.freqs.map(() => 0) },
                  false
                );
              }}
              className="studio-pill-btn py-2 text-[12.5px] font-medium disabled:opacity-40"
            >
              Reset
            </button>
            <button
              type="button"
              onClick={handleNewEq}
              className={`studio-pill-btn py-2 text-[12.5px] font-medium ${
                state.customEqs.length >= 3 ? 'opacity-45' : ''
              }`}
            >
              + New
            </button>
            <button
              type="button"
              disabled={!activePreset}
              onClick={handleDeleteEq}
              className="studio-pill-btn py-2 text-[12.5px] font-medium disabled:opacity-40"
            >
              Delete
            </button>
          </div>
        </div>
      </section>

      {/* Dynamic Audio (3-band sliders locked when OFF, no subtitle) */}
      <section>
        <div className="text-[11px] font-medium uppercase tracking-[0.08em] text-[#636B78] px-1 pt-1 pb-2">
          Dynamic Audio
        </div>
        <div className="studio-card px-4 py-3">
          <div className="flex items-center justify-between py-1">
            <span className="text-[14.5px] font-medium text-[#F2F4F8]">Dynamic Audio</span>
            <ToggleSwitch
              checked={state.dynamicAudioOn}
              accent={accent}
              ariaLabel="Toggle Dynamic Audio"
              onChange={(on) => onSwitchToggle(FEAT_DYNAMIC_AUDIO, on)}
            />
          </div>
          <div className="h-[1px] bg-[#22262E] my-2" />
          <div
            className="transition-opacity duration-150"
            style={{ opacity: state.dynamicAudioOn ? 1 : 0.34 }}
          >
            <DynamicSlider
              label="Low"
              value={state.dynamicLow}
              min={-bandLim}
              max={bandLim}
              accent={accent}
              disabled={!state.dynamicAudioOn}
              onChange={(v, fin) => {
                if (fin) onDynamicBandChange(1, v);
              }}
            />
            <DynamicSlider
              label="Mid"
              value={state.dynamicMid}
              min={-bandLim}
              max={bandLim}
              accent={accent}
              disabled={!state.dynamicAudioOn}
              onChange={(v, fin) => {
                if (fin) onDynamicBandChange(2, v);
              }}
            />
            <DynamicSlider
              label="High"
              value={state.dynamicHigh}
              min={-bandLim}
              max={bandLim}
              accent={accent}
              disabled={!state.dynamicAudioOn}
              onChange={(v, fin) => {
                if (fin) onDynamicBandChange(3, v);
              }}
            />
          </div>
        </div>
      </section>
    </div>
  );
};
