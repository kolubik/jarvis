import test from 'node:test';
import assert from 'node:assert/strict';
import {
  ALL_CORE_STATES,
  CORE_STATE_PROFILES,
  isRiskGateRequired,
  modulateProfile,
  resolveParticleCount,
  sampleSimulatedAudioEnvelope,
} from './coreStateProfiles';

test('all 9 core states are defined with unique visual profiles', () => {
  assert.equal(ALL_CORE_STATES.length, 9);
  const colors = new Set(ALL_CORE_STATES.map((s) => `${CORE_STATE_PROFILES[s].accentHex}:${CORE_STATE_PROFILES[s].ringSpeedInner}`));
  assert.equal(colors.size, 9);
});

test('simulated audio envelope is silent in IDLE and active in SPEAKING', () => {
  const idle = sampleSimulatedAudioEnvelope('IDLE', 1.2, 1.0);
  const speaking = sampleSimulatedAudioEnvelope('SPEAKING', 1.2, 1.0);
  assert.equal(idle.rms, 0);
  assert.ok(speaking.rms > 0.1);
  assert.equal(speaking.source, 'SIMULATED_VOICE');
});

test('reducedMotion damps ring speed and turbulence cleanly', () => {
  const base = CORE_STATE_PROFILES.SPEAKING;
  const env = sampleSimulatedAudioEnvelope('SPEAKING', 0.8, 1.0);
  const full = modulateProfile(base, env, 1.0, false);
  const reduced = modulateProfile(base, env, 1.0, true);
  assert.ok(reduced.ringSpeedInner < full.ringSpeedInner);
  assert.ok(reduced.turbulence < full.turbulence);
});

test('risk gate requirement enforces confirmation on T2 and T3 only', () => {
  assert.equal(isRiskGateRequired('T0'), false);
  assert.equal(isRiskGateRequired('T1'), false);
  assert.equal(isRiskGateRequired('T2'), true);
  assert.equal(isRiskGateRequired('T3'), true);
});

test('particle count adapts to quality tier and software WebGL cap', () => {
  assert.ok(resolveParticleCount('ULTRA', false) > resolveParticleCount('LOW', false));
  assert.ok(resolveParticleCount('ULTRA', true) <= 72);
});
