export type CoreState =
  | 'IDLE'
  | 'LISTENING'
  | 'THINKING'
  | 'SPEAKING'
  | 'EXECUTING'
  | 'CONFIRMATION'
  | 'OFFLINE'
  | 'ERROR'
  | 'MUTED';

export type QualityTier = 'AUTO' | 'ULTRA' | 'HIGH' | 'MEDIUM' | 'LOW';

export type RiskTier = 'T0' | 'T1' | 'T2' | 'T3';

export type JarvisScreen =
  | 'HOME'
  | 'ASSISTANT'
  | 'MEMORY'
  | 'TOOLS'
  | 'AUTOMATION'
  | 'ACTIVITY'
  | 'SETTINGS';

export type VoiceInputMode = 'CONTINUOUS' | 'PUSH_TO_TALK';

export type ContentLoadState = 'READY' | 'LOADING' | 'EMPTY' | 'ERROR';

export interface AudioEnvelope {
  rms: number;
  lowBand: number;
  midBand: number;
  highBand: number;
  source: 'NONE' | 'SIMULATED_MIC' | 'SIMULATED_VOICE';
}

export interface AssistantMessage {
  id: string;
  sender: 'USER' | 'JARVIS' | 'SYSTEM_TOOL';
  content: string;
  timestamp: string;
  toolTag?: string;
  riskTier?: RiskTier;
}

export type MemoryCategory = 'ALL' | 'PROFILE' | 'PREFERENCES' | 'PROJECTS' | 'CONTEXT';

export interface MemoryEntry {
  id: string;
  title: string;
  detail: string;
  category: Exclude<MemoryCategory, 'ALL'>;
  updatedAt: string;
}

export type ToolCategory = 'SYSTEM_INTENTS' | 'TELEMETRY' | 'COMMUNICATIONS' | 'SENSORS_MEDIA';

export interface AndroidToolCapability {
  id: string;
  name: string;
  description: string;
  category: ToolCategory;
  riskTier: RiskTier;
  permissionGranted: boolean;
  apiNote: string;
}

export interface AutomationRule {
  id: string;
  name: string;
  triggerSummary: string;
  actionSummary: string;
  enabled: boolean;
  requiresConfirmation: boolean;
  scheduleLabel: string;
}

export type ActivityKind = 'VOICE' | 'TOOL' | 'SECURITY' | 'SYSTEM';

export interface ActivityEvent {
  id: string;
  title: string;
  summary: string;
  kind: ActivityKind;
  timestamp: string;
  riskTier?: RiskTier;
  payloadPreview: string;
}

export interface ConfirmationPrompt {
  challengeId: string;
  toolId?: string;
  actionTitle: string;
  summary: string;
  target: string;
  riskTier: RiskTier;
  digestPreview: string;
}

export interface JarvisSettings {
  qualityTier: QualityTier;
  reducedMotion: boolean;
  audioReactivity: number;
  voiceMode: VoiceInputMode;
  privacyMode: boolean;
  highContrastHud: boolean;
}

export interface SystemTelemetry {
  systemHealth: string;
  aiConnection: string;
  voiceStatus: string;
  memoryStatus: string;
  securityStatus: string;
}
