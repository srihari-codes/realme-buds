import React from 'react';
import { STUDIO_COLORS, withAlpha } from './accent';

interface SegmentedBarProps {
  labels: readonly string[];
  selectedIndex: number;
  accent?: string;
  compact?: boolean;
  showTrack?: boolean;
  onSelect: (index: number) => void;
}

export const SegmentedBar: React.FC<SegmentedBarProps> = ({
  labels,
  selectedIndex,
  accent = STUDIO_COLORS.accentPrimary,
  compact = false,
  showTrack = true,
  onSelect,
}) => {
  const count = labels.length;
  const pct = 100 / count;

  return (
    <div
      className="relative grid rounded-xl p-[3px]"
      style={{
        gridTemplateColumns: `repeat(${count}, minmax(0, 1fr))`,
        backgroundColor: showTrack ? '#0B0D10' : 'transparent',
        border: showTrack ? `1px solid ${STUDIO_COLORS.border}` : 'none',
      }}
    >
      {/* Sliding active pill */}
      <div
        className="absolute top-[3px] bottom-[3px] rounded-[9px] transition-transform duration-200 ease-out pointer-events-none"
        style={{
          width: `calc(${pct}% - ${6 / count}px)`,
          left: '3px',
          transform: `translateX(${selectedIndex * 100}%)`,
          backgroundColor: withAlpha(accent, 0.16),
          border: `1px solid ${withAlpha(accent, 0.42)}`,
        }}
      />
      {labels.map((label, idx) => {
        const active = idx === selectedIndex;
        return (
          <button
            key={label}
            type="button"
            onClick={() => onSelect(idx)}
            className={`relative z-10 font-medium transition-colors rounded-[9px] truncate ${
              compact ? 'py-2 text-[12px]' : 'py-2.5 text-[13px]'
            }`}
            style={{
              color: active ? accent : STUDIO_COLORS.textSecondary,
            }}
          >
            {label}
          </button>
        );
      })}
    </div>
  );
};
