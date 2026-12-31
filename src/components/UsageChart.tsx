import React from 'react';
import { DailyUsageEntry } from '../bluetooth/usage-store';
import { STUDIO_COLORS } from './accent';

interface UsageChartProps {
  history: DailyUsageEntry[];
  accent: string;
}

export const UsageChart: React.FC<UsageChartProps> = ({ history, accent }) => {
  if (history.length === 0) return null;
  const maxSec = Math.max(60, ...history.map((d) => d.seconds));

  return (
    <div className="grid grid-cols-7 gap-2 pt-1 h-[86px] items-end">
      {history.map((entry, idx) => {
        const isToday = idx === history.length - 1;
        const pct = entry.seconds > 0 ? Math.max(7, (entry.seconds / maxSec) * 100) : 0;
        return (
          <div key={entry.dateKey} className="flex flex-col items-center gap-1.5 h-full justify-end">
            <div className="w-3.5 flex-1 rounded bg-[#171A20] relative overflow-hidden">
              {pct > 0 && (
                <div
                  className="absolute bottom-0 left-0 right-0 rounded transition-all duration-300"
                  style={{
                    height: `${pct}%`,
                    backgroundColor: isToday ? accent : STUDIO_COLORS.borderStrong,
                  }}
                />
              )}
            </div>
            <span
              className="text-[10.5px] font-medium leading-none"
              style={{ color: isToday ? STUDIO_COLORS.textPrimary : STUDIO_COLORS.textTertiary }}
            >
              {entry.day}
            </span>
          </div>
        );
      })}
    </div>
  );
};
