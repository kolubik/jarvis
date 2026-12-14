package com.jarvis.core.neuralcore

import com.google.android.filament.Box
import com.google.android.filament.Engine
import com.google.android.filament.IndexBuffer
import com.google.android.filament.RenderableManager
import com.google.android.filament.VertexBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class FilamentMesh(
    val vertexBuffer: VertexBuffer,
    val indexBuffer: IndexBuffer,
    val boundingBox: Box,
    val vertexCount: Int,
    val indexCount: Int,
    val primitiveType: RenderableManager.PrimitiveType,
) {
    fun destroy(engine: Engine) {
        engine.destroyVertexBuffer(vertexBuffer)
        engine.destroyIndexBuffer(indexBuffer)
    }
}

object ObsidianGeometryFactory {

    private data class Vec3(val x: Float, val y: Float, val z: Float) {
        operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
        operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
        operator fun times(s: Float) = Vec3(x * s, y * s, z * s)

        fun length(): Float = sqrt(x * x + y * y + z * z)
        fun normalized(): Vec3 {
            val len = length().coerceAtLeast(1e-6f)
            return Vec3(x / len, y / len, z / len)
        }

        fun cross(o: Vec3) = Vec3(
            y * o.z - z * o.y,
            z * o.x - x * o.z,
            x * o.y - y * o.x,
        )
    }

    fun buildIcosphere(
        engine: Engine,
        radius: Float = 0.56f,
        subdivisions: Int = 3,
    ): FilamentMesh {
        val t = ((1.0 + sqrt(5.0)) / 2.0).toFloat()
        val vertices = mutableListOf(
            Vec3(-1f, t, 0f).normalized(),
            Vec3(1f, t, 0f).normalized(),
            Vec3(-1f, -t, 0f).normalized(),
            Vec3(1f, -t, 0f).normalized(),
            Vec3(0f, -1f, t).normalized(),
            Vec3(0f, 1f, t).normalized(),
            Vec3(0f, -1f, -t).normalized(),
            Vec3(0f, 1f, -t).normalized(),
            Vec3(t, 0f, -1f).normalized(),
            Vec3(t, 0f, 1f).normalized(),
            Vec3(-t, 0f, -1f).normalized(),
            Vec3(-t, 0f, 1f).normalized(),
        )

        var faces = mutableListOf(
            intArrayOf(0, 11, 5), intArrayOf(0, 5, 1), intArrayOf(0, 1, 7), intArrayOf(0, 7, 10), intArrayOf(0, 10, 11),
            intArrayOf(1, 5, 9), intArrayOf(5, 11, 4), intArrayOf(11, 10, 2), intArrayOf(10, 7, 6), intArrayOf(7, 1, 8),
            intArrayOf(3, 9, 4), intArrayOf(3, 4, 2), intArrayOf(3, 2, 6), intArrayOf(3, 6, 8), intArrayOf(3, 8, 9),
            intArrayOf(4, 9, 5), intArrayOf(2, 4, 11), intArrayOf(6, 2, 10), intArrayOf(8, 6, 7), intArrayOf(9, 8, 1),
        )

        val midpointCache = HashMap<Long, Int>()
        fun midpoint(i1: Int, i2: Int): Int {
            val minIdx = minOf(i1, i2).toLong()
            val maxIdx = maxOf(i1, i2).toLong()
            val key = (minIdx shl 32) or maxIdx
            midpointCache[key]?.let { return it }
            val mid = ((vertices[i1] + vertices[i2]) * 0.5f).normalized()
            val idx = vertices.size
            vertices.add(mid)
            midpointCache[key] = idx
            return idx
        }

        repeat(subdivisions) {
            val refined = ArrayList<IntArray>(faces.size * 4)
            for (f in faces) {
                val a = midpoint(f[0], f[1])
                val b = midpoint(f[1], f[2])
                val c = midpoint(f[2], f[0])
                refined.add(intArrayOf(f[0], a, c))
                refined.add(intArrayOf(f[1], b, a))
                refined.add(intArrayOf(f[2], c, b))
                refined.add(intArrayOf(a, b, c))
            }
            faces = refined
        }

        val vertexCount = vertices.size
        val indexCount = faces.size * 3

        val posBuffer = ByteBuffer.allocateDirect(vertexCount * 3 * 4).order(ByteOrder.nativeOrder())
        val tanBuffer = ByteBuffer.allocateDirect(vertexCount * 4 * 4).order(ByteOrder.nativeOrder())
        val uvBuffer = ByteBuffer.allocateDirect(vertexCount * 2 * 4).order(ByteOrder.nativeOrder())

        for (v in vertices) {
            val pos = v * radius
            posBuffer.putFloat(pos.x).putFloat(pos.y).putFloat(pos.z)

            val normal = v.normalized()
            val upRef = if (kotlin.math.abs(normal.y) > 0.92f) Vec3(1f, 0f, 0f) else Vec3(0f, 1f, 0f)
            val tangent = upRef.cross(normal).normalized()
            val bitangent = normal.cross(tangent).normalized()
            val q = tbnToQuaternion(tangent, bitangent, normal)
            tanBuffer.putFloat(q[0]).putFloat(q[1]).putFloat(q[2]).putFloat(q[3])

            val u = (atan2(normal.z, normal.x) / (2f * PI.toFloat())) + 0.5f
            val vCoord = (normal.y * 0.5f) + 0.5f
            uvBuffer.putFloat(u).putFloat(vCoord)
        }
        posBuffer.flip()
        tanBuffer.flip()
        uvBuffer.flip()

        val idxBuffer = ByteBuffer.allocateDirect(indexCount * 2).order(ByteOrder.nativeOrder())
        for (f in faces) {
            idxBuffer.putShort(f[0].toShort())
            idxBuffer.putShort(f[1].toShort())
            idxBuffer.putShort(f[2].toShort())
        }
        idxBuffer.flip()

        val vb = VertexBuffer.Builder()
            .vertexCount(vertexCount)
            .bufferCount(3)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .attribute(VertexBuffer.VertexAttribute.UV0, 2, VertexBuffer.AttributeType.FLOAT2, 0, 8)
            .build(engine)
        vb.setBufferAt(engine, 0, posBuffer)
        vb.setBufferAt(engine, 1, tanBuffer)
        vb.setBufferAt(engine, 2, uvBuffer)

        val ib = IndexBuffer.Builder()
            .indexCount(indexCount)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        ib.setBuffer(engine, idxBuffer)

        return FilamentMesh(
            vertexBuffer = vb,
            indexBuffer = ib,
            boundingBox = Box(0f, 0f, 0f, radius, radius, radius),
            vertexCount = vertexCount,
            indexCount = indexCount,
            primitiveType = RenderableManager.PrimitiveType.TRIANGLES,
        )
    }

    /**
     * Builds a beveled machined gyroscopic ring with recessed energy channel UVs.
     */
    fun buildGyroRing(
        engine: Engine,
        majorRadius: Float,
        radialWidth: Float,
        axialHeight: Float,
        radialSegments: Int = 72,
    ): FilamentMesh {
        // Machined octagonal cross-section with a recessed inner energy track
        val profile = listOf(
            floatArrayOf(-radialWidth * 0.50f, -axialHeight * 0.36f, 0.00f),
            floatArrayOf(-radialWidth * 0.34f, -axialHeight * 0.50f, 0.14f),
            floatArrayOf(radialWidth * 0.34f, -axialHeight * 0.50f, 0.28f),
            floatArrayOf(radialWidth * 0.50f, -axialHeight * 0.32f, 0.40f),
            floatArrayOf(radialWidth * 0.42f, -axialHeight * 0.12f, 0.46f),
            floatArrayOf(radialWidth * 0.42f, axialHeight * 0.12f, 0.54f),
            floatArrayOf(radialWidth * 0.50f, axialHeight * 0.32f, 0.60f),
            floatArrayOf(radialWidth * 0.34f, axialHeight * 0.50f, 0.72f),
            floatArrayOf(-radialWidth * 0.34f, axialHeight * 0.50f, 0.86f),
            floatArrayOf(-radialWidth * 0.50f, axialHeight * 0.36f, 1.00f),
        )
        val profileCount = profile.size
        val ringVertCount = (radialSegments + 1) * (profileCount + 1)
        val quadCount = radialSegments * profileCount
        val indexCount = quadCount * 6

        val posBuffer = ByteBuffer.allocateDirect(ringVertCount * 3 * 4).order(ByteOrder.nativeOrder())
        val tanBuffer = ByteBuffer.allocateDirect(ringVertCount * 4 * 4).order(ByteOrder.nativeOrder())
        val uvBuffer = ByteBuffer.allocateDirect(ringVertCount * 2 * 4).order(ByteOrder.nativeOrder())

        for (i in 0..radialSegments) {
            val u = i.toFloat() / radialSegments.toFloat()
            val theta = u * 2f * PI.toFloat()
            val cosT = cos(theta)
            val sinT = sin(theta)

            // Subtle stepped mechanical notch every 45 degrees
            val notch = if (i % (radialSegments / 8).coerceAtLeast(1) == 0) 1.015f else 1.0f
            val tangent = Vec3(-sinT, 0f, cosT).normalized()

            for (j in 0..profileCount) {
                val pCurr = profile[j % profileCount]
                val pPrev = profile[(j - 1 + profileCount) % profileCount]
                val pNext = profile[(j + 1) % profileCount]

                val localR = majorRadius + pCurr[0] * notch
                val localY = pCurr[1]
                val pos = Vec3(localR * cosT, localY, localR * sinT)

                val dr = pNext[0] - pPrev[0]
                val dy = pNext[1] - pPrev[1]
                val bitangent = Vec3(dr * cosT, dy, dr * sinT).normalized()
                val normal = tangent.cross(bitangent).normalized()
                val q = tbnToQuaternion(tangent, bitangent, normal)

                posBuffer.putFloat(pos.x).putFloat(pos.y).putFloat(pos.z)
                tanBuffer.putFloat(q[0]).putFloat(q[1]).putFloat(q[2]).putFloat(q[3])
                uvBuffer.putFloat(u).putFloat(pCurr[2])
            }
        }
        posBuffer.flip()
        tanBuffer.flip()
        uvBuffer.flip()

        val idxBuffer = ByteBuffer.allocateDirect(indexCount * 2).order(ByteOrder.nativeOrder())
        val stride = profileCount + 1
        for (i in 0 until radialSegments) {
            for (j in 0 until profileCount) {
                val a = i * stride + j
                val b = (i + 1) * stride + j
                val c = (i + 1) * stride + (j + 1)
                val d = i * stride + (j + 1)

                idxBuffer.putShort(a.toShort())
                idxBuffer.putShort(b.toShort())
                idxBuffer.putShort(c.toShort())
                idxBuffer.putShort(a.toShort())
                idxBuffer.putShort(c.toShort())
                idxBuffer.putShort(d.toShort())
            }
        }
        idxBuffer.flip()

        val vb = VertexBuffer.Builder()
            .vertexCount(ringVertCount)
            .bufferCount(3)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .attribute(VertexBuffer.VertexAttribute.UV0, 2, VertexBuffer.AttributeType.FLOAT2, 0, 8)
            .build(engine)
        vb.setBufferAt(engine, 0, posBuffer)
        vb.setBufferAt(engine, 1, tanBuffer)
        vb.setBufferAt(engine, 2, uvBuffer)

        val ib = IndexBuffer.Builder()
            .indexCount(indexCount)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        ib.setBuffer(engine, idxBuffer)

        val extent = majorRadius + radialWidth
        return FilamentMesh(
            vertexBuffer = vb,
            indexBuffer = ib,
            boundingBox = Box(0f, 0f, 0f, extent, axialHeight, extent),
            vertexCount = ringVertCount,
            indexCount = indexCount,
            primitiveType = RenderableManager.PrimitiveType.TRIANGLES,
        )
    }

    /**
     * Builds an outer spherical geodesic line lattice for holographic containment.
     */
    fun buildGeodesicLattice(
        engine: Engine,
        radius: Float = 0.86f,
        subdivisions: Int = 2,
    ): FilamentMesh {
        val t = ((1.0 + sqrt(5.0)) / 2.0).toFloat()
        val vertices = mutableListOf(
            Vec3(-1f, t, 0f).normalized(),
            Vec3(1f, t, 0f).normalized(),
            Vec3(-1f, -t, 0f).normalized(),
            Vec3(1f, -t, 0f).normalized(),
            Vec3(0f, -1f, t).normalized(),
            Vec3(0f, 1f, t).normalized(),
            Vec3(0f, -1f, -t).normalized(),
            Vec3(0f, 1f, -t).normalized(),
            Vec3(t, 0f, -1f).normalized(),
            Vec3(t, 0f, 1f).normalized(),
            Vec3(-t, 0f, -1f).normalized(),
            Vec3(-t, 0f, 1f).normalized(),
        )
        var faces = mutableListOf(
            intArrayOf(0, 11, 5), intArrayOf(0, 5, 1), intArrayOf(0, 1, 7), intArrayOf(0, 7, 10), intArrayOf(0, 10, 11),
            intArrayOf(1, 5, 9), intArrayOf(5, 11, 4), intArrayOf(11, 10, 2), intArrayOf(10, 7, 6), intArrayOf(7, 1, 8),
            intArrayOf(3, 9, 4), intArrayOf(3, 4, 2), intArrayOf(3, 2, 6), intArrayOf(3, 6, 8), intArrayOf(3, 8, 9),
            intArrayOf(4, 9, 5), intArrayOf(2, 4, 11), intArrayOf(6, 2, 10), intArrayOf(8, 6, 7), intArrayOf(9, 8, 1),
        )

        val midpointCache = HashMap<Long, Int>()
        fun midpoint(i1: Int, i2: Int): Int {
            val minIdx = minOf(i1, i2).toLong()
            val maxIdx = maxOf(i1, i2).toLong()
            val key = (minIdx shl 32) or maxIdx
            midpointCache[key]?.let { return it }
            val mid = ((vertices[i1] + vertices[i2]) * 0.5f).normalized()
            val idx = vertices.size
            vertices.add(mid)
            midpointCache[key] = idx
            return idx
        }

        repeat(subdivisions) {
            val refined = ArrayList<IntArray>(faces.size * 4)
            for (f in faces) {
                val a = midpoint(f[0], f[1])
                val b = midpoint(f[1], f[2])
                val c = midpoint(f[2], f[0])
                refined.add(intArrayOf(f[0], a, c))
                refined.add(intArrayOf(f[1], b, a))
                refined.add(intArrayOf(f[2], c, b))
                refined.add(intArrayOf(a, b, c))
            }
            faces = refined
        }

        val edgeSet = LinkedHashSet<Long>()
        fun addEdge(a: Int, b: Int) {
            val lo = minOf(a, b).toLong()
            val hi = maxOf(a, b).toLong()
            edgeSet.add((lo shl 32) or hi)
        }
        for (f in faces) {
            addEdge(f[0], f[1])
            addEdge(f[1], f[2])
            addEdge(f[2], f[0])
        }

        val vertexCount = vertices.size
        val indexCount = edgeSet.size * 2

        val posBuffer = ByteBuffer.allocateDirect(vertexCount * 3 * 4).order(ByteOrder.nativeOrder())
        val uvBuffer = ByteBuffer.allocateDirect(vertexCount * 2 * 4).order(ByteOrder.nativeOrder())
        for (v in vertices) {
            val p = v * radius
            posBuffer.putFloat(p.x).putFloat(p.y).putFloat(p.z)
            uvBuffer.putFloat((atan2(v.z, v.x) / (2f * PI.toFloat())) + 0.5f).putFloat(v.y * 0.5f + 0.5f)
        }
        posBuffer.flip()
        uvBuffer.flip()

        val idxBuffer = ByteBuffer.allocateDirect(indexCount * 2).order(ByteOrder.nativeOrder())
        for (edge in edgeSet) {
            val a = (edge shr 32).toInt()
            val b = (edge and 0xFFFF_FFFFL).toInt()
            idxBuffer.putShort(a.toShort())
            idxBuffer.putShort(b.toShort())
        }
        idxBuffer.flip()

        val vb = VertexBuffer.Builder()
            .vertexCount(vertexCount)
            .bufferCount(2)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.UV0, 1, VertexBuffer.AttributeType.FLOAT2, 0, 8)
            .build(engine)
        vb.setBufferAt(engine, 0, posBuffer)
        vb.setBufferAt(engine, 1, uvBuffer)

        val ib = IndexBuffer.Builder()
            .indexCount(indexCount)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        ib.setBuffer(engine, idxBuffer)

        return FilamentMesh(
            vertexBuffer = vb,
            indexBuffer = ib,
            boundingBox = Box(0f, 0f, 0f, radius, radius, radius),
            vertexCount = vertexCount,
            indexCount = indexCount,
            primitiveType = RenderableManager.PrimitiveType.LINES,
        )
    }

    /**
     * Builds a single-draw-call GPU-animated particle swarm of 3D octahedral shards.
     * POSITION = local shard vertex offset; COLOR = (orbitDir.x, orbitDir.y, orbitDir.z, phase);
     * UV0 = (radiusFactor, orbitSpeedFactor).
     */
    fun buildParticleSwarm(
        engine: Engine,
        maxParticles: Int = 144,
    ): FilamentMesh {
        val shardLocal = arrayOf(
            Vec3(0f, 0.024f, 0f),
            Vec3(0.017f, 0f, 0f),
            Vec3(0f, 0f, 0.017f),
            Vec3(-0.017f, 0f, 0f),
            Vec3(0f, 0f, -0.017f),
            Vec3(0f, -0.024f, 0f),
        )
        val shardIndices = intArrayOf(
            0, 1, 2, 0, 2, 3, 0, 3, 4, 0, 4, 1,
            5, 2, 1, 5, 3, 2, 5, 4, 3, 5, 1, 4,
        )

        val vertexCount = maxParticles * shardLocal.size
        val indexCount = maxParticles * shardIndices.size

        val posBuffer = ByteBuffer.allocateDirect(vertexCount * 3 * 4).order(ByteOrder.nativeOrder())
        val colorBuffer = ByteBuffer.allocateDirect(vertexCount * 4 * 4).order(ByteOrder.nativeOrder())
        val uvBuffer = ByteBuffer.allocateDirect(vertexCount * 2 * 4).order(ByteOrder.nativeOrder())
        val idxBuffer = ByteBuffer.allocateDirect(indexCount * 2).order(ByteOrder.nativeOrder())

        val goldenAngle = 2.3999632f
        for (p in 0 until maxParticles) {
            val t = (p + 0.5f) / maxParticles.toFloat()
            val y = 1f - 2f * t
            val rPlane = sqrt((1f - y * y).coerceAtLeast(0f))
            val phi = p * goldenAngle
            val dirX = cos(phi) * rPlane
            val dirZ = sin(phi) * rPlane
            val phase = (p % 17) / 17f
            val radiusSeed = 0.92f + ((p * 37) % 100) / 100f * 0.58f
            val speedSeed = 0.65f + ((p * 53) % 100) / 100f * 0.85f
            val sizeScale = 0.65f + ((p * 19) % 100) / 100f * 0.65f

            val baseVertex = p * shardLocal.size
            for (local in shardLocal) {
                posBuffer.putFloat(local.x * sizeScale)
                posBuffer.putFloat(local.y * sizeScale)
                posBuffer.putFloat(local.z * sizeScale)

                colorBuffer.putFloat(dirX)
                colorBuffer.putFloat(y)
                colorBuffer.putFloat(dirZ)
                colorBuffer.putFloat(phase)

                uvBuffer.putFloat(radiusSeed)
                uvBuffer.putFloat(speedSeed)
            }
            for (idx in shardIndices) {
                idxBuffer.putShort((baseVertex + idx).toShort())
            }
        }
        posBuffer.flip()
        colorBuffer.flip()
        uvBuffer.flip()
        idxBuffer.flip()

        val vb = VertexBuffer.Builder()
            .vertexCount(vertexCount)
            .bufferCount(3)
            .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3, 0, 12)
            .attribute(VertexBuffer.VertexAttribute.COLOR, 1, VertexBuffer.AttributeType.FLOAT4, 0, 16)
            .attribute(VertexBuffer.VertexAttribute.UV0, 2, VertexBuffer.AttributeType.FLOAT2, 0, 8)
            .build(engine)
        vb.setBufferAt(engine, 0, posBuffer)
        vb.setBufferAt(engine, 1, colorBuffer)
        vb.setBufferAt(engine, 2, uvBuffer)

        val ib = IndexBuffer.Builder()
            .indexCount(indexCount)
            .bufferType(IndexBuffer.Builder.IndexType.USHORT)
            .build(engine)
        ib.setBuffer(engine, idxBuffer)

        return FilamentMesh(
            vertexBuffer = vb,
            indexBuffer = ib,
            boundingBox = Box(0f, 0f, 0f, 2.2f, 2.2f, 2.2f),
            vertexCount = vertexCount,
            indexCount = indexCount,
            primitiveType = RenderableManager.PrimitiveType.TRIANGLES,
        )
    }

    private fun tbnToQuaternion(t: Vec3, b: Vec3, n: Vec3): FloatArray {
        val m00 = t.x; val m01 = b.x; val m02 = n.x
        val m10 = t.y; val m11 = b.y; val m12 = n.y
        val m20 = t.z; val m21 = b.z; val m22 = n.z

        val trace = m00 + m11 + m22
        var qx: Float
        var qy: Float
        var qz: Float
        var qw: Float
        if (trace > 0f) {
            val s = sqrt(trace + 1.0f) * 2f
            qw = 0.25f * s
            qx = (m21 - m12) / s
            qy = (m02 - m20) / s
            qz = (m10 - m01) / s
        } else if (m00 > m11 && m00 > m22) {
            val s = sqrt(1.0f + m00 - m11 - m22) * 2f
            qw = (m21 - m12) / s
            qx = 0.25f * s
            qy = (m01 + m10) / s
            qz = (m02 + m20) / s
        } else if (m11 > m22) {
            val s = sqrt(1.0f + m11 - m00 - m22) * 2f
            qw = (m02 - m20) / s
            qx = (m01 + m10) / s
            qy = 0.25f * s
            qz = (m12 + m21) / s
        } else {
            val s = sqrt(1.0f + m22 - m00 - m11) * 2f
            qw = (m10 - m01) / s
            qx = (m02 + m20) / s
            qy = (m12 + m21) / s
            qz = 0.25f * s
        }
        val len = sqrt(qx * qx + qy * qy + qz * qz + qw * qw).coerceAtLeast(1e-6f)
        return floatArrayOf(qx / len, qy / len, qz / len, qw / len)
    }
}
