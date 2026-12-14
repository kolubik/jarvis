import type {
  ActivityEvent,
  AndroidToolCapability,
  AssistantMessage,
  AutomationRule,
  MemoryEntry,
} from '../types/jarvis';

export const INITIAL_MESSAGES: AssistantMessage[] = [
  {
    id: 'msg-1',
    sender: 'JARVIS',
    content:
      'Obsidian Gyro-Matrix active in local Web Preview mode. Select any of the 9 core states, drag the 3D sphere, or run a simulated command.',
    timestamp: '09:15',
    toolTag: 'Local Preview Ready',
    riskTier: 'T0',
  },
];

export const INITIAL_MEMORIES: MemoryEntry[] = [
  {
    id: 'mem-1',
    title: 'Operator Preferred Briefing Style',
    detail: 'Concise engineering summaries first; surface risk tiers and confirmation digests before side effects.',
    category: 'PREFERENCES',
    updatedAt: 'Today · 09:14',
  },
  {
    id: 'mem-2',
    title: 'JARVIS Neural Core Architecture',
    detail: 'Three.js Web Preview mirroring the Obsidian Gyro-Matrix 9-state engine and 7-screen layout.',
    category: 'PROJECTS',
    updatedAt: 'Today · 08:42',
  },
  {
    id: 'mem-3',
    title: 'Primary Acoustic Environment',
    detail: 'Quiet workspace baseline; continuous simulated voice activity detection preferred unless muted.',
    category: 'PROFILE',
    updatedAt: 'Yesterday',
  },
  {
    id: 'mem-4',
    title: 'Recent Telemetry Check',
    detail: 'Frame pacing nominal; adaptive quality tier armed.',
    category: 'CONTEXT',
    updatedAt: 'Yesterday',
  },
];

export const INITIAL_TOOLS: AndroidToolCapability[] = [
  {
    id: 'battery_thermal',
    name: 'Battery and Thermal Probe',
    description: 'Reads simulated charge level, battery temperature, and thermal throttling headroom.',
    category: 'TELEMETRY',
    riskTier: 'T0',
    permissionGranted: true,
    apiNote: 'BatteryManager / PowerManager.currentThermalStatus',
  },
  {
    id: 'calendar_agenda',
    name: 'Upcoming Agenda Summary',
    description: 'Reads next scheduled briefings in read-only sandbox.',
    category: 'SYSTEM_INTENTS',
    riskTier: 'T0',
    permissionGranted: true,
    apiNote: 'CalendarContract (Simulated Read)',
  },
  {
    id: 'focus_timer',
    name: 'Set Focus Countdown',
    description: 'Creates a local non-destructive countdown timer alert.',
    category: 'SYSTEM_INTENTS',
    riskTier: 'T1',
    permissionGranted: true,
    apiNote: 'AlarmClock.ACTION_SET_TIMER',
  },
  {
    id: 'media_duck',
    name: 'Audio Focus Calibration',
    description: 'Requests transient audio focus during voice synthesis.',
    category: 'SENSORS_MEDIA',
    riskTier: 'T1',
    permissionGranted: true,
    apiNote: 'AudioManager.requestAudioFocus',
  },
  {
    id: 'connectivity_panel',
    name: 'Toggle Hotspot / Wi-Fi Bridge',
    description: 'Alters system connectivity state via confirmation-gated settings intent.',
    category: 'SYSTEM_INTENTS',
    riskTier: 'T2',
    permissionGranted: false,
    apiNote: 'Settings.Panel.ACTION_INTERNET_CONNECTIVITY',
  },
  {
    id: 'dispatch_message',
    name: 'Dispatch Verified Message',
    description: 'Sends external communication requiring explicit user confirmation.',
    category: 'COMMUNICATIONS',
    riskTier: 'T3',
    permissionGranted: false,
    apiNote: 'BiometricPrompt + Intent Gate (Simulated)',
  },
];

export const INITIAL_RULES: AutomationRule[] = [
  {
    id: 'rule-1',
    name: 'Morning Engineering Briefing',
    triggerSummary: 'Daily 08:00 · Device docked and unlocked',
    actionSummary: 'Summarize calendar and system health in Voice mode',
    enabled: true,
    requiresConfirmation: false,
    scheduleLabel: '08:00 Daily',
  },
  {
    id: 'rule-2',
    name: 'Thermal Frame-Pacing Guard',
    triggerSummary: 'Thermal status reaches Moderate threshold',
    actionSummary: 'Step Neural Core quality tier down to preserve frame pacing',
    enabled: true,
    requiresConfirmation: false,
    scheduleLabel: 'Event Driven',
  },
  {
    id: 'rule-3',
    name: 'Commute Connectivity Handoff',
    triggerSummary: 'Leaving Home Geofence with Bluetooth Audio connected',
    actionSummary: 'Switch to Push-to-Talk and prompt connectivity review',
    enabled: false,
    requiresConfirmation: true,
    scheduleLabel: 'Geofence Trigger',
  },
];

export const INITIAL_ACTIVITY: ActivityEvent[] = [
  {
    id: 'evt-1',
    title: 'Obsidian Gyro-Matrix initialized',
    summary: 'Three.js 3D renderer mounted in interactive Web Preview',
    kind: 'SYSTEM',
    timestamp: '09:15',
    payloadPreview: '{"renderer":"Three.js WebGL","mode":"SIMULATED_PREVIEW"}',
  },
  {
    id: 'evt-2',
    title: 'Policy tier guards armed',
    summary: 'Confirmation gate active for T2 and T3 capabilities',
    kind: 'SECURITY',
    timestamp: '09:15',
    riskTier: 'T2',
    payloadPreview: '{"tiers":["T0","T1","T2","T3"],"realExecution":false}',
  },
];
