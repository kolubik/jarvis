import { useState } from 'react';
import type { ActivityEvent, ActivityKind } from '../../types/jarvis';

interface ActivityScreenProps {
  events: ActivityEvent[];
  filter: ActivityKind | null;
  onSelectFilter: (kind: ActivityKind | null) => void;
}

const FILTERS: Array<{ id: ActivityKind | null; label: string }> = [
  { id: null, label: 'All' },
  { id: 'VOICE', label: 'Voice' },
  { id: 'TOOL', label: 'Tool' },
  { id: 'SECURITY', label: 'Security' },
  { id: 'SYSTEM', label: 'System' },
];

export function ActivityScreen({ events, filter, onSelectFilter }: ActivityScreenProps) {
  const [expandedId, setExpandedId] = useState<string | null>(null);
  const visible = filter ? events.filter((e) => e.kind === filter) : events;

  return (
    <div className="h-full overflow-y-auto p-4 md:p-6 space-y-5 max-w-5xl mx-auto">
      <div>
        <h1 className="text-xl font-semibold text-slate-100">Audit and Activity Log</h1>
        <p className="text-sm text-slate-400 mt-0.5">
          Chronological trace of simulated voice turns, tools, and policy decisions
        </p>
      </div>

      <div className="flex items-center gap-1.5 overflow-x-auto">
        {FILTERS.map((f) => {
          const active = filter === f.id;
          return (
            <button
              key={f.label}
              type="button"
              onClick={() => onSelectFilter(f.id)}
              className={`px-3 py-1.5 rounded-lg text-xs font-medium border transition-colors whitespace-nowrap shrink-0 ${
                active
                  ? 'bg-cyan-500/20 border-cyan-500/50 text-cyan-300'
                  : 'bg-[#101620] border-slate-800 text-slate-400 hover:text-slate-200'
              }`}
            >
              {f.label}
            </button>
          );
        })}
      </div>

      {visible.length === 0 ? (
        <div className="rounded-xl bg-[#101620] border border-slate-800 p-8 text-center space-y-3">
          <p className="text-sm font-medium text-slate-200">No Events in Selected Filter</p>
          <button
            type="button"
            onClick={() => onSelectFilter(null)}
            className="px-3.5 py-2 rounded-lg border border-slate-700 text-xs font-medium text-slate-300"
          >
            Show All Events
          </button>
        </div>
      ) : (
        <div className="space-y-2.5 pb-6">
          {visible.map((evt) => {
            const expanded = expandedId === evt.id;
            const kindClass =
              evt.kind === 'SECURITY'
                ? 'text-amber-300'
                : evt.kind === 'TOOL'
                  ? 'text-emerald-300'
                  : evt.kind === 'VOICE'
                    ? 'text-cyan-300'
                    : 'text-indigo-300';

            return (
              <div
                key={evt.id}
                className="rounded-xl bg-[#101620] border border-slate-800 p-4"
              >
                <button
                  type="button"
                  onClick={() => setExpandedId(expanded ? null : evt.id)}
                  aria-expanded={expanded}
                  className="w-full text-left"
                >
                  <div className="flex items-center justify-between gap-2 text-xs font-mono">
                    <span className={kindClass}>
                      {evt.kind}
                      <span aria-hidden="true"> · </span>
                      <span className="text-slate-400 tabular-nums">{evt.timestamp}</span>
                    </span>
                    {evt.riskTier && <span className="text-amber-300">{evt.riskTier}</span>}
                  </div>
                  <h2 className="text-sm font-semibold text-slate-100 mt-1">{evt.title}</h2>
                  <p className="text-xs text-slate-400 mt-0.5">{evt.summary}</p>
                </button>

                {expanded && (
                  <pre className="mt-3 rounded-lg bg-[#07090d] border border-slate-800 p-3 text-xs font-mono text-cyan-300 overflow-x-auto">
                    {evt.payloadPreview}
                  </pre>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
