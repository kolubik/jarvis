import type { AndroidToolCapability, ToolCategory } from '../../types/jarvis';
import { isRiskGateRequired } from '../../engine/coreStateProfiles';

interface ToolsScreenProps {
  tools: AndroidToolCapability[];
  onSimulateTool: (toolId: string) => void;
}

const CATEGORY_LABELS: Record<ToolCategory, string> = {
  TELEMETRY: 'Device Telemetry',
  SYSTEM_INTENTS: 'System Intents',
  COMMUNICATIONS: 'Communications',
  SENSORS_MEDIA: 'Sensors and Media',
};

export function ToolsScreen({ tools, onSimulateTool }: ToolsScreenProps) {
  const categories = Object.keys(CATEGORY_LABELS) as ToolCategory[];

  return (
    <div className="h-full overflow-y-auto p-4 md:p-6 space-y-6 max-w-5xl mx-auto">
      <div>
        <h1 className="text-xl font-semibold text-slate-100">Capabilities and Policy Tiers</h1>
        <p className="text-sm text-slate-400 mt-0.5">
          T0 and T1 run in simulated local sandbox · T2 and T3 require operator confirmation
        </p>
      </div>

      {categories.map((cat) => {
        const list = tools.filter((t) => t.category === cat);
        if (list.length === 0) return null;
        return (
          <section key={cat} className="space-y-3">
            <h2 className="text-xs font-mono text-cyan-300 tracking-wide">
              {CATEGORY_LABELS[cat]}
            </h2>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-3">
              {list.map((tool) => {
                const gateRequired = isRiskGateRequired(tool.riskTier);
                const tierColorClass =
                  tool.riskTier === 'T3'
                    ? 'text-red-300'
                    : tool.riskTier === 'T2'
                      ? 'text-amber-300'
                      : tool.riskTier === 'T1'
                        ? 'text-cyan-300'
                        : 'text-emerald-300';

                return (
                  <div
                    key={tool.id}
                    className="rounded-xl bg-[#101620] border border-slate-800 p-4 flex flex-col justify-between gap-3"
                  >
                    <div>
                      <div className="flex items-center justify-between gap-2 text-xs font-mono">
                        <span className={tierColorClass}>
                          {tool.riskTier}
                          <span aria-hidden="true"> · </span>
                          {gateRequired ? 'Gate Required' : 'Sandbox Safe'}
                        </span>
                        <span className={tool.permissionGranted ? 'text-emerald-400' : 'text-amber-300'}>
                          {tool.permissionGranted ? 'Permission Ready' : 'Requires Prompt'}
                        </span>
                      </div>

                      <h3 className="text-sm font-semibold text-slate-100 mt-2">{tool.name}</h3>
                      <p className="text-xs text-slate-400 mt-1 leading-relaxed">{tool.description}</p>
                    </div>

                    <div className="flex items-center justify-between gap-3 pt-2 border-t border-slate-800/80">
                      <span className="text-[11px] font-mono text-slate-500 truncate">{tool.apiNote}</span>
                      <button
                        type="button"
                        onClick={() => onSimulateTool(tool.id)}
                        className={`px-3 py-1.5 rounded-lg border text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                          gateRequired
                            ? 'border-amber-500/60 text-amber-300 hover:bg-amber-500/15'
                            : 'border-cyan-500/50 text-cyan-300 hover:bg-cyan-500/15'
                        }`}
                      >
                        {gateRequired ? 'Test Gate' : 'Simulate'}
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          </section>
        );
      })}
    </div>
  );
}
