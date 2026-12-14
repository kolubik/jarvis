# JARVIS Neural Core — Blender & Filament Asset Pipeline

## 1. Current 3D Asset Strategy (Phase 1.1)
Phase 1.1 renders the **Obsidian Gyro-Matrix** directly in real-time 3D using **Google Filament `1.81.2`**:
- **Primary Self-Contained Pipeline (`ObsidianGeometryFactory` + `ObsidianMaterialFactory`)**:
  - Procedurally constructs indexed 3D `VertexBuffer`/`IndexBuffer` meshes (`POSITION`, quaternion `TANGENTS`, `UV0`, `COLOR`):
    - Geodesic Icosphere Nucleus (`LOD0`: 3 subdivisions; `LOD1`: 2 subdivisions)
    - 3 Machined Beveled Gyro Rings (`Ring_Inner`, `Ring_Mid`, `Ring_Outer`) with recessed energy-channel UV coordinates
    - Outer Geodesic Containment Lattice (`PrimitiveType.LINES`)
    - Single-draw-call 144-shard GPU Particle Swarm (`M_Obsidian_ParticleSwarm`)
  - Compiles custom PBR + vertex-displacement shaders on device via `filamat-android` (`MaterialBuilder`).
- **Blender glTF/GLB Extension Bridge (`GlbAssetLoaderBridge`)**:
  - Automatically checks `app/src/main/assets/models/neural_core.glb` at startup via `gltfio` (`AssetLoader`, `ResourceLoader`, `UbershaderProvider`).
  - If present, mounts the Blender asset and binds the exact node names below to real-time Filament `TransformManager` animations.

---

## 2. Blender 4.x Authoring Specifications

When replacing or enhancing the procedural meshes with a custom Blender model:

| Parameter | Specification |
| --- | --- |
| Coordinate System | `+Y` Up, `-Z` Forward (enabled on glTF 2.0 export) |
| Unit Scale | `1 Blender Unit = 1 Meter`; core outer radius `<= 1.0m` |
| Origin / Pivot | World origin `(0, 0, 0)` centered on every independent ring & nucleus |
| Transforms | `Ctrl+A` → Apply All Transforms (`Scale = 1.0`, `Rotation = 0°`) |
| Geometry Budget | Nucleus `<= 2,500 tris`; Rings `<= 1,800 tris` each; Total `< 12,000 tris` |

### Required Scene Node Names (`Outliner`)
Keep these exact mesh node names so `GlbAssetLoaderBridge` resolves `getFirstEntityByName(...)`:
1. `Nucleus_Core` — Central volumetric core sphere
2. `Gyro_Ring_Inner` — Inner rotating gimbal ring (`~0.62m` radius)
3. `Gyro_Ring_Mid` — Middle gimbal ring (`~0.77m` radius)
4. `Gyro_Ring_Outer` — Outer gimbal ring (`~0.94m` radius)
5. `Lattice_Shell` — Outer spherical frame / containment struts

---

## 3. PBR Materials & Texture Compression

- **Metallic-Roughness Workflow**:
  - Obsidian Alloy Chassis: `BaseColor #0A0D14`, `Metallic 0.88–0.92`, `Roughness 0.20–0.28`.
  - Energy Channels: Use Emissive maps (`sRGB`) or UV-mapped emission slots for cyan (`#06B6D4`) / emerald (`#10B981`).
- **Export Format**: Binary **`.glb`** (`glTF 2.0`), DRACO compression optional (if enabled, add `gltfio` Draco native config), embedded or KTX2/BasisU textures (`gltf_pack` / `ktx2`).
- **Asset Placement**: Place the exported file at:
  `jarvis-android/app/src/main/assets/models/neural_core.glb`

---

## 4. Production Shader Optimization (`matc` vs `filamat`)
Phase 1.1 uses `filamat-android` for zero-setup runtime compilation in `ObsidianMaterialFactory`. For release size reduction in later phases:
1. Extract the shader blocks into `.mat` files.
2. Pre-compile offline with Filament's host `matc` binary (`-a opengl -a vulkan -p mobile`).
3. Ship `.filamat` binaries in `assets/materials/` and remove `filamat-android` to reduce APK size.
