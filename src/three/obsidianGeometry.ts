import * as THREE from 'three';

export interface ObsidianRig {
  root: THREE.Group;
  nucleusMesh: THREE.Mesh;
  nucleusMaterial: THREE.MeshPhysicalMaterial;
  nucleusUniforms: {
    uTime: { value: number };
    uTurbulence: { value: number };
    uPrimary: { value: THREE.Color };
    uSecondary: { value: THREE.Color };
    uEmissiveStrength: { value: number };
  };
  innerRingGroup: THREE.Group;
  midRingGroup: THREE.Group;
  outerRingGroup: THREE.Group;
  channelMaterials: THREE.MeshStandardMaterial[];
  latticeLines: THREE.LineSegments;
  latticeMaterial: THREE.LineBasicMaterial;
  particleMesh: THREE.InstancedMesh;
  particleMaterial: THREE.MeshBasicMaterial;
  particleSeeds: Array<{
    dirX: number;
    dirY: number;
    dirZ: number;
    radius: number;
    speed: number;
    phase: number;
    scale: number;
  }>;
  pedestalHaloMaterial: THREE.MeshBasicMaterial;
  disposables: {
    geometries: THREE.BufferGeometry[];
    materials: THREE.Material[];
    textures: THREE.Texture[];
  };
}

export function createBrushedObsidianTexture(maxAnisotropy: number): THREE.CanvasTexture {
  const canvas = document.createElement('canvas');
  canvas.width = 256;
  canvas.height = 256;
  const ctx = canvas.getContext('2d');
  if (ctx) {
    ctx.fillStyle = '#808080';
    ctx.fillRect(0, 0, 256, 256);
    for (let y = 0; y < 256; y += 2) {
      const shade = 112 + Math.floor(((y * 37) % 31));
      ctx.fillStyle = `rgb(${shade},${shade},${shade})`;
      ctx.fillRect(0, y, 256, 1);
    }
    for (let x = 0; x < 256; x += 32) {
      ctx.fillStyle = 'rgba(210, 210, 210, 0.14)';
      ctx.fillRect(x, 0, 1, 256);
    }
  }
  const tex = new THREE.CanvasTexture(canvas);
  tex.wrapS = THREE.RepeatWrapping;
  tex.wrapT = THREE.RepeatWrapping;
  tex.repeat.set(4, 2);
  tex.anisotropy = Math.max(1, maxAnisotropy);
  return tex;
}

export function createRadialHaloTexture(): THREE.CanvasTexture {
  const canvas = document.createElement('canvas');
  canvas.width = 256;
  canvas.height = 256;
  const ctx = canvas.getContext('2d');
  if (ctx) {
    const grad = ctx.createRadialGradient(128, 128, 8, 128, 128, 126);
    grad.addColorStop(0, 'rgba(6, 182, 212, 0.34)');
    grad.addColorStop(0.42, 'rgba(16, 185, 129, 0.14)');
    grad.addColorStop(0.75, 'rgba(6, 182, 212, 0.04)');
    grad.addColorStop(1, 'rgba(7, 9, 13, 0)');
    ctx.fillStyle = grad;
    ctx.fillRect(0, 0, 256, 256);
  }
  const tex = new THREE.CanvasTexture(canvas);
  tex.colorSpace = THREE.SRGBColorSpace;
  return tex;
}

function buildMachinedRingGroup(
  radius: number,
  width: number,
  height: number,
  lugCount: number,
  chassisMat: THREE.Material,
  channelMat: THREE.Material,
  geometries: THREE.BufferGeometry[],
): THREE.Group {
  const group = new THREE.Group();

  // Beveled octagonal lathe cross-section for sculpted metallic rim highlights
  const hw = width * 0.5;
  const hh = height * 0.5;
  const points = [
    new THREE.Vector2(radius - hw, -hh * 0.7),
    new THREE.Vector2(radius - hw * 0.65, -hh),
    new THREE.Vector2(radius + hw * 0.65, -hh),
    new THREE.Vector2(radius + hw, -hh * 0.65),
    new THREE.Vector2(radius + hw * 0.82, -hh * 0.22),
    new THREE.Vector2(radius + hw * 0.82, hh * 0.22),
    new THREE.Vector2(radius + hw, hh * 0.65),
    new THREE.Vector2(radius + hw * 0.65, hh),
    new THREE.Vector2(radius - hw * 0.65, hh),
    new THREE.Vector2(radius - hw, hh * 0.7),
    new THREE.Vector2(radius - hw, -hh * 0.7),
  ];
  const chassisGeo = new THREE.LatheGeometry(points, 72);
  chassisGeo.computeVertexNormals();
  geometries.push(chassisGeo);
  const chassisMesh = new THREE.Mesh(chassisGeo, chassisMat);
  group.add(chassisMesh);

  // Recessed glowing inner energy channel ring
  const channelGeo = new THREE.TorusGeometry(radius + hw * 0.86, Math.max(0.011, height * 0.14), 10, 72);
  channelGeo.rotateX(Math.PI / 2);
  geometries.push(channelGeo);
  const channelMesh = new THREE.Mesh(channelGeo, channelMat);
  group.add(channelMesh);

  // Machined radial calibration lugs
  const lugGeo = new THREE.BoxGeometry(width * 1.18, height * 1.24, Math.max(0.04, width * 0.55));
  geometries.push(lugGeo);
  const lugs = new THREE.InstancedMesh(lugGeo, chassisMat, lugCount);
  const m = new THREE.Matrix4();
  const q = new THREE.Quaternion();
  const p = new THREE.Vector3();
  const s = new THREE.Vector3(1, 1, 1);
  for (let i = 0; i < lugCount; i++) {
    const angle = (i / lugCount) * Math.PI * 2;
    p.set(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
    q.setFromAxisAngle(new THREE.Vector3(0, 1, 0), -angle);
    m.compose(p, q, s);
    lugs.setMatrixAt(i, m);
  }
  lugs.instanceMatrix.needsUpdate = true;
  lugs.computeBoundingSphere();
  group.add(lugs);

  return group;
}

export function buildObsidianGyroMatrix(maxAnisotropy: number): ObsidianRig {
  const geometries: THREE.BufferGeometry[] = [];
  const materials: THREE.Material[] = [];
  const textures: THREE.Texture[] = [];

  const root = new THREE.Group();
  const brushedTex = createBrushedObsidianTexture(maxAnisotropy);
  const haloTex = createRadialHaloTexture();
  textures.push(brushedTex, haloTex);

  // 1. Volumetric Energy Nucleus (PBR + onBeforeCompile vertex displacement & Fresnel veins)
  const nucleusGeo = new THREE.IcosahedronGeometry(0.54, 4);
  geometries.push(nucleusGeo);

  const nucleusUniforms = {
    uTime: { value: 0 },
    uTurbulence: { value: 0.035 },
    uPrimary: { value: new THREE.Color('#06b6d4') },
    uSecondary: { value: new THREE.Color('#10b981') },
    uEmissiveStrength: { value: 1.35 },
  };

  const nucleusMaterial = new THREE.MeshPhysicalMaterial({
    color: new THREE.Color('#09131d'),
    metalness: 0.25,
    roughness: 0.16,
    clearcoat: 0.85,
    clearcoatRoughness: 0.12,
    emissive: new THREE.Color('#06b6d4'),
    emissiveIntensity: 1.0,
  });

  nucleusMaterial.onBeforeCompile = (shader) => {
    shader.uniforms.uTime = nucleusUniforms.uTime;
    shader.uniforms.uTurbulence = nucleusUniforms.uTurbulence;
    shader.uniforms.uPrimary = nucleusUniforms.uPrimary;
    shader.uniforms.uSecondary = nucleusUniforms.uSecondary;
    shader.uniforms.uEmissiveStrength = nucleusUniforms.uEmissiveStrength;

    shader.vertexShader =
      `
      uniform float uTime;
      uniform float uTurbulence;
      varying vec3 vLocalPos;
      ` +
      shader.vertexShader.replace(
        '#include <begin_vertex>',
        `
        #include <begin_vertex>
        vLocalPos = position;
        vec3 nDir = normalize(position + vec3(0.0001));
        float w1 = sin(nDir.x * 7.5 + uTime * 2.1) * cos(nDir.y * 6.5 - uTime * 1.7);
        float w2 = sin(nDir.z * 9.0 + uTime * 2.8);
        transformed += nDir * ((w1 + w2 * 0.55) * uTurbulence);
        `,
      );

    shader.fragmentShader =
      `
      uniform float uTime;
      uniform vec3 uPrimary;
      uniform vec3 uSecondary;
      uniform float uEmissiveStrength;
      varying vec3 vLocalPos;
      ` +
      shader.fragmentShader.replace(
        '#include <emissivemap_fragment>',
        `
        #include <emissivemap_fragment>
        float wave = 0.5 + 0.5 * sin(vLocalPos.x * 13.0 + vLocalPos.y * 11.0 - uTime * 2.6);
        float plasma = pow(wave, 2.6);
        float fresnel = pow(1.0 - clamp(abs(dot(normalize(vNormal), normalize(vViewPosition))), 0.0, 1.0), 2.1);
        vec3 coreCol = mix(uPrimary, uSecondary, plasma);
        totalEmissiveRadiance = coreCol * (0.28 + fresnel * 1.35 + plasma * 0.8) * uEmissiveStrength;
        `,
      );
  };
  materials.push(nucleusMaterial);

  const nucleusMesh = new THREE.Mesh(nucleusGeo, nucleusMaterial);
  root.add(nucleusMesh);

  // 2. Machined Obsidian Alloy & Energy Channel Materials
  const chassisMat = new THREE.MeshPhysicalMaterial({
    color: new THREE.Color('#111824'),
    metalness: 0.92,
    roughness: 0.24,
    roughnessMap: brushedTex,
    bumpMap: brushedTex,
    bumpScale: 0.004,
    clearcoat: 0.4,
    clearcoatRoughness: 0.25,
  });
  materials.push(chassisMat);

  const channelMats = [0, 1, 2].map(() => {
    const mat = new THREE.MeshStandardMaterial({
      color: new THREE.Color('#071b22'),
      metalness: 0.1,
      roughness: 0.14,
      emissive: new THREE.Color('#06b6d4'),
      emissiveIntensity: 1.6,
    });
    materials.push(mat);
    return mat;
  });

  // 3. Three Independent Gyroscopic Orbital Rings
  const innerRingGroup = buildMachinedRingGroup(0.84, 0.082, 0.11, 6, chassisMat, channelMats[0], geometries);
  const midRingGroup = buildMachinedRingGroup(1.08, 0.072, 0.095, 8, chassisMat, channelMats[1], geometries);
  const outerRingGroup = buildMachinedRingGroup(1.34, 0.064, 0.085, 8, chassisMat, channelMats[2], geometries);
  root.add(innerRingGroup, midRingGroup, outerRingGroup);

  // 4. Spherical Geodesic Containment Lattice
  const icoBase = new THREE.IcosahedronGeometry(0.70, 1);
  const latticeGeo = new THREE.EdgesGeometry(icoBase);
  icoBase.dispose();
  geometries.push(latticeGeo);

  const latticeMaterial = new THREE.LineBasicMaterial({
    color: new THREE.Color('#06b6d4'),
    transparent: true,
    opacity: 0.36,
  });
  materials.push(latticeMaterial);
  const latticeLines = new THREE.LineSegments(latticeGeo, latticeMaterial);
  root.add(latticeLines);

  // 5. GPU Instanced Particle Swarm (144 Octahedral Shards)
  const shardGeo = new THREE.OctahedronGeometry(0.024, 0);
  geometries.push(shardGeo);
  const particleMaterial = new THREE.MeshBasicMaterial({
    color: new THREE.Color('#22d3ee'),
    transparent: true,
    opacity: 0.72,
  });
  materials.push(particleMaterial);

  const maxParticles = 144;
  const particleMesh = new THREE.InstancedMesh(shardGeo, particleMaterial, maxParticles);
  particleMesh.frustumCulled = false;

  const particleSeeds: ObsidianRig['particleSeeds'] = [];
  const goldenAngle = 2.3999632;
  const c1 = new THREE.Color('#06b6d4');
  const c2 = new THREE.Color('#10b981');
  const tempCol = new THREE.Color();

  for (let i = 0; i < maxParticles; i++) {
    const t = (i + 0.5) / maxParticles;
    const y = 1 - 2 * t;
    const rPlane = Math.sqrt(Math.max(0, 1 - y * y));
    const phi = i * goldenAngle;
    particleSeeds.push({
      dirX: Math.cos(phi) * rPlane,
      dirY: y,
      dirZ: Math.sin(phi) * rPlane,
      radius: 1.02 + ((i * 37) % 100) / 100 * 0.68,
      speed: 0.45 + ((i * 53) % 100) / 100 * 0.75,
      phase: (i % 19) / 19 * Math.PI * 2,
      scale: 0.65 + ((i * 23) % 100) / 100 * 0.65,
    });
    tempCol.copy(c1).lerp(c2, (i % 7) / 6);
    particleMesh.setColorAt(i, tempCol);
  }
  if (particleMesh.instanceColor) {
    particleMesh.instanceColor.needsUpdate = true;
  }
  root.add(particleMesh);

  // 6. Grounded Calibration Halo Plane (spatial depth anchor)
  const haloGeo = new THREE.CircleGeometry(2.2, 64);
  haloGeo.rotateX(-Math.PI / 2);
  geometries.push(haloGeo);
  const pedestalHaloMaterial = new THREE.MeshBasicMaterial({
    map: haloTex,
    transparent: true,
    opacity: 0.55,
    depthWrite: false,
  });
  materials.push(pedestalHaloMaterial);
  const haloMesh = new THREE.Mesh(haloGeo, pedestalHaloMaterial);
  haloMesh.position.y = -1.72;
  root.add(haloMesh);

  return {
    root,
    nucleusMesh,
    nucleusMaterial,
    nucleusUniforms,
    innerRingGroup,
    midRingGroup,
    outerRingGroup,
    channelMaterials: channelMats,
    latticeLines,
    latticeMaterial,
    particleMesh,
    particleMaterial,
    particleSeeds,
    pedestalHaloMaterial,
    disposables: {
      geometries,
      materials,
      textures,
    },
  };
}
