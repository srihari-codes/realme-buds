import React from 'react';
import { Zap } from 'lucide-react';
import { STUDIO_COLORS } from './accent';

interface BatteryArcProps {
  label: string;
  percent: number | null;
  charging?: boolean;
  accent?: string;
}

export const BatteryArc: React.FC<BatteryArcProps> = ({
  label,
  percent,
  charging = false,
  accent = STUDIO_COLORS.accentPrimary,
}) => {
  const size = 82;
  const stroke = 4;
  const radius = (size - stroke * 2) / 2;
  const circumference = 2 * Math.PI * radius;
  const isKnown = percent !== null && !(label === 'Case' && percent === 0);
  const clamped = isKnown ? Math.max(0, Math.min(100, percent)) : 0;
  const sweepRatio = 0.78; // sleek open studio arc
  const arcLength = circumference * sweepRatio;
  const progress = arcLength * (clamped / 100);

  const color = !isKnown
    ? STUDIO_COLORS.borderStrong
    : clamped <= 15
      ? STUDIO_COLORS.danger
      : clamped <= 30
        ? STUDIO_COLORS.warn
        : charging
          ? STUDIO_COLORS.good
          : accent;

  return (
    <div className="flex flex-col items-center">
      <div className="relative" style={{ width: size, height: size }}>
        <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`} className="rotate-[130deg]">
          <circle
            cx={size / 2}
            cy={size / 2}
            r={radius}
            fill="none"
            stroke={STUDIO_COLORS.elevated}
            strokeWidth={stroke}
            strokeLinecap="round"
            strokeDasharray={`${arcLength} ${circumference}`}
          />
          {isKnown && clamped > 0 && (
            <circle
              cx={size / 2}
              cy={size / 2}
              r={radius}
              fill="none"
              stroke={color}
              strokeWidth={stroke}
              strokeLinecap="round"
              strokeDasharray={`${progress} ${circumference}`}
              style={{ transition: 'stroke-dasharray 260ms ease, stroke 200ms ease' }}
            />
          )}
        </svg>
        <div className="absolute inset-0 flex flex-col items-center justify-center">
          <div className="flex items-center gap-0.5 tabular-nums text-[17px] font-bold text-[#F2F4F8] leading-none">
            {isKnown ? `${clamped}%` : '—'}
            {isKnown && charging && <Zap className="w-3 h-3 text-[#22C55E] fill-[#22C55E]" />}
          </div>
          <span className="text-[10.5px] font-medium text-[#636B78] mt-1">{label}</span>
        </div>
      </div>
    </div>
  );
};
