import { useState } from 'react';
import {
  Activity,
  ChevronDown,
  ChevronUp,
  MessageSquare,
  Mic,
  MicOff,
  Play,
  Square,
  Workflow,
} from 'lucide-react';
import type {
  AudioEnvelope,
  CoreState,
  JarvisScreen,
  SystemTelemetry,
} from '../../types/jarvis';
import { ALL_CORE_STATES, CORE_STATE_PROFILES } from '../../engine/coreStateProfiles';

interface HomeScreenProps {
  coreState: CoreState;
  audioEnvelope: AudioEnvelope;
  telemetry: SystemTelemetry;
  cycleRunning: boolean;
  highContrast: boolean;
  onSelectScreen: (screen: JarvisScreen) => void;
  onSelectState: (state: CoreState) => void;
  onToggleCycle: () => void;
  onVoiceTurn: () => void;
  onToggleMute: () => void;
  onSubmitQuickPrompt: (prompt: string) => void;
}

export function HomeScreen({
  coreState,
  audioEnvelope,
  telemetry,
  cycleRunning,
  highContrast,
  onSelectScreen,
  onSelectState,
  onToggleCycle,
  onVoiceTurn,
  onToggleMute,
  onSubmitQuickPrompt,
}: HomeScreenProps) {
  const [dockCollapsed, setDockCollapsed] = useState(false);
  const [promptOpen, setPromptOpen] = useState(false);
  const [promptDraft, setPromptDraft] = useState('');

  const profile = CORE_STATE_PROFILES[coreState];
  const borderClass = highContrast ? 'border-sky-400/55' : 'border-slate-800/90';

  return (
    <div className="relative flex flex-col justify-between h-full w-full pointer-events-none p-4 md:p-6">
      {/* Top Minimal HUD */}
      <div className="flex items-start justify-between gap-4">
        <div className="pointer-events-auto bg-[#0b0f16]/90 border border-slate-800/80 rounded-xl px-4 py-2.5">
          <div className="flex items-center gap-3 text-xs text-slate-400 font-mono tabular-nums">
            <span className="font-semibold text-slate-100">{profile.label}</span>
            <span aria-hidden="true">·</span>
            <span>RMS {Math.round(audioEnvelope.rms * 100)}%</span>
            <span aria-hidden="true" className="hidden sm:inline">·</span>
            <span className="hidden sm:inline text-slate-400">Drag 3D core to orbit</span>
          </div>
          <p className="text-xs text-slate-400 mt-0.5">{profile.subtitle}</p>
        </div>

        {/* Mobile shortcuts for Automation & Activity so all 7 screens are 1-tap away */}
        <div className="flex md:hidden items-center gap-2 pointer-events-auto">
          <button
            type="button"
            onClick={() => onSelectScreen('AUTOMATION')}
            aria-label="Open Automation"
            className={`p-2.5 rounded-lg bg-[#0b0f16]/95 border text-slate-300 hover:text-cyan-300 ${borderClass}`}
          >
            <Workflow className="w-4 h-4" aria-hidden="true" />
          </button>
          <button
            type="button"
            onClick={() => onSelectScreen('ACTIVITY')}
            aria-label="Open Activity"
            className={`p-2.5 rounded-lg bg-[#0b0f16]/95 border text-slate-300 hover:text-cyan-300 ${borderClass}`}
          >
            <Activity className="w-4 h-4" aria-hidden="true" />
          </button>
        </div>
      </div>

      {/* Center remains completely unobstructed for the Three.js Obsidian Gyro-Matrix */}

      {/* Collapsible Bottom Control Dock */}
      <div className="flex flex-col items-center w-full pointer-events-none">
        <button
          type="button"
          onClick={() => setDockCollapsed((v) => !v)}
          className={`pointer-events-auto mb-2 inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-[#0b0f16]/95 border text-xs font-medium text-slate-300 hover:text-white transition-colors whitespace-nowrap shrink-0 ${borderClass}`}
        >
          {dockCollapsed ? (
            <>
              <ChevronUp className="w-3.5 h-3.5" aria-hidden="true" />
              <span>Show Controls</span>
            </>
          ) : (
            <>
              <ChevronDown className="w-3.5 h-3.5" aria-hidden="true" />
              <span>Hide Controls</span>
            </>
          )}
        </button>

        {!dockCollapsed && (
          <div
            className={`pointer-events-auto w-full max-w-4xl rounded-xl bg-[#0b0f16]/95 border p-3.5 md:p-4 space-y-3 ${borderClass}`}
          >
            {/* Telemetry Summary Strip */}
            <div className="flex sm:grid sm:grid-cols-5 gap-2 text-xs overflow-x-auto pb-0.5">
              <div className="min-w-[116px] sm:min-w-0 shrink-0 bg-[#101620] border border-slate-800/80 rounded-lg px-2.5 py-1.5 sm:py-2">
                <div className="text-slate-400">System</div>
                <div className="text-slate-100 font-medium mt-0.5 truncate">{telemetry.systemHealth}</div>
              </div>
              <div className="min-w-[126px] sm:min-w-0 shrink-0 bg-[#101620] border border-slate-800/80 rounded-lg px-2.5 py-1.5 sm:py-2">
                <div className="text-slate-400">AI Link</div>
                <div className="text-cyan-300 font-medium mt-0.5 truncate">{telemetry.aiConnection}</div>
              </div>
              <div className="min-w-[132px] sm:min-w-0 shrink-0 bg-[#101620] border border-slate-800/80 rounded-lg px-2.5 py-1.5 sm:py-2">
                <div className="text-slate-400">Voice</div>
                <div className="text-emerald-300 font-medium mt-0.5 truncate">{telemetry.voiceStatus}</div>
              </div>
              <div className="min-w-[126px] sm:min-w-0 shrink-0 bg-[#101620] border border-slate-800/80 rounded-lg px-2.5 py-1.5 sm:py-2">
                <div className="text-slate-400">Memory</div>
                <div className="text-slate-100 font-medium mt-0.5 truncate tabular-nums">{telemetry.memoryStatus}</div>
              </div>
              <div className="min-w-[138px] sm:min-w-0 shrink-0 bg-[#101620] border border-slate-800/80 rounded-lg px-2.5 py-1.5 sm:py-2">
                <div className="text-slate-400">Security</div>
                <div className="text-amber-300 font-medium mt-0.5 truncate">{telemetry.securityStatus}</div>
              </div>
            </div>

            {/* 9-State Switcher + Auto Cycle */}
            <div className="flex items-center gap-1.5 overflow-x-auto pb-1">
              <button
                type="button"
                onClick={onToggleCycle}
                className={`inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-medium border transition-colors whitespace-nowrap shrink-0 ${
                  cycleRunning
                    ? 'bg-emerald-500/20 border-emerald-400 text-emerald-200'
                    : 'bg-[#101620] border-slate-700 text-emerald-300 hover:bg-slate-800'
                }`}
              >
                {cycleRunning ? (
                  <>
                    <Square className="w-3 h-3" aria-hidden="true" />
                    <span>Stop Cycle</span>
                  </>
                ) : (
                  <>
                    <Play className="w-3 h-3" aria-hidden="true" />
                    <span>Cycle 9 States</span>
                  </>
                )}
              </button>

              {ALL_CORE_STATES.map((state) => {
                const selected = state === coreState;
                const stProfile = CORE_STATE_PROFILES[state];
                return (
                  <button
                    key={state}
                    type="button"
                    onClick={() => onSelectState(state)}
                    aria-pressed={selected}
                    className={`px-2.5 py-1.5 rounded-lg text-xs font-mono border transition-colors whitespace-nowrap shrink-0 ${
                      selected
                        ? 'text-slate-950 font-semibold'
                        : 'bg-[#101620] border-slate-800 text-slate-300 hover:text-white hover:border-slate-700'
                    }`}
                    style={
                      selected
                        ? { backgroundColor: stProfile.accentHex, borderColor: stProfile.accentHex }
                        : undefined
                    }
                  >
                    {state}
                  </button>
                );
              })}
            </div>

            {/* Primary Actions */}
            {promptOpen ? (
              <form
                onSubmit={(e) => {
                  e.preventDefault();
                  if (!promptDraft.trim()) return;
                  onSubmitQuickPrompt(promptDraft.trim());
                  setPromptDraft('');
                  setPromptOpen(false);
                }}
                className="flex items-center gap-2"
              >
                <label htmlFor="home-quick-prompt" className="sr-only">
                  Simulated command prompt
                </label>
                <input
                  id="home-quick-prompt"
                  type="text"
                  value={promptDraft}
                  onChange={(e) => setPromptDraft(e.target.value)}
                  placeholder='Try "Run diagnostics" or "Toggle Wi-Fi hotspot"'
                  className="flex-1 min-w-0 bg-[#07090d] border border-slate-700 rounded-lg px-3 py-2 text-sm text-slate-100 placeholder:text-slate-500 focus:outline-none focus:border-cyan-400"
                />
                <button
                  type="submit"
                  className="px-4 py-2 rounded-lg bg-cyan-500 hover:bg-cyan-400 text-slate-950 text-sm font-semibold whitespace-nowrap shrink-0"
                >
                  Send
                </button>
                <button
                  type="button"
                  onClick={() => setPromptOpen(false)}
                  className="px-3 py-2 rounded-lg border border-slate-700 text-slate-300 hover:text-white text-sm whitespace-nowrap shrink-0"
                >
                  Cancel
                </button>
              </form>
            ) : (
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={onVoiceTurn}
                  className="flex-1 px-4 py-2.5 rounded-lg bg-cyan-500 hover:bg-cyan-400 text-slate-950 text-sm font-semibold transition-colors whitespace-nowrap"
                >
                  {coreState === 'MUTED' ? 'Unmute Core' : 'Simulate Voice Turn'}
                </button>
                <button
                  type="button"
                  onClick={onToggleMute}
                  aria-label={coreState === 'MUTED' ? 'Unmute microphone' : 'Mute microphone'}
                  className={`p-2.5 rounded-lg border transition-colors shrink-0 ${
                    coreState === 'MUTED'
                      ? 'bg-red-500/20 border-red-500/60 text-red-300'
                      : 'bg-[#101620] border-slate-700 text-slate-200 hover:bg-slate-800'
                  }`}
                >
                  {coreState === 'MUTED' ? (
                    <MicOff className="w-4 h-4" aria-hidden="true" />
                  ) : (
                    <Mic className="w-4 h-4" aria-hidden="true" />
                  )}
                </button>
                <button
                  type="button"
                  onClick={() => setPromptOpen(true)}
                  className="inline-flex items-center gap-2 px-4 py-2.5 rounded-lg border border-slate-700 bg-[#101620] hover:bg-slate-800 text-slate-200 text-sm font-medium transition-colors whitespace-nowrap shrink-0"
                >
                  <MessageSquare className="w-4 h-4" aria-hidden="true" />
                  <span>Prompt</span>
                </button>
              </div>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
