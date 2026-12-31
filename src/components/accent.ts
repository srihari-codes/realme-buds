import { AncModeKey } from '../protocol/types';

export const STUDIO_COLORS = {
  bg: '#08090B',
  surface: '#111317',
  elevated: '#171A20',
  active: '#20242C',
  border: '#22262E',
  borderStrong: '#323845',
  textPrimary: '#F2F4F8',
  textSecondary: '#9BA2AF',
  textTertiary: '#636B78',
  accentPrimary: '#E8EDF5',
  accentAnc: '#60A5FA',
  accentTrans: '#34D399',
  good: '#22C55E',
  warn: '#EAB308',
  danger: '#EF4444',
} as const;

export function accentForMode(mode: AncModeKey): string {
  if (mode === 'anc') return STUDIO_COLORS.accentAnc;
  if (mode === 'transparent') return STUDIO_COLORS.accentTrans;
  return STUDIO_COLORS.accentPrimary;
}

export function withAlpha(hex: string, alpha: number): string {
  const clean = hex.replace('#', '');
  const r = parseInt(clean.slice(0, 2), 16);
  const g = parseInt(clean.slice(2, 4), 16);
  const b = parseInt(clean.slice(4, 6), 16);
  return `rgba(${r}, ${g}, ${b}, ${Math.max(0, Math.min(1, alpha))})`;
}
