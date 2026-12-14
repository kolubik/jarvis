package com.jarvis.core.neuralcore

import android.content.Context
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Scene
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.Gltfio
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import java.nio.ByteBuffer

data class LoadedGlbRig(
    val asset: FilamentAsset,
    val nucleusEntity: Int?,
    val innerRingEntity: Int?,
    val midRingEntity: Int?,
    val outerRingEntity: Int?,
    val latticeEntity: Int?,
)

class GlbAssetLoaderBridge(private val engine: Engine) {

    private var materialProvider: UbershaderProvider? = null
    private var assetLoader: AssetLoader? = null
    private var resourceLoader: ResourceLoader? = null
    private var activeAsset: FilamentAsset? = null

    fun tryLoadBundledCore(context: Context, scene: Scene): LoadedGlbRig? {
        val bytes = runCatching {
            context.assets.open(DEFAULT_GLB_ASSET_PATH).use { it.readBytes() }
        }.getOrNull() ?: return null

        if (bytes.isEmpty()) return null

        Gltfio.init()
        val provider = UbershaderProvider(engine).also { materialProvider = it }
        val loader = AssetLoader(engine, provider, EntityManager.get()).also { assetLoader = it }
        val resLoader = ResourceLoader(engine).also { resourceLoader = it }

        val buffer = ByteBuffer.allocateDirect(bytes.size).apply {
            put(bytes)
            flip()
        }
        val asset = loader.createAsset(buffer) ?: return null
        resLoader.loadResources(asset)
        asset.releaseSourceData()
        scene.addEntities(asset.entities)
        activeAsset = asset

        return LoadedGlbRig(
            asset = asset,
            nucleusEntity = asset.getFirstEntityByName("Nucleus_Core").takeIf { it != 0 },
            innerRingEntity = asset.getFirstEntityByName("Gyro_Ring_Inner").takeIf { it != 0 },
            midRingEntity = asset.getFirstEntityByName("Gyro_Ring_Mid").takeIf { it != 0 },
            outerRingEntity = asset.getFirstEntityByName("Gyro_Ring_Outer").takeIf { it != 0 },
            latticeEntity = asset.getFirstEntityByName("Lattice_Shell").takeIf { it != 0 },
        )
    }

    fun destroy(scene: Scene) {
        activeAsset?.let { asset ->
            scene.removeEntities(asset.entities)
            assetLoader?.destroyAsset(asset)
        }
        activeAsset = null
        resourceLoader?.destroy()
        resourceLoader = null
        assetLoader?.destroy()
        assetLoader = null
        materialProvider?.destroy()
        materialProvider = null
    }

    companion object {
        const val DEFAULT_GLB_ASSET_PATH = "models/neural_core.glb"
    }
}
