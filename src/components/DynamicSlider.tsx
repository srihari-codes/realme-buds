import React, { useState } from 'react';
import { STUDIO_COLORS } from './accent';

interface DynamicSliderProps {
  label: string;
  value: number;
  min: number;
  max: number;
  accent: string;
  disabled: boolean;
  onChange: (value: number, isFinal: boolean) => void;
}

export const DynamicSlider: React.FC<DynamicSliderProps> = ({
  label,
  value,
  min,
  max,
  accent,
  disabled,
  onChange,
}) => {
  const [draft, setDraft] = useState<number | null>(null);
  const shown = draft ?? value;
  const zeroPct = ((0 - min) / Math.max(1, max - min)) * 100;
  const valPct = ((shown - min) / Math.max(1, max - min)) * 100;
  const left = Math.min(zeroPct, valPct);
  const width = Math.abs(valPct - zeroPct);

  return (
    <div className="flex items-center gap-3 py-1.5">
      <span className="w-10 text-[13px] font-medium text-[#9BA2AF] shrink-0">{label}</span>
      <div className="relative flex-1 flex items-center h-7">
        {/* Flat track */}
        <div className="w-full h-[3px] rounded-full bg-[#22262E] relative overflow-hidden">
          <div
            className="absolute top-0 bottom-0 rounded-full"
            style={{
              left: `${left}%`,
              width: `${width}%`,
              backgroundColor: accent,
            }}
          />
        </div>
        {/* Center notch */}
        <span
          className="absolute top-1/2 -translate-y-1/2 w-[1.5px] h-2.5 bg-[#323845] pointer-events-none"
          style={{ left: `${zeroPct}%` }}
        />
        <input
          type="range"
          min={min}
          max={max}
          step={1}
          disabled={disabled}
          value={shown}
          aria-label={`${label} dynamic audio level`}
          className="studio-range absolute inset-0"
          style={{ '--slider-accent': accent } as React.CSSProperties}
          onChange={(e) => {
            const v = parseInt(e.target.value, 10);
            setDraft(v);
            onChange(v, false);
          }}
          onPointerUp={() => {
            if (draft !== null) {
              onChange(draft, true);
              setDraft(null);
            }
          }}
          onKeyUp={() => {
            if (draft !== null) {
              onChange(draft, true);
              setDraft(null);
            }
          }}
        />
      </div>
      <span
        className="w-7 text-right text-[12.5px] font-medium tabular-nums shrink-0"
        style={{ color: STUDIO_COLORS.textPrimary }}
      >
        {shown > 0 ? `+${shown}` : shown}
      </span>
    </div>
  );
};
