import React, { useEffect, useState } from 'react';
import { Check } from 'lucide-react';
import { STUDIO_COLORS, withAlpha } from './accent';

export interface SheetOption {
  label: string;
  subtitle?: string;
  selected?: boolean;
  sectionHeader?: string;
}

export type SheetConfig =
  | {
      kind: 'options';
      title: string;
      subtitle?: string;
      accent?: string;
      options: SheetOption[];
      onSelect: (index: number) => void;
    }
  | {
      kind: 'confirm';
      title: string;
      message: string;
      confirmLabel: string;
      cancelLabel?: string | null;
      destructive?: boolean;
      accent?: string;
      onConfirm: () => void;
    }
  | {
      kind: 'input';
      title: string;
      subtitle?: string;
      initial: string;
      placeholder?: string;
      confirmLabel: string;
      accent?: string;
      onSubmit: (value: string) => void;
    };

interface BottomSheetProps {
  sheet: SheetConfig | null;
  onClose: () => void;
}

export const BottomSheet: React.FC<BottomSheetProps> = ({ sheet, onClose }) => {
  const [inputValue, setInputValue] = useState('');

  useEffect(() => {
    if (sheet?.kind === 'input') {
      setInputValue(sheet.initial);
    }
  }, [sheet]);

  useEffect(() => {
    if (!sheet) return;
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [sheet, onClose]);

  if (!sheet) return null;

  const accent =
    sheet.kind === 'confirm' && sheet.destructive
      ? STUDIO_COLORS.danger
      : sheet.accent || STUDIO_COLORS.accentPrimary;

  return (
    <div
      className="fixed inset-0 z-50 flex items-end justify-center bg-black/70 animate-fade-in"
      onClick={onClose}
    >
      <div
        role="dialog"
        aria-modal="true"
        className="w-full max-w-[440px] max-h-[82dvh] bg-[#13161B] border border-b-0 border-[#282D38] rounded-t-[20px] px-4 pt-3 pb-6 flex flex-col animate-sheet-up"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Drag handle */}
        <div className="w-9 h-1 rounded-full bg-[#323845] mx-auto mb-4 shrink-0" />

        <div className="px-1 pb-3 shrink-0">
          <h2 className="text-[17px] font-semibold text-[#F2F4F8] leading-snug">{sheet.title}</h2>
          {'subtitle' in sheet && sheet.subtitle && (
            <p className="text-[12.5px] text-[#9BA2AF] mt-1">{sheet.subtitle}</p>
          )}
        </div>

        {sheet.kind === 'options' && (
          <div className="overflow-y-auto flex-1 pr-0.5 space-y-1">
            {sheet.options.map((opt, idx) => (
              <React.Fragment key={`${opt.label}-${idx}`}>
                {opt.sectionHeader && (
                  <div className="text-[10.5px] font-medium uppercase tracking-[0.08em] text-[#636B78] px-2 pt-3 pb-1">
                    {opt.sectionHeader}
                  </div>
                )}
                <button
                  type="button"
                  onClick={() => {
                    onClose();
                    sheet.onSelect(idx);
                  }}
                  className="w-full text-left px-3 py-2.5 rounded-xl flex items-center justify-between gap-3 transition-colors"
                  style={{
                    backgroundColor: opt.selected ? withAlpha(accent, 0.12) : 'transparent',
                    border: `1px solid ${opt.selected ? withAlpha(accent, 0.35) : 'transparent'}`,
                  }}
                >
                  <div className="min-w-0">
                    <div
                      className="text-[14px] font-medium truncate"
                      style={{ color: opt.selected ? accent : STUDIO_COLORS.textPrimary }}
                    >
                      {opt.label}
                    </div>
                    {opt.subtitle && (
                      <div className="text-[11.5px] text-[#636B78] truncate mt-0.5">
                        {opt.subtitle}
                      </div>
                    )}
                  </div>
                  {opt.selected && <Check className="w-4 h-4 shrink-0" style={{ color: accent }} />}
                </button>
              </React.Fragment>
            ))}
          </div>
        )}

        {sheet.kind === 'confirm' && (
          <div className="px-1">
            <p className="text-[13.5px] text-[#9BA2AF] leading-relaxed mb-5">{sheet.message}</p>
            <div className="flex gap-2.5">
              {sheet.cancelLabel !== null && (
                <button
                  type="button"
                  onClick={onClose}
                  className="flex-1 py-2.5 px-4 text-[13.5px] font-medium studio-pill-btn text-[#9BA2AF]"
                >
                  {sheet.cancelLabel ?? 'Cancel'}
                </button>
              )}
              <button
                type="button"
                onClick={() => {
                  onClose();
                  sheet.onConfirm();
                }}
                className="flex-1 py-2.5 px-4 text-[13.5px] font-semibold rounded-xl transition-opacity hover:opacity-90"
                style={{
                  backgroundColor: withAlpha(accent, 0.18),
                  border: `1px solid ${withAlpha(accent, 0.55)}`,
                  color: sheet.destructive ? '#FCA5A5' : accent,
                }}
              >
                {sheet.confirmLabel}
              </button>
            </div>
          </div>
        )}

        {sheet.kind === 'input' && (
          <form
            className="px-1"
            onSubmit={(e) => {
              e.preventDefault();
              const val = inputValue.trim();
              onClose();
              sheet.onSubmit(val);
            }}
          >
            <input
              type="text"
              autoFocus
              maxLength={20}
              value={inputValue}
              onChange={(e) => setInputValue(e.target.value)}
              placeholder={sheet.placeholder}
              className="w-full px-3.5 py-2.5 rounded-xl bg-[#0B0D10] border border-[#323845] text-[#F2F4F8] text-[14px] placeholder-[#636B78] focus:outline-none focus:border-[#60A5FA] mb-4"
            />
            <div className="flex gap-2.5">
              <button
                type="button"
                onClick={onClose}
                className="flex-1 py-2.5 px-4 text-[13.5px] font-medium studio-pill-btn text-[#9BA2AF]"
              >
                Cancel
              </button>
              <button
                type="submit"
                className="flex-1 py-2.5 px-4 text-[13.5px] font-semibold rounded-xl transition-opacity hover:opacity-90"
                style={{
                  backgroundColor: withAlpha(accent, 0.18),
                  border: `1px solid ${withAlpha(accent, 0.55)}`,
                  color: accent,
                }}
              >
                {sheet.confirmLabel}
              </button>
            </div>
          </form>
        )}
      </div>
    </div>
  );
};
