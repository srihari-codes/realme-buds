import React from 'react';
import { STUDIO_COLORS, withAlpha } from './accent';

interface ToggleSwitchProps {
  checked: boolean;
  accent?: string;
  disabled?: boolean;
  onChange: (checked: boolean) => void;
  ariaLabel?: string;
}

export const ToggleSwitch: React.FC<ToggleSwitchProps> = ({
  checked,
  accent = STUDIO_COLORS.accentPrimary,
  disabled = false,
  onChange,
  ariaLabel,
}) => {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={ariaLabel}
      disabled={disabled}
      onClick={() => onChange(!checked)}
      className="relative w-11 h-6 rounded-full transition-colors duration-150 shrink-0 disabled:opacity-40"
      style={{
        backgroundColor: checked ? withAlpha(accent, 0.25) : STUDIO_COLORS.elevated,
        border: `1px solid ${checked ? withAlpha(accent, 0.65) : STUDIO_COLORS.borderStrong}`,
      }}
    >
      <span
        className="absolute top-[2px] left-[2px] w-[18px] h-[18px] rounded-full transition-transform duration-150"
        style={{
          transform: checked ? 'translateX(20px)' : 'translateX(0px)',
          backgroundColor: checked ? accent : STUDIO_COLORS.textSecondary,
        }}
      />
    </button>
  );
};
