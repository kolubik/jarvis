package com.jarvis.core.neuralcore

import android.content.Context
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceView
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.RenderableManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.UiHelper
import com.jarvis.core.domain.AudioEnvelope
import com.jarvis.core.domain.CoreState
import com.jarvis.core.domain.QualityTier
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

enum class NeuralCoreViewportMode {
    HERO,
    COMPACT_ORB,
    PAUSED,
}

class NeuralCoreRenderer(
    private val context: Context,
) : Choreographer.FrameCallback {

    private var engine: Engine? = null
    private var renderer: Renderer? = null
    private var scene: Scene? = null
    private var view: View? = null
    private var camera: Camera? = null
    private var cameraEntity: Int = 0
    private var swapChain: SwapChain? = null
    private var uiHelper: UiHelper? = null

    private var indirectLight: IndirectLight? = null
    private var skybox: Skybox? = null
    private var keyLightEntity: Int = 0
    private var rimLightEntity: Int = 0
    private var corePointLightEntity: Int = 0

    private var materialSet: ObsidianMaterialSet? = null
    private var glbBridge: GlbAssetLoaderBridge? = null
    private var loadedGlbRig: LoadedGlbRig? = null

    private var nucleusHighMesh: FilamentMesh? = null
    private var nucleusLowMesh: FilamentMesh? = null
    private var ringInnerMesh: FilamentMesh? = null
    private var ringMidMesh: FilamentMesh? = null
    private var ringOuterMesh: FilamentMesh? = null
    private var latticeMesh: FilamentMesh? = null
    private var particleMesh: FilamentMesh? = null

    private var nucleusEntity: Int = 0
    private var ringInnerEntity: Int = 0
    private var ringMidEntity: Int = 0
    private var ringOuterEntity: Int = 0
    private var latticeEntity: Int = 0
    private var particleEntity: Int = 0

    private val choreographer: Choreographer = Choreographer.getInstance()
    private var isRunning = false
    private var isDestroyed = false
    private var lastFrameNanos: Long = 0L
    private var lastRenderedNanos: Long = 0L
    private var phaseTime: Float = 0f

    private var innerAngle: Float = 0f
    private var midAngle: Float = 0f
    private var outerAngle: Float = 0f
    private var latticeAngle: Float = 0f

    private var userYawOffset: Float = 0f
    private var userPitchOffset: Float = 0f

    @Volatile
    private var coreState: CoreState = CoreState.IDLE

    @Volatile
    private var audioEnvelope: AudioEnvelope = AudioEnvelope.SILENT

    @Volatile
    private var audioReactivity: Float = 1.0f

    @Volatile
    private var reducedMotion: Boolean = false

    @Volatile
    private var qualityTier: QualityTier = QualityTier.AUTO

    @Volatile
    private var thermalThrottled: Boolean = false

    @Volatile
    private var viewportMode: NeuralCoreViewportMode = NeuralCoreViewportMode.HERO

    private val interpolator = NeuralCoreInterpolator(CoreState.IDLE)
    private var activeLodHigh: Boolean = true
    private var activeParticleFraction: Float = 1.0f
    private var currentCameraDistance: Float = 3.25f

    fun attachToSurfaceView(surfaceView: SurfaceView) {
        if (isDestroyed) return
        if (engine == null) {
            initializeFilament()
        }

        val helper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK).apply {
            renderCallback = object : UiHelper.RendererCallback {
                override fun onNativeWindowChanged(surface: Surface) {
                    val eng = engine ?: return
                    swapChain?.let { eng.destroySwapChain(it) }
                    swapChain = eng.createSwapChain(surface)
                }

                override fun onDetachedFromSurface() {
                    val eng = engine ?: return
                    swapChain?.let { eng.destroySwapChain(it) }
                    swapChain = null
                    eng.flushAndWait()
                }

                override fun onResized(width: Int, height: Int) {
                    val activeView = view ?: return
                    val activeCamera = camera ?: return
                    if (width <= 0 || height <= 0) return
                    activeView.viewport = Viewport(0, 0, width, height)
                    val aspect = width.toDouble() / height.toDouble()
                    activeCamera.setProjection(42.0, aspect, 0.1, 50.0, Camera.Fov.VERTICAL)
                }
            }
            attachTo(surfaceView)
        }
        uiHelper = helper
    }

    fun updateState(
        state: CoreState,
        envelope: AudioEnvelope,
        reactivity: Float,
        reducedMotion: Boolean,
        qualityTier: QualityTier,
        thermalThrottled: Boolean,
        viewportMode: NeuralCoreViewportMode,
    ) {
        this.coreState = state
        this.audioEnvelope = envelope
        this.audioReactivity = reactivity
        this.reducedMotion = reducedMotion
        this.thermalThrottled = thermalThrottled
        this.viewportMode = viewportMode
        if (this.qualityTier != qualityTier) {
            this.qualityTier = qualityTier
            applyQualitySettings()
        }
        if (viewportMode == NeuralCoreViewportMode.PAUSED) {
            pause()
        } else if (engine != null && !isRunning) {
            resume()
        }
    }

    fun addUserDragImpulse(deltaX: Float, deltaY: Float) {
        userYawOffset = (userYawOffset + deltaX * 0.0055f).coerceIn(-0.9f, 0.9f)
        userPitchOffset = (userPitchOffset + deltaY * 0.0045f).coerceIn(-0.55f, 0.55f)
    }

    fun resume() {
        if (isDestroyed || engine == null || isRunning) return
        if (viewportMode == NeuralCoreViewportMode.PAUSED) return
        isRunning = true
        lastFrameNanos = 0L
        choreographer.postFrameCallback(this)
    }

    fun pause() {
        if (!isRunning) return
        isRunning = false
        choreographer.removeFrameCallback(this)
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!isRunning || isDestroyed) return
        choreographer.postFrameCallback(this)

        val resolvedTier = resolveEffectiveQualityTier()
        if (resolvedTier == QualityTier.LOW && lastRenderedNanos != 0L) {
            val elapsed = frameTimeNanos - lastRenderedNanos
            if (elapsed < 31_000_000L) {
                return
            }
        }
        lastRenderedNanos = frameTimeNanos

        val dt = if (lastFrameNanos == 0L) {
            0.016f
        } else {
            ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
        }
        lastFrameNanos = frameTimeNanos

        val activeSwapChain = swapChain ?: return
        val activeRenderer = renderer ?: return
        val activeView = view ?: return
        if (uiHelper?.isReadyToRender != true) return

        stepSimulation(dt)

        if (activeRenderer.beginFrame(activeSwapChain, frameTimeNanos)) {
            activeRenderer.render(activeView)
            activeRenderer.endFrame()
        }
    }

    private fun initializeFilament() {
        Filament.init()
        val eng = Engine.create().also { engine = it }
        renderer = eng.createRenderer().apply {
            clearOptions = clearOptions.apply {
                clear = true
                clearColor = floatArrayOf(0.027f, 0.035f, 0.051f, 1.0f)
            }
        }
        val scn = eng.createScene().also { scene = it }
        val v = eng.createView().also { view = it }
        val camEntity = EntityManager.get().create().also { cameraEntity = it }
        val cam = eng.createCamera(camEntity).also { camera = it }

        v.scene = scn
        v.camera = cam

        // VoidBlack skybox matching #07090D
        skybox = Skybox.Builder()
            .color(0.027f, 0.035f, 0.051f, 1.0f)
            .build(eng)
        scn.skybox = skybox

        // 3-band spherical harmonic IBL for rich obsidian metallic specular highlights
        val shCoefficients = floatArrayOf(
            0.14f, 0.19f, 0.25f,
            0.03f, 0.12f, 0.16f,
            0.08f, 0.11f, 0.14f,
            -0.02f, 0.05f, 0.07f,
            0.01f, 0.04f, 0.05f,
            0.02f, 0.02f, 0.03f,
            0.04f, 0.09f, 0.11f,
            -0.02f, 0.03f, 0.04f,
            0.03f, 0.06f, 0.08f,
        )
        indirectLight = IndirectLight.Builder()
            .irradiance(3, shCoefficients)
            .intensity(22_000f)
            .build(eng)
        scn.indirectLight = indirectLight

        setupLights(eng, scn)

        val materials = ObsidianMaterialFactory.buildAll(eng).also { materialSet = it }
        val bridge = GlbAssetLoaderBridge(eng).also { glbBridge = it }
        val glbRig = bridge.tryLoadBundledCore(context, scn)
        loadedGlbRig = glbRig

        if (glbRig == null) {
            buildProceduralCoreRig(eng, scn, materials)
        } else {
            // Still attach procedural particle swarm & lattice around optional Blender GLB rig
            buildSupplementalParticles(eng, scn, materials)
        }

        applyQualitySettings()
    }

    private fun setupLights(engine: Engine, scene: Scene) {
        keyLightEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.86f, 0.94f, 1.0f)
            .intensity(75_000f)
            .direction(-0.45f, -0.72f, -0.52f)
            .castShadows(false)
            .build(engine, keyLightEntity)
        scene.addEntity(keyLightEntity)

        rimLightEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.08f, 0.80f, 0.72f)
            .intensity(38_000f)
            .direction(0.65f, 0.40f, 0.65f)
            .castShadows(false)
            .build(engine, rimLightEntity)
        scene.addEntity(rimLightEntity)

        corePointLightEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.POINT)
            .color(0.05f, 0.75f, 0.85f)
            .intensity(120_000f)
            .falloff(3.2f)
            .position(0f, 0f, 0f)
            .build(engine, corePointLightEntity)
        scene.addEntity(corePointLightEntity)
    }

    private fun buildProceduralCoreRig(
        engine: Engine,
        scene: Scene,
        materials: ObsidianMaterialSet,
    ) {
        val highNuc = ObsidianGeometryFactory.buildIcosphere(engine, radius = 0.44f, subdivisions = 3)
            .also { nucleusHighMesh = it }
        val lowNuc = ObsidianGeometryFactory.buildIcosphere(engine, radius = 0.44f, subdivisions = 2)
            .also { nucleusLowMesh = it }
        val innerMesh = ObsidianGeometryFactory.buildGyroRing(
            engine = engine,
            majorRadius = 0.62f,
            radialWidth = 0.065f,
            axialHeight = 0.095f,
            radialSegments = 72,
        ).also { ringInnerMesh = it }
        val midMesh = ObsidianGeometryFactory.buildGyroRing(
            engine = engine,
            majorRadius = 0.77f,
            radialWidth = 0.055f,
            axialHeight = 0.082f,
            radialSegments = 80,
        ).also { ringMidMesh = it }
        val outerMesh = ObsidianGeometryFactory.buildGyroRing(
            engine = engine,
            majorRadius = 0.94f,
            radialWidth = 0.048f,
            axialHeight = 0.070f,
            radialSegments = 88,
        ).also { ringOuterMesh = it }
        val latMesh = ObsidianGeometryFactory.buildGeodesicLattice(
            engine = engine,
            radius = 0.56f,
            subdivisions = 2,
        ).also { latticeMesh = it }

        val em = EntityManager.get()

        nucleusEntity = em.create()
        RenderableManager.Builder(1)
            .boundingBox(highNuc.boundingBox)
            .material(0, materials.nucleusInstance)
            .geometry(0, highNuc.primitiveType, highNuc.vertexBuffer, highNuc.indexBuffer, 0, highNuc.indexCount)
            .castShadows(false)
            .receiveShadows(false)
            .build(engine, nucleusEntity)
        scene.addEntity(nucleusEntity)

        ringInnerEntity = em.create()
        RenderableManager.Builder(1)
            .boundingBox(innerMesh.boundingBox)
            .material(0, materials.ringInnerInstance)
            .geometry(0, innerMesh.primitiveType, innerMesh.vertexBuffer, innerMesh.indexBuffer, 0, innerMesh.indexCount)
            .castShadows(false)
            .receiveShadows(false)
            .build(engine, ringInnerEntity)
        scene.addEntity(ringInnerEntity)

        ringMidEntity = em.create()
        RenderableManager.Builder(1)
            .boundingBox(midMesh.boundingBox)
            .material(0, materials.ringMidInstance)
            .geometry(0, midMesh.primitiveType, midMesh.vertexBuffer, midMesh.indexBuffer, 0, midMesh.indexCount)
            .castShadows(false)
            .receiveShadows(false)
            .build(engine, ringMidEntity)
        scene.addEntity(ringMidEntity)

        ringOuterEntity = em.create()
        RenderableManager.Builder(1)
            .boundingBox(outerMesh.boundingBox)
            .material(0, materials.ringOuterInstance)
            .geometry(0, outerMesh.primitiveType, outerMesh.vertexBuffer, outerMesh.indexBuffer, 0, outerMesh.indexCount)
            .castShadows(false)
            .receiveShadows(false)
            .build(engine, ringOuterEntity)
        scene.addEntity(ringOuterEntity)

        latticeEntity = em.create()
        RenderableManager.Builder(1)
            .boundingBox(latMesh.boundingBox)
            .material(0, materials.latticeInstance)
            .geometry(0, latMesh.primitiveType, latMesh.vertexBuffer, latMesh.indexBuffer, 0, latMesh.indexCount)
            .castShadows(false)
            .receiveShadows(false)
            .build(engine, latticeEntity)
        scene.addEntity(latticeEntity)

        buildSupplementalParticles(engine, scene, materials)
        // Keep lowNuc reference ready for dynamic LOD swap
        if (!activeLodHigh) {
            swapNucleusMesh(lowNuc)
        }
    }

    private fun buildSupplementalParticles(
        engine: Engine,
        scene: Scene,
        materials: ObsidianMaterialSet,
    ) {
        val pMesh = ObsidianGeometryFactory.buildParticleSwarm(engine, maxParticles = 144)
            .also { particleMesh = it }
        particleEntity = EntityManager.get().create()
        RenderableManager.Builder(1)
            .boundingBox(pMesh.boundingBox)
            .material(0, materials.particleInstance)
            .geometry(0, pMesh.primitiveType, pMesh.vertexBuffer, pMesh.indexBuffer, 0, pMesh.indexCount)
            .castShadows(false)
            .receiveShadows(false)
            .culling(false)
            .build(engine, particleEntity)
        scene.addEntity(particleEntity)
    }

    private fun stepSimulation(dt: Float) {
        val eng = engine ?: return
        val mats = materialSet ?: return

        val baseProfile = NeuralCoreProfiles.forState(coreState)
        val modulatedTarget = NeuralCoreProfiles.applyModulators(
            base = baseProfile,
            envelope = audioEnvelope,
            audioReactivity = audioReactivity,
            reducedMotion = reducedMotion,
        )
        val p = interpolator.step(modulatedTarget, dt)

        phaseTime += dt * (if (reducedMotion) 0.45f else 1.0f)
        innerAngle += p.ringSpeedInner * dt
        midAngle += p.ringSpeedMid * dt
        outerAngle += p.ringSpeedOuter * dt
        latticeAngle += (p.ringSpeedOuter * 0.65f) * dt

        // Spring-return user touch inspection offsets smoothly back toward center
        val decay = exp(-3.5f * dt)
        userYawOffset *= decay
        userPitchOffset *= decay

        val targetDist = when (viewportMode) {
            NeuralCoreViewportMode.HERO -> 3.05f
            NeuralCoreViewportMode.COMPACT_ORB -> 3.65f
            NeuralCoreViewportMode.PAUSED -> 3.25f
        }
        currentCameraDistance += (targetDist - currentCameraDistance) * (1f - exp(-6f * dt))

        camera?.lookAt(
            sin(userYawOffset).toDouble() * currentCameraDistance.toDouble(),
            p.cameraYOffset.toDouble() + sin(userPitchOffset).toDouble() * 1.4,
            cos(userYawOffset).toDouble() * currentCameraDistance.toDouble(),
            0.0,
            p.cameraYOffset.toDouble() * 0.35,
            0.0,
            0.0,
            1.0,
            0.0,
        )

        // Update bloom strength dynamically per state if enabled
        view?.let { activeView ->
            if (activeView.bloomOptions.enabled) {
                activeView.bloomOptions = activeView.bloomOptions.apply {
                    strength = p.bloomStrength
                }
            }
        }

        // Update central dynamic point light color & intensity
        val lm = eng.lightManager
        val pointInst = lm.getInstance(corePointLightEntity)
        if (pointInst != 0) {
            lm.setColor(pointInst, p.primaryColor.r, p.primaryColor.g, p.primaryColor.b)
            lm.setIntensity(pointInst, 75_000f + p.emissiveIntensity * 48_000f)
        }

        // Update shader uniforms
        mats.nucleusInstance.apply {
            setParameter("primaryColor", p.primaryColor.r, p.primaryColor.g, p.primaryColor.b)
            setParameter("secondaryColor", p.secondaryColor.r, p.secondaryColor.g, p.secondaryColor.b)
            setParameter("emissiveStrength", p.emissiveIntensity)
            setParameter("phaseTime", phaseTime)
            setParameter("turbulence", p.vertexTurbulence)
        }

        mats.ringInnerInstance.apply {
            setParameter("primaryColor", p.primaryColor.r, p.primaryColor.g, p.primaryColor.b)
            setParameter("secondaryColor", p.secondaryColor.r, p.secondaryColor.g, p.secondaryColor.b)
            setParameter("emissiveStrength", p.emissiveIntensity * 0.9f)
            setParameter("phaseTime", phaseTime)
        }
        mats.ringMidInstance.apply {
            setParameter("primaryColor", p.secondaryColor.r, p.secondaryColor.g, p.secondaryColor.b)
            setParameter("secondaryColor", p.primaryColor.r, p.primaryColor.g, p.primaryColor.b)
            setParameter("emissiveStrength", p.emissiveIntensity * 0.85f)
            setParameter("phaseTime", phaseTime * 0.82f)
        }
        mats.ringOuterInstance.apply {
            setParameter("primaryColor", p.primaryColor.r, p.primaryColor.g, p.primaryColor.b)
            setParameter("secondaryColor", p.secondaryColor.r, p.secondaryColor.g, p.secondaryColor.b)
            setParameter("emissiveStrength", p.emissiveIntensity * 0.78f)
            setParameter("phaseTime", phaseTime * 0.68f)
        }

        mats.latticeInstance.apply {
            setParameter("primaryColor", p.primaryColor.r, p.primaryColor.g, p.primaryColor.b)
            setParameter("secondaryColor", p.secondaryColor.r, p.secondaryColor.g, p.secondaryColor.b)
            setParameter("opacity", p.latticeOpacity)
            setParameter("phaseTime", phaseTime)
        }

        mats.particleInstance.apply {
            setParameter("primaryColor", p.primaryColor.r, p.primaryColor.g, p.primaryColor.b)
            setParameter("secondaryColor", p.secondaryColor.r, p.secondaryColor.g, p.secondaryColor.b)
            setParameter("opacity", p.particleOpacity)
            setParameter("phaseTime", phaseTime)
            setParameter("spread", p.particleSpread)
        }

        // Apply 3D kinematic transforms via TransformManager
        val tm = eng.transformManager
        val activeNucleus = loadedGlbRig?.nucleusEntity ?: nucleusEntity
        val activeInner = loadedGlbRig?.innerRingEntity ?: ringInnerEntity
        val activeMid = loadedGlbRig?.midRingEntity ?: ringMidEntity
        val activeOuter = loadedGlbRig?.outerRingEntity ?: ringOuterEntity
        val activeLattice = loadedGlbRig?.latticeEntity ?: latticeEntity

        if (activeNucleus != 0) {
            val scale = p.nucleusScale
            val m = Mat4.multiply(
                Mat4.rotationY(innerAngle * 0.35f + userYawOffset * 0.2f),
                Mat4.scale(scale, scale, scale),
            )
            tm.setTransform(tm.getInstance(activeNucleus), m)
        }

        if (activeInner != 0) {
            val s = p.ringAperture
            val m = Mat4.multiply(
                Mat4.rotationEuler(0.42f, innerAngle, 0.18f),
                Mat4.scale(s, s, s),
            )
            tm.setTransform(tm.getInstance(activeInner), m)
        }

        if (activeMid != 0) {
            val s = p.ringAperture
            val m = Mat4.multiply(
                Mat4.rotationEuler(-0.68f, midAngle, 0.55f),
                Mat4.scale(s, s, s),
            )
            tm.setTransform(tm.getInstance(activeMid), m)
        }

        if (activeOuter != 0) {
            val s = p.ringAperture
            val m = Mat4.multiply(
                Mat4.rotationEuler(0.28f, outerAngle, -0.74f),
                Mat4.scale(s, s, s),
            )
            tm.setTransform(tm.getInstance(activeOuter), m)
        }

        if (activeLattice != 0) {
            val s = 0.96f + (p.nucleusScale - 1f) * 0.4f
            val m = Mat4.multiply(
                Mat4.rotationEuler(0.15f, latticeAngle, -0.10f),
                Mat4.scale(s, s, s),
            )
            tm.setTransform(tm.getInstance(activeLattice), m)
        }
    }

    private fun resolveEffectiveQualityTier(): QualityTier {
        if (qualityTier != QualityTier.AUTO) return qualityTier
        return if (thermalThrottled) QualityTier.MEDIUM else QualityTier.HIGH
    }

    private fun applyQualitySettings() {
        val activeView = view ?: return
        val effective = resolveEffectiveQualityTier()

        val wantHighLod: Boolean
        val bloomEnabled: Boolean
        val dynResEnabled: Boolean
        val dynQuality: View.QualityLevel
        val particleFrac: Float

        when (effective) {
            QualityTier.ULTRA -> {
                wantHighLod = true
                bloomEnabled = true
                dynResEnabled = false
                dynQuality = View.QualityLevel.HIGH
                particleFrac = 1.0f
            }
            QualityTier.HIGH -> {
                wantHighLod = true
                bloomEnabled = true
                dynResEnabled = true
                dynQuality = View.QualityLevel.MEDIUM
                particleFrac = 0.85f
            }
            QualityTier.MEDIUM -> {
                wantHighLod = false
                bloomEnabled = false
                dynResEnabled = true
                dynQuality = View.QualityLevel.MEDIUM
                particleFrac = 0.55f
            }
            QualityTier.LOW -> {
                wantHighLod = false
                bloomEnabled = false
                dynResEnabled = true
                dynQuality = View.QualityLevel.LOW
                particleFrac = 0.35f
            }
            QualityTier.AUTO -> {
                wantHighLod = true
                bloomEnabled = true
                dynResEnabled = true
                dynQuality = View.QualityLevel.MEDIUM
                particleFrac = 0.85f
            }
        }

        activeView.bloomOptions = activeView.bloomOptions.apply {
            enabled = bloomEnabled
            strength = interpolator.current.bloomStrength
        }
        activeView.dynamicResolutionOptions = activeView.dynamicResolutionOptions.apply {
            enabled = dynResEnabled
            quality = dynQuality
            minScale = if (effective == QualityTier.LOW) 0.65f else 0.78f
            maxScale = 1.0f
        }

        if (wantHighLod != activeLodHigh) {
            activeLodHigh = wantHighLod
            val mesh = if (wantHighLod) nucleusHighMesh else nucleusLowMesh
            if (mesh != null && nucleusEntity != 0) {
                swapNucleusMesh(mesh)
            }
        }

        if (particleFrac != activeParticleFraction && particleMesh != null && particleEntity != 0) {
            activeParticleFraction = particleFrac
            val eng = engine ?: return
            val pMesh = particleMesh ?: return
            val rm = eng.renderableManager
            val inst = rm.getInstance(particleEntity)
            if (inst != 0) {
                val activeShards = (144 * particleFrac).toInt().coerceIn(24, 144)
                val activeIndices = activeShards * 24
                rm.setGeometryAt(inst, 0, pMesh.primitiveType, pMesh.vertexBuffer, pMesh.indexBuffer, 0, activeIndices)
            }
        }
    }

    private fun swapNucleusMesh(mesh: FilamentMesh) {
        val eng = engine ?: return
        if (nucleusEntity == 0) return
        val rm = eng.renderableManager
        val inst = rm.getInstance(nucleusEntity)
        if (inst != 0) {
            rm.setGeometryAt(inst, 0, mesh.primitiveType, mesh.vertexBuffer, mesh.indexBuffer, 0, mesh.indexCount)
        }
    }

    fun destroy() {
        if (isDestroyed) return
        isDestroyed = true
        pause()

        uiHelper?.detach()
        uiHelper = null

        val eng = engine ?: return
        val scn = scene

        swapChain?.let { eng.destroySwapChain(it) }
        swapChain = null

        val em = EntityManager.get()
        fun destroySceneEntity(entity: Int) {
            if (entity != 0) {
                scn?.removeEntity(entity)
                eng.destroyEntity(entity)
                em.destroy(entity)
            }
        }

        destroySceneEntity(nucleusEntity)
        destroySceneEntity(ringInnerEntity)
        destroySceneEntity(ringMidEntity)
        destroySceneEntity(ringOuterEntity)
        destroySceneEntity(latticeEntity)
        destroySceneEntity(particleEntity)
        destroySceneEntity(keyLightEntity)
        destroySceneEntity(rimLightEntity)
        destroySceneEntity(corePointLightEntity)

        if (scn != null) {
            glbBridge?.destroy(scn)
        }
        glbBridge = null
        loadedGlbRig = null

        nucleusHighMesh?.destroy(eng)
        nucleusLowMesh?.destroy(eng)
        ringInnerMesh?.destroy(eng)
        ringMidMesh?.destroy(eng)
        ringOuterMesh?.destroy(eng)
        latticeMesh?.destroy(eng)
        particleMesh?.destroy(eng)

        materialSet?.destroy(eng)
        materialSet = null

        indirectLight?.let { eng.destroyIndirectLight(it) }
        skybox?.let { eng.destroySkybox(it) }
        camera?.let { eng.destroyCameraComponent(cameraEntity) }
        if (cameraEntity != 0) {
            em.destroy(cameraEntity)
        }
        view?.let { eng.destroyView(it) }
        scn?.let { eng.destroyScene(it) }
        renderer?.let { eng.destroyRenderer(it) }

        eng.destroy()
        engine = null
        renderer = null
        scene = null
        view = null
        camera = null
    }

    private object Mat4 {
        fun scale(sx: Float, sy: Float, sz: Float): FloatArray = floatArrayOf(
            sx, 0f, 0f, 0f,
            0f, sy, 0f, 0f,
            0f, 0f, sz, 0f,
            0f, 0f, 0f, 1f,
        )

        fun rotationY(angleRad: Float): FloatArray {
            val c = cos(angleRad)
            val s = sin(angleRad)
            return floatArrayOf(
                c, 0f, -s, 0f,
                0f, 1f, 0f, 0f,
                s, 0f, c, 0f,
                0f, 0f, 0f, 1f,
            )
        }

        fun rotationEuler(rx: Float, ry: Float, rz: Float): FloatArray {
            val cx = cos(rx); val sx = sin(rx)
            val cy = cos(ry); val sy = sin(ry)
            val cz = cos(rz); val sz = sin(rz)

            val m00 = cy * cz
            val m01 = sx * sy * cz - cx * sz
            val m02 = cx * sy * cz + sx * sz

            val m10 = cy * sz
            val m11 = sx * sy * sz + cx * cz
            val m12 = cx * sy * sz - sx * cz

            val m20 = -sy
            val m21 = sx * cy
            val m22 = cx * cy

            return floatArrayOf(
                m00, m10, m20, 0f,
                m01, m11, m21, 0f,
                m02, m12, m22, 0f,
                0f, 0f, 0f, 1f,
            )
        }

        fun multiply(a: FloatArray, b: FloatArray): FloatArray {
            val out = FloatArray(16)
            for (col in 0 until 4) {
                for (row in 0 until 4) {
                    var sum = 0f
                    for (k in 0 until 4) {
                        sum += a[k * 4 + row] * b[col * 4 + k]
                    }
                    out[col * 4 + row] = sum
                }
            }
            return out
        }
    }
}
