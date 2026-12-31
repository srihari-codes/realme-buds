import React, { useState } from 'react';
import { ChevronRight } from 'lucide-react';
import { BudsState } from '../bluetooth/connection';
import { MACRO_OPTIONS, macroRunner } from '../bluetooth/macros';
import {
  GESTURE_ACTION_OPTIONS,
  GESTURE_SLOTS,
  gestureShortLabel,
} from '../protocol/constants';
import { accentForMode, STUDIO_COLORS, withAlpha } from './accent';
import { SheetConfig } from './BottomSheet';
import { SegmentedBar } from './SegmentedBar';
import { ToggleSwitch } from './ToggleSwitch';

interface ControlsTabProps {
  state: BudsState;
  onSetGesture: (side: number, actionByte: number, fnCode: number) => void;
  onSetCycleMask: (mask: number) => void;
  onOpenSheet: (sheet: SheetConfig) => void;
}

const CYCLE_MODES = [
  { bit: 0x08, label: 'ANC' },
  { bit: 0x01, label: 'Off' },
  { bit: 0x02, label: 'Transparency' },
] as const;

export const ControlsTab: React.FC<ControlsTabProps> = ({
  state,
  onSetGesture,
  onSetCycleMask,
  onOpenSheet,
}) => {
  const accent = accentForMode(state.ancMode);
  const [side, setSide] = useState<1 | 2>(1);
  const [macrosOn, setMacrosOn] = useState<boolean>(() => macroRunner.isEnabled());
  const [, setMacroRevision] = useState(0);

  const gestureCode = (actionByte: number): number => {
    const targetType = 0x01 | (actionByte << 8);
    return (
      state.gestures.find((g) => g.side === side && g.gestureType === targetType)?.action ?? 0x00
    );
  };

  const openActionPicker = (actionByte: number, slotLabel: string) => {
    const current = gestureCode(actionByte);
    let markedExtra = false;
    onOpenSheet({
      kind: 'options',
      title: `${side === 1 ? 'Left' : 'Right'} · ${slotLabel}`,
      subtitle: 'Choose what this gesture triggers',
      accent,
      options: GESTURE_ACTION_OPTIONS.map((opt) => {
        const header =
          opt.experimental && !markedExtra ? ((markedExtra = true), 'Extra Options') : undefined;
        return {
          label: opt.label,
          selected: current === opt.code,
          sectionHeader: header,
        };
      }),
      onSelect: (idx) => {
        onSetGesture(side, actionByte, GESTURE_ACTION_OPTIONS[idx].code);
      },
    });
  };

  const openMacroConfig = () => {
    const sideName = side === 1 ? 'Left' : 'Right';
    onOpenSheet({
      kind: 'options',
      title: 'Configure Macros',
      subtitle: `${sideName} bud gestures`,
      accent,
      options: GESTURE_SLOTS.map((slot) => ({
        label: slot.label,
        subtitle: macroRunner.getLabel(macroRunner.getBinding(side, slot.actionByte)),
      })),
      onSelect: (slotIdx) => {
        const slot = GESTURE_SLOTS[slotIdx];
        const current = macroRunner.getBinding(side, slot.actionByte);
        onOpenSheet({
          kind: 'options',
          title: `${sideName} · ${slot.label}`,
          subtitle: 'Browser action',
          accent,
          options: MACRO_OPTIONS.map((opt) => ({
            label: opt.label,
            selected: opt.id === current,
          })),
          onSelect: (optIdx) => {
            macroRunner.setBinding(side, slot.actionByte, MACRO_OPTIONS[optIdx].id);
            setMacroRevision((r) => r + 1);
          },
        });
      },
    });
  };

  const toggleCycleBit = (bit: number) => {
    const next = state.ancCycleMask ^ bit;
    if (next === 0) return;
    onSetCycleMask(next);
  };

  return (
    <div className="flex flex-col gap-3">
      <h1 className="text-[22px] font-bold tracking-tight text-[#F2F4F8] pt-2 pb-1 px-0.5">
        Button Controls
      </h1>

      <SegmentedBar
        labels={['Left Bud', 'Right Bud']}
        selectedIndex={side === 1 ? 0 : 1}
        accent={accent}
        onSelect={(idx) => setSide(idx === 0 ? 1 : 2)}
      />

      {/* 3 Gesture Slot Rows */}
      <div className="flex flex-col gap-2.5 pt-0.5">
        {GESTURE_SLOTS.map((slot) => {
          const code = gestureCode(slot.actionByte);
          return (
            <button
              key={slot.actionByte}
              type="button"
              onClick={() => openActionPicker(slot.actionByte, slot.label)}
              className="w-full text-left studio-card px-4 py-3.5 flex items-center justify-between gap-3 hover:border-[#323845] active:scale-[0.99] transition-all"
            >
              <div className="min-w-0">
                <div className="text-[15.5px] font-medium text-[#F2F4F8]">{slot.label}</div>
                <div className="text-[12px] text-[#636B78] mt-0.5">{slot.subtitle}</div>
              </div>
              <div className="flex items-center gap-1.5 shrink-0">
                <span
                  className="px-2.5 py-1 rounded-lg text-[12.5px] font-medium bg-[#171A20] border border-[#323845]"
                  style={{ color: accent }}
                >
                  {gestureShortLabel(code)}
                </span>
                <ChevronRight className="w-4 h-4 text-[#636B78]" />
              </div>
            </button>
          );
        })}
      </div>

      {/* Noise Control Cycle (Touch & Hold) — ONLY ANC, Off, Transparency */}
      <section>
        <div className="text-[11px] font-medium uppercase tracking-[0.08em] text-[#636B78] px-1 pt-2 pb-2">
          Noise Control Cycle (Touch &amp; Hold)
        </div>
        <div className="studio-card px-4 py-3.5">
          <p className="text-[12px] text-[#9BA2AF] mb-2.5">
            Pick which modes Touch &amp; Hold cycles through:
          </p>
          <div className="grid grid-cols-3 gap-2">
            {CYCLE_MODES.map(({ bit, label }) => {
              const on = (state.ancCycleMask & bit) !== 0;
              return (
                <button
                  key={bit}
                  type="button"
                  onClick={() => toggleCycleBit(bit)}
                  className="py-2 px-2 rounded-xl text-[12.5px] font-medium transition-colors"
                  style={{
                    backgroundColor: on ? withAlpha(accent, 0.16) : STUDIO_COLORS.elevated,
                    border: `1px solid ${on ? withAlpha(accent, 0.45) : STUDIO_COLORS.borderStrong}`,
                    color: on ? STUDIO_COLORS.textPrimary : STUDIO_COLORS.textTertiary,
                  }}
                >
                  {label}
                </button>
              );
            })}
          </div>
        </div>
      </section>

      {/* Clean Minimal Macros Card */}
      <section>
        <div className="text-[11px] font-medium uppercase tracking-[0.08em] text-[#636B78] px-1 pt-1 pb-2">
          Macros
        </div>
        <div className="studio-card px-4 py-3">
          <div className="flex items-center justify-between py-1">
            <span className="text-[14.5px] font-medium text-[#F2F4F8]">Enable Macros</span>
            <ToggleSwitch
              checked={macrosOn}
              accent={accent}
              ariaLabel="Toggle Macros"
              onChange={(on) => {
                macroRunner.setEnabled(on);
                setMacrosOn(on);
              }}
            />
          </div>
          <button
            type="button"
            disabled={!macrosOn}
            onClick={openMacroConfig}
            className="w-full mt-2.5 py-2.5 px-4 rounded-xl text-[13px] font-medium transition-all disabled:opacity-35 disabled:cursor-not-allowed"
            style={{
              backgroundColor: macrosOn ? withAlpha(accent, 0.16) : STUDIO_COLORS.elevated,
              border: `1px solid ${macrosOn ? withAlpha(accent, 0.45) : STUDIO_COLORS.borderStrong}`,
              color: STUDIO_COLORS.textPrimary,
            }}
          >
            Configure Macros
          </button>
        </div>
      </section>
    </div>
  );
};
