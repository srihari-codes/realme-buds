import React from 'react';
import { Check, AlertCircle, Info, X } from 'lucide-react';

export interface ToastMessage {
  id: string;
  type: 'success' | 'error' | 'info';
  title: string;
  message?: string;
}

interface ToastContainerProps {
  toasts: ToastMessage[];
  onDismiss: (id: string) => void;
}

export const ToastContainer: React.FC<ToastContainerProps> = ({ toasts, onDismiss }) => {
  if (toasts.length === 0) return null;

  return (
    <div className="fixed top-4 left-1/2 -translate-x-1/2 z-50 flex flex-col gap-2 w-full max-w-[408px] px-4 pointer-events-none select-none">
      {toasts.map((toast) => (
        <div
          key={toast.id}
          className="pointer-events-auto py-2.5 px-3.5 rounded-xl bg-[#13161B] border border-[#323845] flex items-center justify-between gap-2.5 animate-fade-in"
        >
          <div className="flex items-center gap-2.5 min-w-0">
            {toast.type === 'success' ? (
              <span className="w-5 h-5 rounded-full bg-[#22C55E]/15 flex items-center justify-center shrink-0">
                <Check className="w-3 h-3 text-[#22C55E]" />
              </span>
            ) : toast.type === 'error' ? (
              <span className="w-5 h-5 rounded-full bg-[#EF4444]/15 flex items-center justify-center shrink-0">
                <AlertCircle className="w-3 h-3 text-[#EF4444]" />
              </span>
            ) : (
              <span className="w-5 h-5 rounded-full bg-[#20242C] flex items-center justify-center shrink-0">
                <Info className="w-3 h-3 text-[#9BA2AF]" />
              </span>
            )}
            <div className="min-w-0">
              <div className="text-[12.5px] font-medium text-[#F2F4F8] leading-tight truncate">
                {toast.title}
              </div>
              {toast.message && (
                <div className="text-[11px] text-[#9BA2AF] leading-tight truncate mt-0.5">
                  {toast.message}
                </div>
              )}
            </div>
          </div>
          <button
            type="button"
            onClick={() => onDismiss(toast.id)}
            aria-label="Dismiss"
            className="text-[#636B78] hover:text-[#F2F4F8] p-0.5 shrink-0 transition-colors"
          >
            <X className="w-3.5 h-3.5" />
          </button>
        </div>
      ))}
    </div>
  );
};
