import type { AudioEnvelope, CoreState, QualityTier, RiskTier } from '../types/jarvis';

export interface CoreStateMetadata {
  state: CoreState;
  label: string;
  subtitle: string;
  accentHex: string;
  secondaryHex: string;
  emissiveIntensity: number;
  ringSpeedInner: number;
  ringSpeedMid: number;
  ringSpeedOuter: number;
  ringAperture: number;
  nucleusScale: number;
  turbulence: number;
  particleSpread: number;
  particleOpacity: number;
  latticeOpacity: number;
  cameraYOffset: number;
}

export const ALL_CORE_STATES: CoreState[] = [
  'IDLE',
  'LISTENING',
  'THINKING',
  'SPEAKING',
  'EXECUTING',
  'CONFIRMATION',
  'OFFLINE',
  'ERROR',
  'MUTED',
];

export const CORE_STATE_PROFILES: Record<CoreState, CoreStateMetadata> = {
  IDLE: {
    state: 'IDLE',
    label: 'Standby',
    subtitle: 'Neural Core nominal · Awaiting input',
    accentHex: '#06b6d4',
    secondaryHex: '#10b981',
    emissiveIntensity: 1.35,
    ringSpeedInner: 0.28,
    ringSpeedMid: -0.19,
    ringSpeedOuter: 0.11,
    ringAperture: 1.0,
    nucleusScale: 1.0,
    turbulence: 0.035,
    particleSpread: 1.0,
    particleOpacity: 0.65,
    latticeOpacity: 0.34,
    cameraYOffset: 0.0,
  },
  LISTENING: {
    state: 'LISTENING',
    label: 'Listening',
    subtitle: 'Simulated acoustic capture active',
    accentHex: '#22d3ee',
    secondaryHex: '#34d399',
    emissiveIntensity: 2.2,
    ringSpeedInner: 0.56,
    ringSpeedMid: -0.44,
    ringSpeedOuter: 0.24,
    ringAperture: 1.1,
    nucleusScale: 1.06,
    turbulence: 0.075,
    particleSpread: 1.16,
    particleOpacity: 0.88,
    latticeOpacity: 0.56,
    cameraYOffset: 0.0,
  },
  THINKING: {
    state: 'THINKING',
    label: 'Thinking',
    subtitle: 'Simulated reasoning pipeline active',
    accentHex: '#38bdf8',
    secondaryHex: '#34d399',
    emissiveIntensity: 2.7,
    ringSpeedInner: 1.38,
    ringSpeedMid: -1.12,
    ringSpeedOuter: 0.78,
    ringAperture: 0.94,
    nucleusScale: 0.98,
    turbulence: 0.11,
    particleSpread: 0.9,
    particleOpacity: 0.94,
    latticeOpacity: 0.76,
    cameraYOffset: 0.0,
  },
  SPEAKING: {
    state: 'SPEAKING',
    label: 'Speaking',
    subtitle: 'Simulated vocal synthesis streaming',
    accentHex: '#34d399',
    secondaryHex: '#22d3ee',
    emissiveIntensity: 2.8,
    ringSpeedInner: 0.78,
    ringSpeedMid: -0.62,
    ringSpeedOuter: 0.36,
    ringAperture: 1.14,
    nucleusScale: 1.1,
    turbulence: 0.125,
    particleSpread: 1.24,
    particleOpacity: 0.95,
    latticeOpacity: 0.62,
    cameraYOffset: 0.0,
  },
  EXECUTING: {
    state: 'EXECUTING',
    label: 'Executing',
    subtitle: 'Synchronized dry-run action sequence',
    accentHex: '#10b981',
    secondaryHex: '#2dd4bf',
    emissiveIntensity: 2.5,
    ringSpeedInner: 1.05,
    ringSpeedMid: 1.05,
    ringSpeedOuter: 1.05,
    ringAperture: 0.9,
    nucleusScale: 1.02,
    turbulence: 0.055,
    particleSpread: 0.86,
    particleOpacity: 0.85,
    latticeOpacity: 0.82,
    cameraYOffset: 0.0,
  },
  CONFIRMATION: {
    state: 'CONFIRMATION',
    label: 'Confirmation',
    subtitle: 'Operator verification required before execution',
    accentHex: '#f59e0b',
    secondaryHex: '#fbbf24',
    emissiveIntensity: 2.5,
    ringSpeedInner: 0.18,
    ringSpeedMid: -0.18,
    ringSpeedOuter: 0.12,
    ringAperture: 1.18,
    nucleusScale: 1.04,
    turbulence: 0.06,
    particleSpread: 1.15,
    particleOpacity: 0.84,
    latticeOpacity: 0.72,
    cameraYOffset: 0.32,
  },
  OFFLINE: {
    state: 'OFFLINE',
    label: 'Offline',
    subtitle: 'Simulated network link unavailable · Local cache only',
    accentHex: '#64748b',
    secondaryHex: '#334155',
    emissiveIntensity: 0.36,
    ringSpeedInner: 0.04,
    ringSpeedMid: -0.02,
    ringSpeedOuter: 0.01,
    ringAperture: 0.96,
    nucleusScale: 0.9,
    turbulence: 0.008,
    particleSpread: 0.78,
    particleOpacity: 0.2,
    latticeOpacity: 0.15,
    cameraYOffset: 0.0,
  },
  ERROR: {
    state: 'ERROR',
    label: 'Error',
    subtitle: 'Simulated subsystem fault guard active',
    accentHex: '#ef4444',
    secondaryHex: '#b91c1c',
    emissiveIntensity: 2.4,
    ringSpeedInner: 0.32,
    ringSpeedMid: -0.45,
    ringSpeedOuter: 0.22,
    ringAperture: 1.12,
    nucleusScale: 1.03,
    turbulence: 0.115,
    particleSpread: 1.2,
    particleOpacity: 0.78,
    latticeOpacity: 0.65,
    cameraYOffset: 0.0,
  },
  MUTED: {
    state: 'MUTED',
    label: 'Muted',
    subtitle: 'Simulated microphone capture inhibited',
    accentHex: '#6366f1',
    secondaryHex: '#64748b',
    emissiveIntensity: 0.75,
    ringSpeedInner: 0.12,
    ringSpeedMid: -0.09,
    ringSpeedOuter: 0.05,
    ringAperture: 0.95,
    nucleusScale: 0.94,
    turbulence: 0.015,
    particleSpread: 0.82,
    particleOpacity: 0.34,
    latticeOpacity: 0.24,
    cameraYOffset: 0.0,
  },
};

export function sampleSimulatedAudioEnvelope(
  state: CoreState,
  elapsedSeconds: number,
  reactivityScale: number,
): AudioEnvelope {
  const scale = Math.max(0, Math.min(1.5, reactivityScale));
  switch (state) {
    case 'SPEAKING': {
      const syllabic = 0.5 + 0.5 * Math.sin(elapsedSeconds * Math.PI * 2 * 3.4);
      const cadence = 0.65 + 0.35 * Math.sin(elapsedSeconds * Math.PI * 2 * 0.9);
      const lowBand = Math.min(1, (0.3 + 0.55 * syllabic * cadence) * scale);
      const midBand = Math.min(1, (0.35 + 0.6 * Math.abs(Math.sin(elapsedSeconds * 11.2)) * cadence) * scale);
      const highBand = Math.min(1, (0.2 + 0.45 * Math.abs(Math.sin(elapsedSeconds * 19.7))) * scale);
      const rms = Math.min(1, lowBand * 0.4 + midBand * 0.4 + highBand * 0.2);
      return { rms, lowBand, midBand, highBand, source: 'SIMULATED_VOICE' };
    }
    case 'LISTENING': {
      const pulse = 0.45 + 0.55 * Math.abs(Math.sin(elapsedSeconds * 4.8));
      const lowBand = Math.min(1, (0.25 + 0.45 * pulse) * scale);
      const midBand = Math.min(1, (0.22 + 0.4 * Math.abs(Math.sin(elapsedSeconds * 7.1))) * scale);
      const highBand = Math.min(1, (0.12 + 0.25 * Math.abs(Math.sin(elapsedSeconds * 13.0))) * scale);
      const rms = Math.min(1, (0.3 + 0.45 * pulse) * Math.min(1, scale));
      return { rms, lowBand, midBand, highBand, source: 'SIMULATED_MIC' };
    }
    case 'THINKING': {
      const wave = 0.35 + 0.25 * Math.sin(elapsedSeconds * 6.0);
      return {
        rms: Math.min(1, wave * scale),
        lowBand: Math.min(1, wave * 0.8),
        midBand: Math.min(1, wave * 1.1),
        highBand: Math.min(1, wave * 0.9),
        source: 'NONE',
      };
    }
    case 'EXECUTING': {
      const step = Math.floor(elapsedSeconds * 2) % 2 === 0 ? 0.45 : 0.2;
      return {
        rms: Math.min(1, step * Math.min(1, scale)),
        lowBand: step,
        midBand: step * 0.8,
        highBand: step * 0.6,
        source: 'NONE',
      };
    }
    default:
      return { rms: 0, lowBand: 0, midBand: 0, highBand: 0, source: 'NONE' };
  }
}

export function modulateProfile(
  base: CoreStateMetadata,
  envelope: AudioEnvelope,
  audioReactivity: number,
  reducedMotion: boolean,
): CoreStateMetadata {
  const react = Math.max(0, Math.min(1.5, audioReactivity));
  const motionFactor = reducedMotion ? 0.28 : 1.0;
  const rmsBoost = Math.max(0, Math.min(1, envelope.rms)) * react;
  const lowBoost = Math.max(0, Math.min(1, envelope.lowBand)) * react;
  const highBoost = Math.max(0, Math.min(1, envelope.highBand)) * react;

  return {
    ...base,
    emissiveIntensity: base.emissiveIntensity + rmsBoost * 1.25 * (reducedMotion ? 0.35 : 1),
    ringSpeedInner: base.ringSpeedInner * motionFactor,
    ringSpeedMid: base.ringSpeedMid * motionFactor,
    ringSpeedOuter: base.ringSpeedOuter * motionFactor,
    ringAperture: base.ringAperture + lowBoost * 0.1 * motionFactor,
    nucleusScale: base.nucleusScale + lowBoost * 0.12 * (reducedMotion ? 0.3 : 1),
    turbulence: (base.turbulence + highBoost * 0.08) * motionFactor,
    particleSpread: base.particleSpread + rmsBoost * 0.2 * motionFactor,
  };
}

export function isRiskGateRequired(tier: RiskTier): boolean {
  return tier === 'T2' || tier === 'T3';
}

export function resolveParticleCount(tier: QualityTier, isSoftwareGl: boolean): number {
  const base =
    tier === 'ULTRA'
      ? 144
      : tier === 'HIGH'
        ? 112
        : tier === 'MEDIUM'
          ? 72
          : tier === 'LOW'
            ? 40
            : 96;
  return isSoftwareGl ? Math.min(base, 72) : base;
}
