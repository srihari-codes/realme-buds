import React from 'react';
import { STUDIO_COLORS } from './accent';

interface MiniRssiGaugeProps {
  side: 'L' | 'R';
  dbm: number | null;
}

export const MiniRssiGauge: React.FC<MiniRssiGaugeProps> = ({ side, dbm }) => {
  const cx = 23;
  const cy = 19;
  const r = 14.5;
  const frac = dbm !== null ? Math.max(0, Math.min(1, (dbm + 100) / 70)) : 0;
  const arcTotal = Math.PI * r;
  const color =
    dbm === null
      ? STUDIO_COLORS.borderStrong
      : dbm >= -62
        ? STUDIO_COLORS.good
        : dbm >= -78
          ? STUDIO_COLORS.warn
          : STUDIO_COLORS.danger;

  const angle = Math.PI * (1 - frac);
  const nr = r - 2.2;
  const nx = cx + nr * Math.cos(angle);
  const ny = cy - nr * Math.sin(angle);

  return (
    <div className="w-[46px] h-[36px] flex flex-col items-center justify-center gap-0.5 select-none" title={dbm !== null ? `${side} signal: ${dbm} dBm` : `${side} signal unavailable`}>
      <svg width="46" height="21" viewBox="0 0 46 21">
        <path
          d={`M ${cx - r} ${cy} A ${r} ${r} 0 0 1 ${cx + r} ${cy}`}
          fill="none"
          stroke={STUDIO_COLORS.borderStrong}
          strokeWidth="2.5"
          strokeLinecap="round"
        />
        {dbm !== null && (
          <>
            <path
              d={`M ${cx - r} ${cy} A ${r} ${r} 0 0 1 ${cx + r} ${cy}`}
              fill="none"
              stroke={color}
              strokeWidth="2.5"
              strokeLinecap="round"
              strokeDasharray={`${arcTotal * frac} ${arcTotal}`}
            />
            <line
              x1={cx}
              y1={cy}
              x2={nx}
              y2={ny}
              stroke={STUDIO_COLORS.textPrimary}
              strokeWidth="1.4"
              strokeLinecap="round"
            />
          </>
        )}
        <circle
          cx={cx}
          cy={cy}
          r="1.8"
          fill={dbm !== null ? STUDIO_COLORS.textPrimary : STUDIO_COLORS.textTertiary}
        />
      </svg>
      <span
        className="text-[9px] font-medium tabular-nums leading-none"
        style={{ color: dbm !== null ? STUDIO_COLORS.textSecondary : STUDIO_COLORS.textTertiary }}
      >
        {side} {dbm !== null ? dbm : '—'}
      </span>
    </div>
  );
};
