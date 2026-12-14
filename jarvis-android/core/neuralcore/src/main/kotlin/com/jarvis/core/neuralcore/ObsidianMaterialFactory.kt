package com.jarvis.core.neuralcore

import com.google.android.filament.Engine
import com.google.android.filament.Material
import com.google.android.filament.MaterialInstance
import com.google.android.filament.VertexBuffer
import com.google.android.filament.filamat.MaterialBuilder

class ObsidianMaterialSet(
    val nucleusMaterial: Material,
    val nucleusInstance: MaterialInstance,
    val ringMaterial: Material,
    val ringInnerInstance: MaterialInstance,
    val ringMidInstance: MaterialInstance,
    val ringOuterInstance: MaterialInstance,
    val latticeMaterial: Material,
    val latticeInstance: MaterialInstance,
    val particleMaterial: Material,
    val particleInstance: MaterialInstance,
) {
    fun destroy(engine: Engine) {
        engine.destroyMaterialInstance(nucleusInstance)
        engine.destroyMaterialInstance(ringInnerInstance)
        engine.destroyMaterialInstance(ringMidInstance)
        engine.destroyMaterialInstance(ringOuterInstance)
        engine.destroyMaterialInstance(latticeInstance)
        engine.destroyMaterialInstance(particleInstance)

        engine.destroyMaterial(nucleusMaterial)
        engine.destroyMaterial(ringMaterial)
        engine.destroyMaterial(latticeMaterial)
        engine.destroyMaterial(particleMaterial)
    }
}

object ObsidianMaterialFactory {

    fun buildAll(engine: Engine): ObsidianMaterialSet {
        MaterialBuilder.init()
        try {
            val nucleusMat = buildNucleusMaterial(engine)
            val ringMat = buildRingMaterial(engine)
            val latticeMat = buildLatticeMaterial(engine)
            val particleMat = buildParticleMaterial(engine)

            return ObsidianMaterialSet(
                nucleusMaterial = nucleusMat,
                nucleusInstance = nucleusMat.createInstance(),
                ringMaterial = ringMat,
                ringInnerInstance = ringMat.createInstance(),
                ringMidInstance = ringMat.createInstance(),
                ringOuterInstance = ringMat.createInstance(),
                latticeMaterial = latticeMat,
                latticeInstance = latticeMat.createInstance(),
                particleMaterial = particleMat,
                particleInstance = particleMat.createInstance(),
            )
        } finally {
            MaterialBuilder.shutdown()
        }
    }

    private fun buildNucleusMaterial(engine: Engine): Material {
        val pkg = MaterialBuilder()
            .platform(MaterialBuilder.Platform.MOBILE)
            .targetApi(MaterialBuilder.TargetApi.ALL)
            .name("M_Obsidian_Nucleus")
            .shading(MaterialBuilder.Shading.LIT)
            .blending(MaterialBuilder.BlendingMode.OPAQUE)
            .require(VertexBuffer.VertexAttribute.UV0)
            .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "primaryColor")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "secondaryColor")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, "emissiveStrength")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, "phaseTime")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, "turbulence")
            .materialVertex(
                """
                void materialVertex(inout MaterialVertexInputs material) {
                    float3 dir = normalize(getPosition().xyz + float3(0.0001));
                    float t = materialParams.phaseTime;
                    float w1 = sin(dir.x * 7.5 + t * 2.1) * cos(dir.y * 6.5 - t * 1.7);
                    float w2 = sin(dir.z * 9.0 + t * 2.9);
                    float disp = (w1 + w2 * 0.6) * materialParams.turbulence;
                    material.worldPosition.xyz += dir * disp;
                }
                """.trimIndent()
            )
            .material(
                """
                void material(inout MaterialInputs material) {
                    prepareMaterial(material);
                    float3 V = normalize(getWorldViewVector());
                    float3 N = normalize(getWorldNormalVector());
                    float ndotv = clamp(dot(N, V), 0.0, 1.0);
                    float fresnel = pow(1.0 - ndotv, 2.3);

                    float2 uv = getUV0();
                    float t = materialParams.phaseTime;
                    float band = 0.5 + 0.5 * sin(uv.x * 24.0 + uv.y * 12.0 - t * 2.6);
                    float plasma = pow(band, 3.0);

                    float3 coreMix = mix(materialParams.primaryColor, materialParams.secondaryColor, plasma);
                    material.baseColor.rgb = float3(0.02, 0.03, 0.045) + coreMix * 0.14;
                    material.metallic = 0.22;
                    material.roughness = 0.18;
                    material.emissive = float4(coreMix * (0.35 + fresnel * 1.6 + plasma * 0.85) * materialParams.emissiveStrength, 1.0);
                }
                """.trimIndent()
            )
            .build()

        require(pkg.isValid) { "Failed to compile M_Obsidian_Nucleus shader" }
        val buffer = pkg.buffer
        return Material.Builder().payload(buffer, buffer.remaining()).build(engine)
    }

    private fun buildRingMaterial(engine: Engine): Material {
        val pkg = MaterialBuilder()
            .platform(MaterialBuilder.Platform.MOBILE)
            .targetApi(MaterialBuilder.TargetApi.ALL)
            .name("M_Obsidian_GyroRing")
            .shading(MaterialBuilder.Shading.LIT)
            .blending(MaterialBuilder.BlendingMode.OPAQUE)
            .require(VertexBuffer.VertexAttribute.UV0)
            .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "primaryColor")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "secondaryColor")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, "emissiveStrength")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, "phaseTime")
            .material(
                """
                void material(inout MaterialInputs material) {
                    prepareMaterial(material);
                    float2 uv = getUV0();
                    float groove = 1.0 - smoothstep(0.02, 0.09, abs(uv.y - 0.5));
                    float segPulse = 0.55 + 0.45 * sin(uv.x * 37.699 - materialParams.phaseTime * 3.4);
                    float3 channelColor = mix(materialParams.primaryColor, materialParams.secondaryColor, segPulse);

                    material.baseColor.rgb = float3(0.028, 0.034, 0.046);
                    material.metallic = 0.90;
                    material.roughness = mix(0.24, 0.10, groove);
                    material.emissive = float4(channelColor * groove * (0.45 + 0.75 * segPulse) * materialParams.emissiveStrength, 1.0);
                }
                """.trimIndent()
            )
            .build()

        require(pkg.isValid) { "Failed to compile M_Obsidian_GyroRing shader" }
        val buffer = pkg.buffer
        return Material.Builder().payload(buffer, buffer.remaining()).build(engine)
    }

    private fun buildLatticeMaterial(engine: Engine): Material {
        val pkg = MaterialBuilder()
            .platform(MaterialBuilder.Platform.MOBILE)
            .targetApi(MaterialBuilder.TargetApi.ALL)
            .name("M_Obsidian_Lattice")
            .shading(MaterialBuilder.Shading.UNLIT)
            .blending(MaterialBuilder.BlendingMode.TRANSPARENT)
            .doubleSided(true)
            .require(VertexBuffer.VertexAttribute.UV0)
            .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "primaryColor")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "secondaryColor")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, "opacity")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, "phaseTime")
            .material(
                """
                void material(inout MaterialInputs material) {
                    prepareMaterial(material);
                    float2 uv = getUV0();
                    float wave = 0.5 + 0.5 * sin(uv.y * 14.0 - materialParams.phaseTime * 2.4);
                    float3 col = mix(materialParams.primaryColor, materialParams.secondaryColor, wave);
                    float alpha = clamp(materialParams.opacity * (0.45 + 0.55 * wave), 0.0, 1.0);
                    material.baseColor = float4(col * alpha, alpha);
                }
                """.trimIndent()
            )
            .build()

        require(pkg.isValid) { "Failed to compile M_Obsidian_Lattice shader" }
        val buffer = pkg.buffer
        return Material.Builder().payload(buffer, buffer.remaining()).build(engine)
    }

    private fun buildParticleMaterial(engine: Engine): Material {
        val pkg = MaterialBuilder()
            .platform(MaterialBuilder.Platform.MOBILE)
            .targetApi(MaterialBuilder.TargetApi.ALL)
            .name("M_Obsidian_ParticleSwarm")
            .shading(MaterialBuilder.Shading.UNLIT)
            .blending(MaterialBuilder.BlendingMode.TRANSPARENT)
            .doubleSided(true)
            .require(VertexBuffer.VertexAttribute.COLOR)
            .require(VertexBuffer.VertexAttribute.UV0)
            .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "primaryColor")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT3, "secondaryColor")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, "opacity")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, "phaseTime")
            .uniformParameter(MaterialBuilder.UniformType.FLOAT, "spread")
            .materialVertex(
                """
                void materialVertex(inout MaterialVertexInputs material) {
                    float4 meta = getColor();
                    float2 seed = getUV0();
                    float3 baseDir = normalize(meta.xyz);
                    float angle = materialParams.phaseTime * seed.y + meta.w * 6.283185;
                    float c = cos(angle);
                    float s = sin(angle);

                    float3 orbited = float3(
                        baseDir.x * c - baseDir.z * s,
                        baseDir.y + sin(angle * 1.3 + seed.x * 6.0) * 0.14,
                        baseDir.x * s + baseDir.z * c
                    );
                    float radius = seed.x * materialParams.spread;
                    float3 worldPos = orbited * radius + getPosition().xyz;
                    material.worldPosition.xyz = worldPos;
                }
                """.trimIndent()
            )
            .material(
                """
                void material(inout MaterialInputs material) {
                    prepareMaterial(material);
                    float2 seed = getUV0();
                    float pulse = 0.5 + 0.5 * sin(materialParams.phaseTime * 3.0 + seed.x * 12.0);
                    float3 col = mix(materialParams.primaryColor, materialParams.secondaryColor, pulse);
                    float alpha = clamp(materialParams.opacity * (0.55 + 0.45 * pulse), 0.0, 1.0);
                    material.baseColor = float4(col * alpha * 1.4, alpha);
                }
                """.trimIndent()
            )
            .build()

        require(pkg.isValid) { "Failed to compile M_Obsidian_ParticleSwarm shader" }
        val buffer = pkg.buffer
        return Material.Builder().payload(buffer, buffer.remaining()).build(engine)
    }
}
