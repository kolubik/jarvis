import { ArrowRight, Shield, Zap } from 'lucide-react';
import type { AutomationRule } from '../../types/jarvis';

interface AutomationScreenProps {
  rules: AutomationRule[];
  selectedRuleId: string | null;
  onToggleRule: (id: string) => void;
  onSelectRule: (id: string | null) => void;
}

export function AutomationScreen({
  rules,
  selectedRuleId,
  onToggleRule,
  onSelectRule,
}: AutomationScreenProps) {
  const selectedRule = rules.find((r) => r.id === selectedRuleId) ?? null;

  return (
    <div className="h-full overflow-y-auto p-4 md:p-6 space-y-5 max-w-5xl mx-auto">
      <div>
        <h1 className="text-xl font-semibold text-slate-100">Automation Pipelines</h1>
        <p className="text-sm text-slate-400 mt-0.5">
          Visual trigger-action preview · Background device workers deferred to Phase 2
        </p>
      </div>

      <div className="space-y-3">
        {rules.map((rule) => (
          <div
            key={rule.id}
            className="rounded-xl bg-[#101620] border border-slate-800 p-4 space-y-3"
          >
            <div className="flex items-start justify-between gap-3">
              <button
                type="button"
                onClick={() => onSelectRule(selectedRuleId === rule.id ? null : rule.id)}
                className="text-left min-w-0 flex-1"
              >
                <div className="text-xs font-mono text-cyan-300">
                  <span>{rule.scheduleLabel}</span>
                  <span aria-hidden="true"> · </span>
                  <span className={rule.enabled ? 'text-emerald-300' : 'text-slate-400'}>
                    {rule.enabled ? 'Enabled' : 'Paused'}
                  </span>
                </div>
                <h2 className="text-base font-semibold text-slate-100 mt-1">{rule.name}</h2>
              </button>

              <button
                type="button"
                role="switch"
                aria-checked={rule.enabled}
                aria-label={`Toggle ${rule.name}`}
                onClick={() => onToggleRule(rule.id)}
                className={`px-3 py-1.5 rounded-lg border text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                  rule.enabled
                    ? 'bg-emerald-500/20 border-emerald-500/60 text-emerald-300'
                    : 'bg-[#07090d] border-slate-700 text-slate-400'
                }`}
              >
                {rule.enabled ? 'Active' : 'Paused'}
              </button>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-[1fr_auto_1fr] items-center gap-2">
              <div className="rounded-lg bg-[#07090d] border border-slate-800 p-3">
                <div className="flex items-center gap-1.5 text-xs font-mono text-cyan-300">
                  <Zap className="w-3.5 h-3.5" aria-hidden="true" />
                  <span>Trigger</span>
                </div>
                <p className="text-xs text-slate-300 mt-1">{rule.triggerSummary}</p>
              </div>

              <div className="hidden md:flex justify-center text-slate-500">
                <ArrowRight className="w-4 h-4" aria-hidden="true" />
              </div>

              <div className="rounded-lg bg-[#07090d] border border-slate-800 p-3">
                <div className="text-xs font-mono text-emerald-300">Action</div>
                <p className="text-xs text-slate-300 mt-1">{rule.actionSummary}</p>
              </div>
            </div>

            {rule.requiresConfirmation && (
              <div className="flex items-center gap-1.5 text-xs text-amber-300">
                <Shield className="w-3.5 h-3.5" aria-hidden="true" />
                <span>Requires operator confirmation before action executes</span>
              </div>
            )}
          </div>
        ))}
      </div>

      {selectedRule && (
        <div className="rounded-xl bg-[#101620] border border-cyan-500/40 p-4 space-y-2">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-100">
              Pipeline Preview: {selectedRule.name}
            </h3>
            <button
              type="button"
              onClick={() => onSelectRule(null)}
              className="text-xs text-slate-400 hover:text-white"
            >
              Close
            </button>
          </div>
          <p className="text-xs text-slate-300">
            Trigger evaluates <span className="text-cyan-300">{selectedRule.triggerSummary}</span> and dispatches{' '}
            <span className="text-emerald-300">{selectedRule.actionSummary}</span> in dry-run preview mode.
          </p>
        </div>
      )}
    </div>
  );
}
