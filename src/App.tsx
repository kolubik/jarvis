import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type {
  ActivityEvent,
  ActivityKind,
  AndroidToolCapability,
  AssistantMessage,
  AudioEnvelope,
  AutomationRule,
  ConfirmationPrompt,
  ContentLoadState,
  CoreState,
  JarvisScreen,
  JarvisSettings,
  MemoryCategory,
  MemoryEntry,
  SystemTelemetry,
} from './types/jarvis';
import {
  ALL_CORE_STATES,
  isRiskGateRequired,
  sampleSimulatedAudioEnvelope,
} from './engine/coreStateProfiles';
import {
  INITIAL_ACTIVITY,
  INITIAL_MEMORIES,
  INITIAL_MESSAGES,
  INITIAL_RULES,
  INITIAL_TOOLS,
} from './engine/seedData';
import { NeuralCoreCanvas, type ViewportMode } from './three/NeuralCoreCanvas';
import { DesktopSidebar, MobileBottomNav } from './components/NavigationChrome';
import { ConfirmationModal } from './components/ConfirmationModal';
import { HomeScreen } from './components/screens/HomeScreen';
import { AssistantScreen } from './components/screens/AssistantScreen';
import { MemoryScreen } from './components/screens/MemoryScreen';
import { ToolsScreen } from './components/screens/ToolsScreen';
import { AutomationScreen } from './components/screens/AutomationScreen';
import { ActivityScreen } from './components/screens/ActivityScreen';
import { SettingsScreen } from './components/screens/SettingsScreen';

export default function App() {
  const [currentScreen, setCurrentScreen] = useState<JarvisScreen>('HOME');
  const [coreState, setCoreState] = useState<CoreState>('IDLE');
  const [audioEnvelope, setAudioEnvelope] = useState<AudioEnvelope>({
    rms: 0,
    lowBand: 0,
    midBand: 0,
    highBand: 0,
    source: 'NONE',
  });
  const [settings, setSettings] = useState<JarvisSettings>(() => {
    const prefersReduced =
      typeof window !== 'undefined' &&
      window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    return {
      qualityTier: 'AUTO',
      reducedMotion: Boolean(prefersReduced),
      audioReactivity: 1.0,
      voiceMode: 'CONTINUOUS',
      privacyMode: false,
      highContrastHud: false,
    };
  });

  const [messages, setMessages] = useState<AssistantMessage[]>(INITIAL_MESSAGES);
  const [memories, setMemories] = useState<MemoryEntry[]>(INITIAL_MEMORIES);
  const [memoryCategory, setMemoryCategory] = useState<MemoryCategory>('ALL');
  const [memorySearch, setMemorySearch] = useState('');
  const [memoryLoadState, setMemoryLoadState] = useState<ContentLoadState>('READY');
  const [tools] = useState<AndroidToolCapability[]>(INITIAL_TOOLS);
  const [rules, setRules] = useState<AutomationRule[]>(INITIAL_RULES);
  const [selectedRuleId, setSelectedRuleId] = useState<string | null>(null);
  const [activityEvents, setActivityEvents] = useState<ActivityEvent[]>(INITIAL_ACTIVITY);
  const [activityFilter, setActivityFilter] = useState<ActivityKind | null>(null);
  const [activeConfirmation, setActiveConfirmation] = useState<ConfirmationPrompt | null>(null);
  const [cycleRunning, setCycleRunning] = useState(false);

  const idSeqRef = useRef(100);
  const turnTimersRef = useRef<number[]>([]);
  const cycleIntervalRef = useRef<number | null>(null);

  const clearScheduledTurns = useCallback(() => {
    turnTimersRef.current.forEach((t) => window.clearTimeout(t));
    turnTimersRef.current = [];
  }, []);

  const stopCycle = useCallback(() => {
    if (cycleIntervalRef.current !== null) {
      window.clearInterval(cycleIntervalRef.current);
      cycleIntervalRef.current = null;
    }
    setCycleRunning(false);
  }, []);

  useEffect(() => {
    return () => {
      clearScheduledTurns();
      stopCycle();
    };
  }, [clearScheduledTurns, stopCycle]);

  // Simulated audio envelope loop (capped at 12Hz React updates when active)
  useEffect(() => {
    const isActiveAudio =
      coreState === 'LISTENING' ||
      coreState === 'SPEAKING' ||
      coreState === 'THINKING' ||
      coreState === 'EXECUTING';

    if (!isActiveAudio) {
      setAudioEnvelope({ rms: 0, lowBand: 0, midBand: 0, highBand: 0, source: 'NONE' });
      return;
    }

    let elapsed = 0;
    const id = window.setInterval(() => {
      elapsed += 0.085;
      setAudioEnvelope(sampleSimulatedAudioEnvelope(coreState, elapsed, settings.audioReactivity));
    }, 85);

    return () => window.clearInterval(id);
  }, [coreState, settings.audioReactivity]);

  const appendActivity = useCallback(
    (
      title: string,
      summary: string,
      kind: ActivityKind,
      payloadPreview: string,
      riskTier?: ActivityEvent['riskTier'],
    ) => {
      idSeqRef.current += 1;
      const evt: ActivityEvent = {
        id: `evt-${idSeqRef.current}`,
        title,
        summary,
        kind,
        timestamp: 'Just now',
        riskTier,
        payloadPreview,
      };
      setActivityEvents((prev) => [evt, ...prev.slice(0, 49)]);
    },
    [],
  );

  const appendMessage = useCallback(
    (
      sender: AssistantMessage['sender'],
      content: string,
      toolTag?: string,
      riskTier?: AssistantMessage['riskTier'],
    ) => {
      idSeqRef.current += 1;
      setMessages((prev) => [
        ...prev,
        {
          id: `msg-${idSeqRef.current}`,
          sender,
          content,
          timestamp: 'Now',
          toolTag,
          riskTier,
        },
      ]);
    },
    [],
  );

  const selectCoreState = useCallback(
    (next: CoreState) => {
      stopCycle();
      clearScheduledTurns();
      setCoreState(next);
      appendActivity(
        `Core state set to ${next}`,
        'Manual state inspection in Web Preview',
        'SYSTEM',
        `{"coreState":"${next}","simulated":true}`,
      );
    },
    [appendActivity, clearScheduledTurns, stopCycle],
  );

  const toggleCycle = useCallback(() => {
    if (cycleRunning) {
      stopCycle();
      setCoreState('IDLE');
      return;
    }
    clearScheduledTurns();
    setCycleRunning(true);
    let idx = 1;
    const sequence: CoreState[] = [
      'LISTENING',
      'THINKING',
      'SPEAKING',
      'EXECUTING',
      'CONFIRMATION',
      'MUTED',
      'OFFLINE',
      'ERROR',
      'IDLE',
    ];
    setCoreState(sequence[0]);
    cycleIntervalRef.current = window.setInterval(() => {
      if (idx >= sequence.length) {
        stopCycle();
        return;
      }
      setCoreState(sequence[idx]);
      idx += 1;
    }, 1600);
  }, [clearScheduledTurns, cycleRunning, stopCycle]);

  const submitPrompt = useCallback(
    (rawText: string) => {
      const text = rawText.trim();
      if (!text) return;

      stopCycle();
      clearScheduledTurns();
      appendMessage('USER', text);
      appendActivity(
        'Simulated prompt submitted',
        text,
        'VOICE',
        `{"prompt":${JSON.stringify(text.slice(0, 64))},"simulated":true}`,
      );

      if (coreState === 'OFFLINE') {
        appendMessage(
          'JARVIS',
          'Simulated offline mode active. Disable offline simulation in Settings to run simulated multi-step responses.',
        );
        return;
      }

      const needsGate = /(hotspot|wifi|wi-fi|bluetooth|sms|call|reboot|confirm)/i.test(text);
      setCoreState('LISTENING');

      const t1 = window.setTimeout(() => setCoreState('THINKING'), 650);
      const t2 = window.setTimeout(() => {
        if (needsGate) {
          idSeqRef.current += 1;
          setActiveConfirmation({
            challengeId: `chal-${idSeqRef.current}`,
            actionTitle: 'Confirm Connectivity Action',
            summary: `Prompt "${text}" requests a Tier T2 system change. Approve simulated execution?`,
            target: 'Settings.Panel.ACTION_INTERNET_CONNECTIVITY',
            riskTier: 'T2',
            digestPreview: `sim_digest:${idSeqRef.current}`,
          });
          setCoreState('CONFIRMATION');
          appendMessage(
            'SYSTEM_TOOL',
            'Tier T2 confirmation gate triggered before execution.',
            'Policy Gate',
            'T2',
          );
          return;
        }

        setCoreState('EXECUTING');
        const t3 = window.setTimeout(() => {
          setCoreState('SPEAKING');
          const reply = /diagnostic|telemetry/i.test(text)
            ? 'Simulated diagnostics nominal. Three.js Gyro-Matrix active and T0-T3 policy gates armed.'
            : /memory/i.test(text)
              ? `Local preview vault holds ${memories.length} simulated entries. Privacy Shield is ${
                  settings.privacyMode ? 'enabled' : 'off'
                }.`
              : `Acknowledged in simulated local mode: "${text}". No external AI endpoint is connected in Web Preview.`;
          appendMessage('JARVIS', reply, 'Simulated Turn', 'T0');
          const t4 = window.setTimeout(() => setCoreState('IDLE'), 1400);
          turnTimersRef.current.push(t4);
        }, 600);
        turnTimersRef.current.push(t3);
      }, 1450);

      turnTimersRef.current.push(t1, t2);
    },
    [appendActivity, appendMessage, clearScheduledTurns, coreState, memories.length, settings.privacyMode, stopCycle],
  );

  const handleVoiceTurn = useCallback(() => {
    if (coreState === 'MUTED') {
      selectCoreState('IDLE');
      return;
    }
    submitPrompt('Run diagnostics on core state and active telemetry.');
  }, [coreState, selectCoreState, submitPrompt]);

  const handleToggleMute = useCallback(() => {
    selectCoreState(coreState === 'MUTED' ? 'IDLE' : 'MUTED');
  }, [coreState, selectCoreState]);

  const handleSimulateTool = useCallback(
    (toolId: string) => {
      const tool = tools.find((t) => t.id === toolId);
      if (!tool) return;
      stopCycle();
      clearScheduledTurns();

      if (isRiskGateRequired(tool.riskTier)) {
        idSeqRef.current += 1;
        setActiveConfirmation({
          challengeId: `tool-${idSeqRef.current}`,
          toolId: tool.id,
          actionTitle: `Authorize ${tool.name}`,
          summary: `${tool.description} (${tool.apiNote}).`,
          target: tool.apiNote,
          riskTier: tool.riskTier,
          digestPreview: `tool=${tool.id};tier=${tool.riskTier};simulated=true`,
        });
        setCoreState('CONFIRMATION');
        appendActivity(
          `Confirmation required: ${tool.name}`,
          `Paused at ${tool.riskTier} policy gate`,
          'SECURITY',
          `{"toolId":"${tool.id}","tier":"${tool.riskTier}","status":"PENDING"}`,
          tool.riskTier,
        );
      } else {
        setCoreState('EXECUTING');
        appendActivity(
          `Simulated tool: ${tool.name}`,
          'Executed in local preview sandbox',
          'TOOL',
          `{"toolId":"${tool.id}","tier":"${tool.riskTier}","result":"SIMULATED_OK"}`,
          tool.riskTier,
        );
        appendMessage(
          'SYSTEM_TOOL',
          `[${tool.riskTier}] ${tool.name} completed in simulated sandbox.`,
          tool.name,
          tool.riskTier,
        );
        const t = window.setTimeout(() => setCoreState('IDLE'), 1100);
        turnTimersRef.current.push(t);
      }
    },
    [appendActivity, appendMessage, clearScheduledTurns, stopCycle, tools],
  );

  const handleApproveConfirmation = useCallback(() => {
    if (!activeConfirmation) return;
    const confirmed = activeConfirmation;
    setActiveConfirmation(null);
    appendActivity(
      `Approved: ${confirmed.actionTitle}`,
      `Operator approved ${confirmed.riskTier} simulated challenge`,
      'SECURITY',
      `{"challengeId":"${confirmed.challengeId}","decision":"APPROVED"}`,
      confirmed.riskTier,
    );
    setCoreState('EXECUTING');
    const t1 = window.setTimeout(() => {
      setCoreState('SPEAKING');
      appendMessage(
        'JARVIS',
        `${confirmed.actionTitle} verified and executed in simulated dry-run mode.`,
        `Confirmed ${confirmed.riskTier}`,
        confirmed.riskTier,
      );
      const t2 = window.setTimeout(() => setCoreState('IDLE'), 1200);
      turnTimersRef.current.push(t2);
    }, 900);
    turnTimersRef.current.push(t1);
  }, [activeConfirmation, appendActivity, appendMessage]);

  const handleRejectConfirmation = useCallback(() => {
    if (!activeConfirmation) return;
    const denied = activeConfirmation;
    setActiveConfirmation(null);
    appendActivity(
      `Denied: ${denied.actionTitle}`,
      `Operator cancelled ${denied.riskTier} challenge`,
      'SECURITY',
      `{"challengeId":"${denied.challengeId}","decision":"DENIED"}`,
      denied.riskTier,
    );
    appendMessage('SYSTEM_TOOL', `${denied.actionTitle} cancelled by operator.`, 'Policy Denied', denied.riskTier);
    setCoreState('IDLE');
  }, [activeConfirmation, appendActivity, appendMessage]);

  const telemetry: SystemTelemetry = useMemo(
    () => ({
      systemHealth: coreState === 'ERROR' ? 'Fault Guarded' : coreState === 'OFFLINE' ? 'Degraded Link' : 'Nominal',
      aiConnection:
        coreState === 'OFFLINE'
          ? 'Offline (Sim)'
          : coreState === 'ERROR'
            ? 'Fault (Sim)'
            : 'Simulated Local',
      voiceStatus:
        coreState === 'MUTED'
          ? 'Muted'
          : coreState === 'LISTENING'
            ? 'Listening (Sim)'
            : coreState === 'SPEAKING'
              ? 'Speaking (Sim)'
              : settings.voiceMode === 'CONTINUOUS'
                ? 'Continuous (Sim)'
                : 'Push-to-Talk',
      memoryStatus: settings.privacyMode
        ? `Shielded (${memories.length})`
        : `Ready (${memories.length} items)`,
      securityStatus: coreState === 'CONFIRMATION' ? 'Gate Hold Active' : 'Policy T0-T3 Armed',
    }),
    [coreState, memories.length, settings.privacyMode, settings.voiceMode],
  );

  const viewportMode: ViewportMode =
    currentScreen === 'HOME' ? 'HERO' : currentScreen === 'ASSISTANT' ? 'COMPACT_ORB' : 'PAUSED';

  return (
    <div
      data-core-state={coreState}
      data-screen={currentScreen}
      className="flex flex-col md:flex-row h-screen w-screen overflow-hidden bg-[#07090d] text-slate-100"
    >
      <DesktopSidebar
        currentScreen={currentScreen}
        onSelect={setCurrentScreen}
        highContrast={settings.highContrastHud}
      />

      <main className="relative flex-1 min-w-0 min-h-0 overflow-hidden bg-[#07090d]">
        {/* Persistent Three.js Canvas Layer (never unmounted on screen switches) */}
        <div
          aria-hidden={viewportMode === 'PAUSED'}
          className={
            viewportMode === 'HERO'
              ? 'absolute inset-0 z-0'
              : viewportMode === 'COMPACT_ORB'
                ? 'absolute top-0 left-0 right-0 h-48 z-0'
                : 'absolute w-px h-px opacity-0 pointer-events-none overflow-hidden'
          }
        >
          <NeuralCoreCanvas
            coreState={coreState}
            audioEnvelope={audioEnvelope}
            audioReactivity={settings.audioReactivity}
            reducedMotion={settings.reducedMotion}
            qualityTier={settings.qualityTier}
            viewportMode={viewportMode}
          />
        </div>

        {/* Active Screen UI */}
        <div className="relative z-10 h-full w-full pointer-events-auto">
          {currentScreen === 'HOME' && (
            <HomeScreen
              coreState={coreState}
              audioEnvelope={audioEnvelope}
              telemetry={telemetry}
              cycleRunning={cycleRunning}
              highContrast={settings.highContrastHud}
              onSelectScreen={setCurrentScreen}
              onSelectState={selectCoreState}
              onToggleCycle={toggleCycle}
              onVoiceTurn={handleVoiceTurn}
              onToggleMute={handleToggleMute}
              onSubmitQuickPrompt={submitPrompt}
            />
          )}

          {currentScreen === 'ASSISTANT' && (
            <AssistantScreen
              coreState={coreState}
              messages={messages}
              onSendPrompt={submitPrompt}
              onVoiceTurn={handleVoiceTurn}
              onToggleMute={handleToggleMute}
            />
          )}

          {currentScreen === 'MEMORY' && (
            <MemoryScreen
              entries={memories}
              categoryFilter={memoryCategory}
              searchQuery={memorySearch}
              loadState={memoryLoadState}
              privacyMode={settings.privacyMode}
              onCategoryChange={setMemoryCategory}
              onSearchChange={setMemorySearch}
              onLoadStateChange={setMemoryLoadState}
              onAddEntry={(title, detail, category) => {
                idSeqRef.current += 1;
                setMemories((prev) => [
                  {
                    id: `mem-${idSeqRef.current}`,
                    title,
                    detail,
                    category,
                    updatedAt: 'Just now',
                  },
                  ...prev,
                ]);
                setMemoryLoadState('READY');
                appendActivity(
                  `Memory stored: ${title}`,
                  `Category ${category} (simulated local vault)`,
                  'SYSTEM',
                  `{"category":"${category}"}`,
                );
              }}
              onDeleteEntry={(id) => setMemories((prev) => prev.filter((m) => m.id !== id))}
              onTogglePrivacy={() =>
                setSettings((s) => ({ ...s, privacyMode: !s.privacyMode }))
              }
            />
          )}

          {currentScreen === 'TOOLS' && (
            <ToolsScreen tools={tools} onSimulateTool={handleSimulateTool} />
          )}

          {currentScreen === 'AUTOMATION' && (
            <AutomationScreen
              rules={rules}
              selectedRuleId={selectedRuleId}
              onToggleRule={(id) =>
                setRules((prev) =>
                  prev.map((r) => (r.id === id ? { ...r, enabled: !r.enabled } : r)),
                )
              }
              onSelectRule={setSelectedRuleId}
            />
          )}

          {currentScreen === 'ACTIVITY' && (
            <ActivityScreen
              events={activityEvents}
              filter={activityFilter}
              onSelectFilter={setActivityFilter}
            />
          )}

          {currentScreen === 'SETTINGS' && (
            <SettingsScreen
              coreState={coreState}
              settings={settings}
              cycleRunning={cycleRunning}
              onQualityTierChange={(qualityTier) => setSettings((s) => ({ ...s, qualityTier }))}
              onReducedMotionChange={(reducedMotion) =>
                setSettings((s) => ({ ...s, reducedMotion }))
              }
              onAudioReactivityChange={(audioReactivity) =>
                setSettings((s) => ({ ...s, audioReactivity }))
              }
              onVoiceModeChange={(voiceMode) => setSettings((s) => ({ ...s, voiceMode }))}
              onPrivacyModeChange={(privacyMode) => setSettings((s) => ({ ...s, privacyMode }))}
              onHighContrastChange={(highContrastHud) =>
                setSettings((s) => ({ ...s, highContrastHud }))
              }
              onToggleOffline={() =>
                selectCoreState(coreState === 'OFFLINE' ? 'IDLE' : 'OFFLINE')
              }
              onTriggerError={() => selectCoreState('ERROR')}
              onClearFault={() => selectCoreState('IDLE')}
              onToggleCycle={toggleCycle}
            />
          )}
        </div>
      </main>

      <MobileBottomNav
        currentScreen={currentScreen}
        onSelect={setCurrentScreen}
        highContrast={settings.highContrastHud}
      />

      {activeConfirmation && (
        <ConfirmationModal
          prompt={activeConfirmation}
          onApprove={handleApproveConfirmation}
          onReject={handleRejectConfirmation}
        />
      )}
    </div>
  );
}
