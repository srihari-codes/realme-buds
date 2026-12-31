import React, { useRef, useState } from 'react';
import { STUDIO_COLORS, withAlpha } from './accent';

interface EqCurveProps {
  freqs: readonly number[];
  gains: number[];
  minDb: number;
  maxDb: number;
  accent: string;
  onChange: (gains: number[], isFinal: boolean) => void;
}

export const EqCurve: React.FC<EqCurveProps> = ({
  freqs,
  gains,
  minDb,
  maxDb,
  accent,
  onChange,
}) => {
  const svgRef = useRef<SVGSVGElement | null>(null);
  const [activeIndex, setActiveIndex] = useState<number>(-1);
  const [draftGains, setDraftGains] = useState<number[] | null>(null);

  const w = 360;
  const h = 198;
  const padL = 24;
  const padR = 24;
  const padT = 26;
  const padB = 32;

  const shown = draftGains ?? gains;
  const usableW = w - padL - padR;
  const usableH = h - padT - padB;

  const xOf = (i: number) =>
    shown.length <= 1 ? w / 2 : padL + (usableW * i) / (shown.length - 1);
  const yOf = (g: number) => {
    const frac = (g - minDb) / Math.max(1, maxDb - minDb);
    return padT + usableH * (1 - Math.max(0, Math.min(1, frac)));
  };

  const zeroY = yOf(0);
  const pts = shown.map((g, i) => ({ x: xOf(i), y: yOf(g) }));

  let curveD = '';
  if (pts.length > 0) {
    curveD = `M ${pts[0].x} ${pts[0].y}`;
    for (let i = 0; i < pts.length - 1; i++) {
      const mx = (pts[i].x + pts[i + 1].x) / 2;
      curveD += ` C ${mx} ${pts[i].y}, ${mx} ${pts[i + 1].y}, ${pts[i + 1].x} ${pts[i + 1].y}`;
    }
  }
  const fillD =
    pts.length > 0
      ? `${curveD} L ${pts[pts.length - 1].x} ${zeroY} L ${pts[0].x} ${zeroY} Z`
      : '';

  const pointerToDb = (clientY: number): number => {
    const rect = svgRef.current?.getBoundingClientRect();
    if (!rect || rect.height === 0) return 0;
    const svgY = ((clientY - rect.top) / rect.height) * h;
    const frac = Math.max(0, Math.min(1, 1 - (svgY - padT) / usableH));
    return Math.max(minDb, Math.min(maxDb, Math.round(minDb + frac * (maxDb - minDb))));
  };

  const nearestBand = (clientX: number): number => {
    const rect = svgRef.current?.getBoundingClientRect();
    if (!rect || rect.width === 0) return 0;
    const svgX = ((clientX - rect.left) / rect.width) * w;
    let best = 0;
    let bestDist = Infinity;
    for (let i = 0; i < shown.length; i++) {
      const d = Math.abs(xOf(i) - svgX);
      if (d < bestDist) {
        bestDist = d;
        best = i;
      }
    }
    return best;
  };

  const handlePointerDown = (e: React.PointerEvent<SVGSVGElement>) => {
    if (shown.length === 0) return;
    e.currentTarget.setPointerCapture(e.pointerId);
    const idx = nearestBand(e.clientX);
    const nextVal = pointerToDb(e.clientY);
    const next = [...shown];
    next[idx] = nextVal;
    setActiveIndex(idx);
    setDraftGains(next);
    onChange(next, false);
  };

  const handlePointerMove = (e: React.PointerEvent<SVGSVGElement>) => {
    if (activeIndex < 0) return;
    const nextVal = pointerToDb(e.clientY);
    const base = draftGains ?? gains;
    if (base[activeIndex] === nextVal) return;
    const next = [...base];
    next[activeIndex] = nextVal;
    setDraftGains(next);
    onChange(next, false);
  };

  const handlePointerUp = () => {
    if (activeIndex < 0) return;
    const final = draftGains ?? gains;
    setActiveIndex(-1);
    setDraftGains(null);
    onChange(final, true);
  };

  return (
    <svg
      ref={svgRef}
      viewBox={`0 0 ${w} ${h}`}
      className="w-full h-[198px] touch-none select-none cursor-ns-resize"
      onPointerDown={handlePointerDown}
      onPointerMove={handlePointerMove}
      onPointerUp={handlePointerUp}
      onPointerCancel={handlePointerUp}
    >
      {/* Vertical grid & frequency labels */}
      {pts.map((pt, i) => {
        const freq = freqs[i] ?? 0;
        const label = freq >= 1000 ? `${freq / 1000}k` : `${freq}`;
        return (
          <g key={freq}>
            <line
              x1={pt.x}
              y1={padT}
              x2={pt.x}
              y2={h - padB}
              stroke={STUDIO_COLORS.border}
              strokeWidth="0.9"
            />
            <text
              x={pt.x}
              y={h - 9}
              textAnchor="middle"
              fill={STUDIO_COLORS.textTertiary}
              fontSize="10.5"
              className="tabular-nums"
            >
              {label}
            </text>
          </g>
        );
      })}

      {/* Zero line */}
      <line
        x1={padL}
        y1={zeroY}
        x2={w - padR}
        y2={zeroY}
        stroke={STUDIO_COLORS.borderStrong}
        strokeWidth="1"
        strokeDasharray="6 6"
      />

      {/* Area tint */}
      {fillD && <path d={fillD} fill={withAlpha(accent, 0.11)} />}

      {/* Curve stroke */}
      {curveD && (
        <path
          d={curveD}
          fill="none"
          stroke={accent}
          strokeWidth="2"
          strokeLinecap="round"
        />
      )}

      {/* Draggable nodes */}
      {pts.map((pt, i) => {
        const g = shown[i];
        const isActive = i === activeIndex;
        return (
          <g key={`n-${i}`}>
            <circle
              cx={pt.x}
              cy={pt.y}
              r={isActive ? 7.5 : 5.5}
              fill={STUDIO_COLORS.surface}
              stroke={isActive ? STUDIO_COLORS.textPrimary : accent}
              strokeWidth="1.8"
            />
            <text
              x={pt.x}
              y={Math.max(11, pt.y - 12)}
              textAnchor="middle"
              fill={isActive ? STUDIO_COLORS.textPrimary : STUDIO_COLORS.textSecondary}
              fontSize="10"
              fontWeight="500"
              className="tabular-nums"
            >
              {g > 0 ? `+${g}` : g}
            </text>
          </g>
        );
      })}
    </svg>
  );
};
