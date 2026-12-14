import { useEffect, useRef, useState } from 'react';
import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { RoomEnvironment } from 'three/addons/environments/RoomEnvironment.js';
import type { AudioEnvelope, CoreState, QualityTier } from '../types/jarvis';
import {
  CORE_STATE_PROFILES,
  modulateProfile,
  resolveParticleCount,
  type CoreStateMetadata,
} from '../engine/coreStateProfiles';
import { buildObsidianGyroMatrix } from './obsidianGeometry';

export type ViewportMode = 'HERO' | 'COMPACT_ORB' | 'PAUSED';

interface NeuralCoreCanvasProps {
  coreState: CoreState;
  audioEnvelope: AudioEnvelope;
  audioReactivity: number;
  reducedMotion: boolean;
  qualityTier: QualityTier;
  viewportMode: ViewportMode;
  className?: string;
}

function detectSoftwareWebGL(): boolean {
  try {
    const probeCanvas = document.createElement('canvas');
    const gl = probeCanvas.getContext('webgl2') || probeCanvas.getContext('webgl');
    if (!gl) return true;
    const ext = gl.getExtension('WEBGL_debug_renderer_info');
    const param = ext ? ext.UNMASKED_RENDERER_WEBGL : gl.RENDERER;
    const rendererStr = String(gl.getParameter(param) || '');
    gl.getExtension('WEBGL_lose_context')?.loseContext();
    return /SwiftShader|llvmpipe|softpipe|Software|Basic Render/i.test(rendererStr);
  } catch {
    return true;
  }
}

// Pre-allocated math helpers (zero GC inside render loop)
const _mat4 = new THREE.Matrix4();
const _vec3 = new THREE.Vector3();
const _axisVec3 = new THREE.Vector3();
const _quat = new THREE.Quaternion();
const _scale = new THREE.Vector3();
const _targetPrimary = new THREE.Color();
const _targetSecondary = new THREE.Color();

export function NeuralCoreCanvas({
  coreState,
  audioEnvelope,
  audioReactivity,
  reducedMotion,
  qualityTier,
  viewportMode,
  className = '',
}: NeuralCoreCanvasProps) {
  const mountRef = useRef<HTMLDivElement | null>(null);
  const [webglError, setWebglError] = useState<string | null>(null);

  const livePropsRef = useRef({
    coreState,
    audioEnvelope,
    audioReactivity,
    reducedMotion,
    qualityTier,
    viewportMode,
  });
  livePropsRef.current = {
    coreState,
    audioEnvelope,
    audioReactivity,
    reducedMotion,
    qualityTier,
    viewportMode,
  };

  const wakeLoopRef = useRef<(() => void) | null>(null);

  useEffect(() => {
    if (viewportMode !== 'PAUSED') {
      wakeLoopRef.current?.();
    }
  }, [viewportMode]);

  useEffect(() => {
    const container = mountRef.current;
    if (!container) return;

    const isSoftwareGl = detectSoftwareWebGL();
    let renderer: THREE.WebGLRenderer;

    try {
      renderer = new THREE.WebGLRenderer({
        antialias: !isSoftwareGl,
        powerPreference: 'high-performance',
        alpha: false,
      });
    } catch {
      setWebglError('WebGL context unavailable in this browser.');
      return;
    }

    renderer.outputColorSpace = THREE.SRGBColorSpace;
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = 1.15;
    renderer.setPixelRatio(isSoftwareGl ? 1 : Math.min(window.devicePixelRatio || 1, 2));
    renderer.setClearColor(0x07090d, 1);

    const canvas = renderer.domElement;
    canvas.style.display = 'block';
    canvas.style.width = '100%';
    canvas.style.height = '100%';
    canvas.setAttribute('data-testid', 'neural-core-canvas');
    container.appendChild(canvas);

    const scene = new THREE.Scene();
    scene.background = new THREE.Color(0x07090d);
    scene.fog = new THREE.FogExp2(0x07090d, 0.082);

    const pmrem = new THREE.PMREMGenerator(renderer);
    const roomEnv = new RoomEnvironment();
    const envTarget = pmrem.fromScene(roomEnv, 0.04);
    scene.environment = envTarget.texture;
    roomEnv.dispose();
    pmrem.dispose();

    const width = Math.max(1, container.clientWidth);
    const height = Math.max(1, container.clientHeight);
    const initAspect = width / height;
    const initAspectFactor = initAspect < 1 ? Math.min(1.65, 0.92 / Math.max(0.42, initAspect)) : 1.0;
    const camera = new THREE.PerspectiveCamera(42, initAspect, 0.1, 50);
    camera.position.set(0, 0.15, 4.75 * initAspectFactor);
    renderer.setSize(width, height, false);

    // 3-Point Studio Lighting + Core Dynamic PointLight
    const keyLight = new THREE.DirectionalLight(0xeef6ff, 2.2);
    keyLight.position.set(-2.8, 3.6, 3.2);
    scene.add(keyLight);

    const hemiFill = new THREE.HemisphereLight(0x38bdf8, 0x0b1019, 0.85);
    scene.add(hemiFill);

    const rimLight = new THREE.DirectionalLight(0x10b981, 1.9);
    rimLight.position.set(3.2, 1.4, -3.4);
    scene.add(rimLight);

    const coreLight = new THREE.PointLight(0x06b6d4, 4.5, 9.0, 1.6);
    coreLight.position.set(0, 0, 0);
    scene.add(coreLight);

    const maxAniso = isSoftwareGl ? 1 : renderer.capabilities.getMaxAnisotropy();
    const rig = buildObsidianGyroMatrix(maxAniso);
    scene.add(rig.root);

    if (!isSoftwareGl) {
      renderer.compile(scene, camera);
    }

    const controls = new OrbitControls(camera, canvas);
    controls.enableZoom = false;
    controls.enablePan = false;
    controls.enableDamping = !isSoftwareGl;
    controls.dampingFactor = 0.065;
    controls.rotateSpeed = 0.7;

    let disposed = false;
    let frameId = 0;
    let isLoopScheduled = false;
    let lastTimeMs = performance.now();
    let phaseTime = 0;
    let innerAngle = 0;
    let midAngle = 0;
    let outerAngle = 0;
    let latticeAngle = 0;

    const smoothed: CoreStateMetadata = { ...CORE_STATE_PROFILES[livePropsRef.current.coreState] };
    const currentPrimary = new THREE.Color(smoothed.accentHex);
    const currentSecondary = new THREE.Color(smoothed.secondaryHex);

    const onContextLost = (e: Event) => {
      e.preventDefault();
      isLoopScheduled = false;
      cancelAnimationFrame(frameId);
      clearTimeout(frameId);
    };
    const onContextRestored = () => {
      if (!disposed) startLoop();
    };
    canvas.addEventListener('webglcontextlost', onContextLost);
    canvas.addEventListener('webglcontextrestored', onContextRestored);

    const resizeObserver = new ResizeObserver((entries) => {
      if (disposed) return;
      for (const entry of entries) {
        const w = Math.max(1, Math.floor(entry.contentRect.width));
        const h = Math.max(1, Math.floor(entry.contentRect.height));
        camera.aspect = w / h;
        camera.updateProjectionMatrix();
        renderer.setSize(w, h, false);
      }
    });
    resizeObserver.observe(container);

    function afterDraw(cb: () => void) {
      const gl = renderer.getContext() as WebGL2RenderingContext;
      if (!gl || typeof gl.fenceSync !== 'function') {
        frameId = window.setTimeout(cb, 80);
        return;
      }
      const sync = gl.fenceSync(gl.SYNC_GPU_COMMANDS_COMPLETE, 0);
      gl.flush();
      const poll = () => {
        if (disposed) {
          if (sync) gl.deleteSync(sync);
          return;
        }
        const status = sync ? gl.getSyncParameter(sync, gl.SYNC_STATUS) : gl.SIGNALED;
        if (status === gl.UNSIGNALED) {
          frameId = window.setTimeout(poll, 5);
        } else {
          if (sync) gl.deleteSync(sync);
          frameId = window.setTimeout(cb, 80);
        }
      };
      frameId = window.setTimeout(poll, 5);
    }

    function stepAndRender(nowMs: number) {
      if (disposed) return;
      const props = livePropsRef.current;

      if (props.viewportMode === 'PAUSED') {
        isLoopScheduled = false;
        return;
      }

      const dt = Math.min(0.05, Math.max(0.001, (nowMs - lastTimeMs) / 1000));
      lastTimeMs = nowMs;

      const baseProfile = CORE_STATE_PROFILES[props.coreState];
      const target = modulateProfile(
        baseProfile,
        props.audioEnvelope,
        props.audioReactivity,
        props.reducedMotion,
      );

      // Exponential damping
      smoothed.emissiveIntensity = THREE.MathUtils.damp(smoothed.emissiveIntensity, target.emissiveIntensity, 7.5, dt);
      smoothed.ringSpeedInner = THREE.MathUtils.damp(smoothed.ringSpeedInner, target.ringSpeedInner, 5.5, dt);
      smoothed.ringSpeedMid = THREE.MathUtils.damp(smoothed.ringSpeedMid, target.ringSpeedMid, 5.5, dt);
      smoothed.ringSpeedOuter = THREE.MathUtils.damp(smoothed.ringSpeedOuter, target.ringSpeedOuter, 5.5, dt);
      smoothed.ringAperture = THREE.MathUtils.damp(smoothed.ringAperture, target.ringAperture, 6.0, dt);
      smoothed.nucleusScale = THREE.MathUtils.damp(smoothed.nucleusScale, target.nucleusScale, 8.0, dt);
      smoothed.turbulence = THREE.MathUtils.damp(smoothed.turbulence, target.turbulence, 7.5, dt);
      smoothed.particleSpread = THREE.MathUtils.damp(smoothed.particleSpread, target.particleSpread, 6.0, dt);
      smoothed.particleOpacity = THREE.MathUtils.damp(smoothed.particleOpacity, target.particleOpacity, 6.0, dt);
      smoothed.latticeOpacity = THREE.MathUtils.damp(smoothed.latticeOpacity, target.latticeOpacity, 6.0, dt);
      smoothed.cameraYOffset = THREE.MathUtils.damp(smoothed.cameraYOffset, target.cameraYOffset, 5.0, dt);

      _targetPrimary.set(target.accentHex);
      _targetSecondary.set(target.secondaryHex);
      const colorAlpha = 1 - Math.exp(-5.5 * dt);
      currentPrimary.lerp(_targetPrimary, colorAlpha);
      currentSecondary.lerp(_targetSecondary, colorAlpha);

      phaseTime += dt * (props.reducedMotion ? 0.45 : 1.0);
      innerAngle += smoothed.ringSpeedInner * dt;
      midAngle += smoothed.ringSpeedMid * dt;
      outerAngle += smoothed.ringSpeedOuter * dt;
      latticeAngle += smoothed.ringSpeedOuter * 0.65 * dt;

      // Update Nucleus Shader & Scale
      rig.nucleusUniforms.uTime.value = phaseTime;
      rig.nucleusUniforms.uTurbulence.value = smoothed.turbulence;
      rig.nucleusUniforms.uPrimary.value.copy(currentPrimary);
      rig.nucleusUniforms.uSecondary.value.copy(currentSecondary);
      rig.nucleusUniforms.uEmissiveStrength.value = smoothed.emissiveIntensity;
      rig.nucleusMesh.scale.setScalar(smoothed.nucleusScale);
      rig.nucleusMesh.rotation.y = innerAngle * 0.35;

      // Update Gyro Rings
      rig.innerRingGroup.rotation.set(0.42, innerAngle, 0.18);
      rig.midRingGroup.rotation.set(-0.68, midAngle, 0.55);
      rig.outerRingGroup.rotation.set(0.28, outerAngle, -0.74);
      rig.innerRingGroup.scale.setScalar(smoothed.ringAperture);
      rig.midRingGroup.scale.setScalar(smoothed.ringAperture);
      rig.outerRingGroup.scale.setScalar(smoothed.ringAperture);

      rig.channelMaterials[0].emissive.copy(currentPrimary);
      rig.channelMaterials[1].emissive.copy(currentSecondary);
      rig.channelMaterials[2].emissive.copy(currentPrimary);
      const chIntensity = 0.75 + smoothed.emissiveIntensity * 0.85;
      rig.channelMaterials[0].emissiveIntensity = chIntensity;
      rig.channelMaterials[1].emissiveIntensity = chIntensity * 0.92;
      rig.channelMaterials[2].emissiveIntensity = chIntensity * 0.86;

      // Update Lattice & Core PointLight
      rig.latticeLines.rotation.set(0.15, latticeAngle, -0.1);
      rig.latticeMaterial.color.copy(currentPrimary);
      rig.latticeMaterial.opacity = smoothed.latticeOpacity;
      rig.pedestalHaloMaterial.opacity = Math.max(0.12, smoothed.particleOpacity * 0.65);

      coreLight.color.copy(currentPrimary);
      coreLight.intensity = 1.6 + smoothed.emissiveIntensity * 2.2;

      // Update Instanced Particle Swarm (zero allocation)
      const activeParticles = resolveParticleCount(props.qualityTier, isSoftwareGl);
      rig.particleMesh.count = activeParticles;
      rig.particleMaterial.color.copy(currentPrimary).lerp(currentSecondary, 0.35);
      rig.particleMaterial.opacity = smoothed.particleOpacity;

      for (let i = 0; i < activeParticles; i++) {
        const seed = rig.particleSeeds[i];
        const angle = phaseTime * seed.speed + seed.phase;
        const c = Math.cos(angle);
        const s = Math.sin(angle);
        const ox = seed.dirX * c - seed.dirZ * s;
        const oz = seed.dirX * s + seed.dirZ * c;
        const oy = seed.dirY + Math.sin(angle * 1.3 + seed.phase) * 0.12;
        const r = seed.radius * smoothed.particleSpread;
        _vec3.set(ox * r, oy * r, oz * r);
        _axisVec3.set(ox, oy, oz).normalize();
        _quat.setFromAxisAngle(_axisVec3, angle * 2.0);
        _scale.setScalar(seed.scale);
        _mat4.compose(_vec3, _quat, _scale);
        rig.particleMesh.setMatrixAt(i, _mat4);
      }
      rig.particleMesh.instanceMatrix.needsUpdate = true;

      // Smooth aspect-aware camera distance & vertical staging above bottom dock
      const isPortrait = camera.aspect < 1;
      const aspectFactor = isPortrait ? Math.min(1.65, 0.92 / Math.max(0.42, camera.aspect)) : 1.0;
      const heroShiftY = props.viewportMode === 'HERO' ? (isPortrait ? -0.45 : -0.26) : 0;
      const targetY = heroShiftY + smoothed.cameraYOffset * 0.35;
      controls.target.y = THREE.MathUtils.damp(controls.target.y, targetY, 5.5, dt);

      const desiredDist =
        (props.viewportMode === 'COMPACT_ORB' ? 5.25 : 4.75) * aspectFactor;
      const currDist = camera.position.length();
      const nextDist = THREE.MathUtils.damp(currDist, desiredDist, 5.5, dt);
      if (currDist > 0.001) {
        camera.position.multiplyScalar(nextDist / currDist);
      }

      controls.update();
      renderer.render(scene, camera);

      if (isSoftwareGl) {
        afterDraw(() => stepAndRender(performance.now()));
      } else {
        frameId = requestAnimationFrame(stepAndRender);
      }
    }

    function startLoop() {
      if (disposed || isLoopScheduled) return;
      if (livePropsRef.current.viewportMode === 'PAUSED') return;
      isLoopScheduled = true;
      lastTimeMs = performance.now();
      if (isSoftwareGl) {
        afterDraw(() => stepAndRender(performance.now()));
      } else {
        frameId = requestAnimationFrame(stepAndRender);
      }
    }

    wakeLoopRef.current = startLoop;
    startLoop();

    return () => {
      disposed = true;
      wakeLoopRef.current = null;
      isLoopScheduled = false;
      cancelAnimationFrame(frameId);
      clearTimeout(frameId);
      resizeObserver.disconnect();
      canvas.removeEventListener('webglcontextlost', onContextLost);
      canvas.removeEventListener('webglcontextrestored', onContextRestored);
      controls.dispose();

      rig.disposables.geometries.forEach((g) => g.dispose());
      rig.disposables.materials.forEach((m) => m.dispose());
      rig.disposables.textures.forEach((t) => t.dispose());
      envTarget.dispose();
      renderer.dispose();
      if (canvas.parentElement === container) {
        container.removeChild(canvas);
      }
    };
  }, []);

  if (webglError) {
    return (
      <div
        className={`flex items-center justify-center bg-[#07090d] border border-slate-800 rounded-xl p-6 text-center ${className}`}
      >
        <div>
          <p className="text-sm font-medium text-slate-200">3D WebGL Renderer Unavailable</p>
          <p className="text-xs text-slate-400 mt-1">{webglError}</p>
        </div>
      </div>
    );
  }

  return <div ref={mountRef} className={`w-full h-full ${className}`} />;
}
