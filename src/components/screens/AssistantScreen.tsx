import { useEffect, useRef, useState } from 'react';
import { Mic, MicOff, Send } from 'lucide-react';
import type { AssistantMessage, CoreState } from '../../types/jarvis';
import { CORE_STATE_PROFILES } from '../../engine/coreStateProfiles';

interface AssistantScreenProps {
  coreState: CoreState;
  messages: AssistantMessage[];
  onSendPrompt: (text: string) => void;
  onVoiceTurn: () => void;
  onToggleMute: () => void;
}

export function AssistantScreen({
  coreState,
  messages,
  onSendPrompt,
  onVoiceTurn,
  onToggleMute,
}: AssistantScreenProps) {
  const [draft, setDraft] = useState('');
  const endRef = useRef<HTMLDivElement | null>(null);
  const profile = CORE_STATE_PROFILES[coreState];

  useEffect(() => {
    endRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages.length]);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const clean = draft.trim();
    if (!clean) {
      onVoiceTurn();
      return;
    }
    onSendPrompt(clean);
    setDraft('');
  };

  return (
    <div className="flex flex-col h-full w-full">
      {/* Transparent top region showing the compact 3D orb behind it */}
      <div className="h-44 shrink-0 flex items-start justify-between p-4 md:p-6 pointer-events-none">
        <div className="bg-[#0b0f16]/90 border border-slate-800 rounded-xl px-4 py-2.5 pointer-events-auto">
          <h1 className="text-base font-semibold text-slate-100">Assistant Stream</h1>
          <div className="text-xs text-slate-400 mt-0.5">
            <span>{profile.label}</span>
            <span aria-hidden="true"> · </span>
            <span>Simulated local voice and text loop</span>
          </div>
        </div>
      </div>

      {/* Conversation Sheet */}
      <div className="flex-1 min-h-0 flex flex-col bg-[#0b0f16] border-t border-slate-800 rounded-t-2xl">
        <div className="flex-1 overflow-y-auto p-4 md:p-6 space-y-3">
          {messages.map((msg) => {
            const isUser = msg.sender === 'USER';
            const isTool = msg.sender === 'SYSTEM_TOOL';
            return (
              <div
                key={msg.id}
                className={`flex flex-col ${isUser ? 'items-end' : 'items-start'}`}
              >
                <div
                  className={`max-w-xl rounded-xl border p-3.5 ${
                    isUser
                      ? 'bg-[#17202e] border-cyan-500/40'
                      : isTool
                        ? 'bg-[#151822] border-amber-500/40'
                        : 'bg-[#101620] border-slate-800'
                  }`}
                >
                  <div className="flex items-center justify-between gap-4 text-xs text-slate-400">
                    <span className={isUser ? 'text-cyan-300 font-medium' : isTool ? 'text-amber-300 font-medium' : 'text-emerald-300 font-medium'}>
                      {isUser ? 'Operator' : isTool ? msg.toolTag || 'System Tool' : 'J.A.R.V.I.S.'}
                    </span>
                    <span className="font-mono tabular-nums">
                      {msg.riskTier ? `${msg.riskTier} · ` : ''}
                      {msg.timestamp}
                    </span>
                  </div>
                  <p className="text-sm text-slate-100 mt-1.5 leading-relaxed">{msg.content}</p>
                </div>
              </div>
            );
          })}
          <div ref={endRef} />
        </div>

        {/* Quick Suggestions */}
        <div className="px-4 md:px-6 py-2 border-t border-slate-800/70 flex items-center gap-2 overflow-x-auto">
          {['Run diagnostics', 'Check memory vault', 'Toggle Wi-Fi hotspot'].map((suggestion) => (
            <button
              key={suggestion}
              type="button"
              onClick={() => onSendPrompt(suggestion)}
              className="px-3 py-1.5 rounded-lg bg-[#101620] border border-slate-800 hover:border-cyan-500/50 text-xs font-medium text-cyan-300 whitespace-nowrap shrink-0 transition-colors"
            >
              {suggestion}
            </button>
          ))}
        </div>

        {/* Input Form */}
        <form
          onSubmit={handleSubmit}
          className="p-4 md:px-6 border-t border-slate-800 flex items-center gap-2 bg-[#07090d]"
        >
          <button
            type="button"
            onClick={onToggleMute}
            aria-label={coreState === 'MUTED' ? 'Unmute microphone' : 'Mute microphone'}
            className={`p-2.5 rounded-lg border shrink-0 ${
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

          <label htmlFor="assistant-prompt-input" className="sr-only">
            Message JARVIS
          </label>
          <input
            id="assistant-prompt-input"
            type="text"
            value={draft}
            onChange={(e) => setDraft(e.target.value)}
            placeholder="Ask JARVIS (simulated local turn)..."
            className="flex-1 min-w-0 bg-[#101620] border border-slate-700 rounded-lg px-3.5 py-2.5 text-sm text-slate-100 placeholder:text-slate-500 focus:outline-none focus:border-cyan-400"
          />

          <button
            type="submit"
            aria-label="Send prompt"
            className="inline-flex items-center gap-2 px-4 py-2.5 rounded-lg bg-cyan-500 hover:bg-cyan-400 text-slate-950 text-sm font-semibold whitespace-nowrap shrink-0"
          >
            <Send className="w-4 h-4" aria-hidden="true" />
            <span className="hidden sm:inline">Send</span>
          </button>
        </form>
      </div>
    </div>
  );
}
