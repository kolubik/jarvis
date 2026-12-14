import { ShieldAlert } from 'lucide-react';
import type { ConfirmationPrompt } from '../types/jarvis';

interface ConfirmationModalProps {
  prompt: ConfirmationPrompt;
  onApprove: () => void;
  onReject: () => void;
}

export function ConfirmationModal({ prompt, onApprove, onReject }: ConfirmationModalProps) {
  const isCritical = prompt.riskTier === 'T3';

  return (
    <div
      role="dialog"
      aria-modal="true"
      aria-labelledby="confirm-dialog-title"
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/75 p-4"
    >
      <div
        className={`w-full max-w-md rounded-xl bg-[#101620] border p-5 shadow-2xl ${
          isCritical ? 'border-red-500/60' : 'border-amber-500/60'
        }`}
      >
        <div className="flex items-start gap-3">
          <div
            className={`p-2 rounded-lg shrink-0 ${
              isCritical ? 'bg-red-500/15 text-red-400' : 'bg-amber-500/15 text-amber-400'
            }`}
          >
            <ShieldAlert className="w-5 h-5" aria-hidden="true" />
          </div>
          <div className="min-w-0 flex-1">
            <div className="text-xs font-mono text-amber-400">
              <span>{prompt.riskTier}</span>
              <span aria-hidden="true"> · </span>
              <span>Confirmation Required</span>
            </div>
            <h2 id="confirm-dialog-title" className="text-lg font-semibold text-slate-100 mt-1">
              {prompt.actionTitle}
            </h2>
          </div>
        </div>

        <p className="text-sm text-slate-300 mt-3 leading-relaxed">{prompt.summary}</p>

        <div className="mt-4 rounded-lg bg-[#07090d] border border-slate-800 p-3 text-xs font-mono space-y-1.5 overflow-x-auto">
          <div className="text-slate-300 whitespace-nowrap">Target: {prompt.target}</div>
          <div className="text-slate-400 whitespace-nowrap">Digest: {prompt.digestPreview}</div>
          <div className="text-emerald-400">Simulated gate · No device action executed</div>
        </div>

        <div className="mt-5 flex items-center justify-end gap-3">
          <button
            type="button"
            onClick={onReject}
            className="px-4 py-2 rounded-lg text-sm font-medium text-slate-300 hover:text-white hover:bg-slate-800 transition-colors whitespace-nowrap shrink-0"
          >
            Deny
          </button>
          <button
            type="button"
            onClick={onApprove}
            className={`px-4 py-2 rounded-lg text-sm font-semibold text-slate-950 transition-colors whitespace-nowrap shrink-0 ${
              isCritical ? 'bg-red-400 hover:bg-red-300' : 'bg-amber-400 hover:bg-amber-300'
            }`}
          >
            Approve (Simulated)
          </button>
        </div>
      </div>
    </div>
  );
}
