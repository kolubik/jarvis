import type { CoreState, JarvisSettings, QualityTier, VoiceInputMode } from '../../types/jarvis';

interface SettingsScreenProps {
  coreState: CoreState;
  settings: JarvisSettings;
  cycleRunning: boolean;
  onQualityTierChange: (tier: QualityTier) => void;
  onReducedMotionChange: (enabled: boolean) => void;
  onAudioReactivityChange: (val: number) => void;
  onVoiceModeChange: (mode: VoiceInputMode) => void;
  onPrivacyModeChange: (enabled: boolean) => void;
  onHighContrastChange: (enabled: boolean) => void;
  onToggleOffline: () => void;
  onTriggerError: () => void;
  onClearFault: () => void;
  onToggleCycle: () => void;
}

const QUALITY_TIERS: Array<{ id: QualityTier; label: string; note: string }> = [
  { id: 'AUTO', label: 'Auto Adaptive', note: 'Balances detail and frame pacing' },
  { id: 'ULTRA', label: 'Ultra', note: '144 particle shards · Full turbulence' },
  { id: 'HIGH', label: 'High', note: '112 particle shards · Standard damping' },
  { id: 'MEDIUM', label: 'Medium', note: '72 particle shards · Reduced fill' },
  { id: 'LOW', label: 'Low', note: '40 particle shards · Lightweight mode' },
];

export function SettingsScreen({
  coreState,
  settings,
  cycleRunning,
  onQualityTierChange,
  onReducedMotionChange,
  onAudioReactivityChange,
  onVoiceModeChange,
  onPrivacyModeChange,
  onHighContrastChange,
  onToggleOffline,
  onTriggerError,
  onClearFault,
  onToggleCycle,
}: SettingsScreenProps) {
  return (
    <div className="h-full overflow-y-auto p-4 md:p-6 space-y-5 max-w-4xl mx-auto">
      <div>
        <h1 className="text-xl font-semibold text-slate-100">System and Core Settings</h1>
        <p className="text-sm text-slate-400 mt-0.5">
          Controls real-time Three.js rendering, accessibility, and simulated state testing
        </p>
      </div>

      {/* 3D Quality & Motion */}
      <section className="rounded-xl bg-[#101620] border border-slate-800 p-4 space-y-4">
        <h2 className="text-xs font-mono text-cyan-300">Neural Core 3D Quality</h2>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
          {QUALITY_TIERS.map((tier) => {
            const active = settings.qualityTier === tier.id;
            return (
              <button
                key={tier.id}
                type="button"
                onClick={() => onQualityTierChange(tier.id)}
                className={`text-left px-3 py-2.5 rounded-lg border transition-colors ${
                  active
                    ? 'bg-cyan-500/15 border-cyan-500/60 text-cyan-200'
                    : 'bg-[#07090d] border-slate-800 text-slate-300 hover:border-slate-700'
                }`}
              >
                <div className="text-sm font-medium">{tier.label}</div>
                <div className="text-xs text-slate-400 mt-0.5">{tier.note}</div>
              </button>
            );
          })}
        </div>

        <div className="flex items-center justify-between gap-4 pt-2 border-t border-slate-800">
          <div>
            <div className="text-sm font-medium text-slate-100">Reduced Motion</div>
            <div className="text-xs text-slate-400">Damps orbital velocity and vertex turbulence</div>
          </div>
          <button
            type="button"
            role="switch"
            aria-checked={settings.reducedMotion}
            aria-label="Toggle Reduced Motion"
            onClick={() => onReducedMotionChange(!settings.reducedMotion)}
            className={`px-3 py-1.5 rounded-lg border text-xs font-medium ${
              settings.reducedMotion
                ? 'bg-cyan-500/20 border-cyan-500/60 text-cyan-200'
                : 'bg-[#07090d] border-slate-700 text-slate-400'
            }`}
          >
            {settings.reducedMotion ? 'On' : 'Off'}
          </button>
        </div>

        <div className="pt-2 border-t border-slate-800 space-y-1.5">
          <div className="flex items-center justify-between text-xs font-mono">
            <label htmlFor="audio-reactivity-slider" className="text-emerald-300">
              Audio Reactivity
            </label>
            <span className="text-slate-300 tabular-nums">
              {Math.round(settings.audioReactivity * 100)}%
            </span>
          </div>
          <input
            id="audio-reactivity-slider"
            type="range"
            min="0"
            max="1.5"
            step="0.05"
            value={settings.audioReactivity}
            onChange={(e) => onAudioReactivityChange(Number(e.target.value))}
            className="w-full accent-emerald-400"
          />
        </div>
      </section>

      {/* Voice, Privacy & High-Contrast */}
      <section className="rounded-xl bg-[#101620] border border-slate-800 p-4 space-y-4">
        <h2 className="text-xs font-mono text-emerald-300">Voice, Privacy and Contrast</h2>

        <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
          {(
            [
              { id: 'CONTINUOUS', label: 'Continuous (Simulated VAD)' },
              { id: 'PUSH_TO_TALK', label: 'Push-to-Talk' },
            ] as Array<{ id: VoiceInputMode; label: string }>
          ).map((m) => (
            <button
              key={m.id}
              type="button"
              onClick={() => onVoiceModeChange(m.id)}
              className={`px-3 py-2.5 rounded-lg border text-xs font-medium text-left transition-colors ${
                settings.voiceMode === m.id
                  ? 'bg-emerald-500/15 border-emerald-500/60 text-emerald-200'
                  : 'bg-[#07090d] border-slate-800 text-slate-300'
              }`}
            >
              {m.label}
            </button>
          ))}
        </div>

        <div className="flex items-center justify-between gap-4 pt-2 border-t border-slate-800">
          <div>
            <div className="text-sm font-medium text-slate-100">Privacy Mode</div>
            <div className="text-xs text-slate-400">Masks stored memory descriptions across cards</div>
          </div>
          <button
            type="button"
            role="switch"
            aria-checked={settings.privacyMode}
            aria-label="Toggle Privacy Mode"
            onClick={() => onPrivacyModeChange(!settings.privacyMode)}
            className={`px-3 py-1.5 rounded-lg border text-xs font-medium ${
              settings.privacyMode
                ? 'bg-amber-500/20 border-amber-500/60 text-amber-200'
                : 'bg-[#07090d] border-slate-700 text-slate-400'
            }`}
          >
            {settings.privacyMode ? 'On' : 'Off'}
          </button>
        </div>

        <div className="flex items-center justify-between gap-4 pt-2 border-t border-slate-800">
          <div>
            <div className="text-sm font-medium text-slate-100">High-Contrast HUD</div>
            <div className="text-xs text-slate-400">Increases border luminance across panels</div>
          </div>
          <button
            type="button"
            role="switch"
            aria-checked={settings.highContrastHud}
            aria-label="Toggle High-Contrast HUD"
            onClick={() => onHighContrastChange(!settings.highContrastHud)}
            className={`px-3 py-1.5 rounded-lg border text-xs font-medium ${
              settings.highContrastHud
                ? 'bg-sky-500/20 border-sky-400 text-sky-200'
                : 'bg-[#07090d] border-slate-700 text-slate-400'
            }`}
          >
            {settings.highContrastHud ? 'On' : 'Off'}
          </button>
        </div>
      </section>

      {/* Fault & State Simulation */}
      <section className="rounded-xl bg-[#101620] border border-slate-800 p-4 space-y-3">
        <h2 className="text-xs font-mono text-amber-300">Fault and State Simulation</h2>
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-2">
          <button
            type="button"
            onClick={onToggleOffline}
            className="px-3 py-2 rounded-lg border border-slate-700 bg-[#07090d] hover:bg-slate-800 text-xs font-medium text-slate-200"
          >
            {coreState === 'OFFLINE' ? 'Restore Online' : 'Simulate Offline'}
          </button>
          <button
            type="button"
            onClick={coreState === 'ERROR' ? onClearFault : onTriggerError}
            className="px-3 py-2 rounded-lg border border-red-500/60 bg-[#07090d] hover:bg-red-500/15 text-xs font-medium text-red-300"
          >
            {coreState === 'ERROR' ? 'Clear Fault' : 'Simulate Error'}
          </button>
          <button
            type="button"
            onClick={onToggleCycle}
            className="px-3 py-2 rounded-lg border border-cyan-500/60 bg-[#07090d] hover:bg-cyan-500/15 text-xs font-medium text-cyan-300"
          >
            {cycleRunning ? 'Stop 9-State Cycle' : 'Run 9-State Cycle'}
          </button>
        </div>
      </section>
    </div>
  );
}
