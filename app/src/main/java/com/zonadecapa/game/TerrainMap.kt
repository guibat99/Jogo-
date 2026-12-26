package com.zonadecapa.game

import android.content.Context
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class ObstacleBox(
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float,
    val minZ: Float,
    val maxZ: Float,
    val kind: String = "wall"
)

data class LandmarkPoint(val x: Float, val z: Float)
data class LandmarkRect(val x: Float, val z: Float, val w: Float, val d: Float)
data class LandmarkCircle(val x: Float, val z: Float, val r: Float)

/**
 * Synchronized 1:1 physics & heightfield blueprint for `models/bermuda_arena.glb`.
 * Loaded directly from `models/bermuda_data.json` with the exact analytic terrain formula
 * used by the GLB generator — guarantees grounded characters, accurate raycasts, and zero drift.
 */
class TerrainMap private constructor(
    val worldHalfExtent: Float,
    val playableRadius: Float,
    val waterLevel: Float,
    val obstacles: List<ObstacleBox>,
    val houses: List<LandmarkPoint>,
    val factory: LandmarkRect,
    val clockTower: LandmarkCircle,
    val bridge: LandmarkRect,
    val trainingSpawn: LandmarkPoint,
    val trainingTargets: List<LandmarkPoint>
) {
    fun sampleHeight(x: Float, z: Float): Float {
        var h = analyticIslandHeight(x, z)

        // Clock Tower paved concrete plaza: box center y=-0.02, sy=0.22 -> top = 0.09f
        if (abs(x) <= 21.0f && abs(z) <= 21.0f) {
            h = max(h, 0.09f)
        }
        // Paved N/S cross roads: box center y=0.02, sy=0.16 -> top = 0.10f
        if (abs(x) <= 3.8f && abs(z) <= 89.0f && abs(z) >= 19.0f) {
            h = max(h, 0.10f)
        }
        // Paved E/W cross roads: box center y=0.02, sy=0.16 -> top = 0.10f
        if (abs(z) <= 3.8f && abs(x) <= 89.0f && abs(x) >= 19.0f) {
            h = max(h, 0.10f)
        }
        // Factory concrete pad: center (0, -60), 44x30, top = fy + 0.175f
        if (abs(x) <= factory.w * 0.5f && abs(z - factory.z) <= factory.d * 0.5f) {
            val fy = analyticIslandHeight(factory.x, factory.z)
            h = max(h, fy + 0.175f)
        }
        // Stone bridge deck crossing southern cove: center (32, 74), 24x7.4, y=0.25 + 0.3 = 0.55f
        if (abs(x - bridge.x) <= bridge.w * 0.5f && abs(z - bridge.z) <= bridge.d * 0.5f) {
            h = max(h, 0.55f)
        }
        return h
    }

    fun clampToIsland(x: Float, z: Float): Pair<Float, Float> {
        val dist = sqrt(x * x + z * z)
        return if (dist > playableRadius && dist > 0.001f) {
            val s = playableRadius / dist
            Pair(x * s, z * s)
        } else {
            Pair(x, z)
        }
    }

    fun resolveMovement(x: Float, z: Float, radius: Float, glooWalls: List<GlooWallInstance>): Pair<Float, Float> {
        var nx = x
        var nz = z

        for (i in obstacles.indices) {
            val b = obstacles[i]
            val closestX = nx.coerceIn(b.minX, b.maxX)
            val closestZ = nz.coerceIn(b.minZ, b.maxZ)
            val dx = nx - closestX
            val dz = nz - closestZ
            val distSq = dx * dx + dz * dz
            if (distSq < radius * radius) {
                val groundY = sampleHeight(nx, nz)
                if (b.maxY > groundY + 0.85f && b.minY < groundY + 2.0f) {
                    if (distSq > 1e-6f) {
                        val dist = sqrt(distSq)
                        val push = radius - dist
                        nx += (dx / dist) * push
                        nz += (dz / dist) * push
                    } else {
                        val dl = abs(nx - b.minX)
                        val dr = abs(b.maxX - nx)
                        val dt = abs(nz - b.minZ)
                        val db = abs(b.maxZ - nz)
                        when (minOf(dl, dr, dt, db)) {
                            dl -> nx = b.minX - radius
                            dr -> nx = b.maxX + radius
                            dt -> nz = b.minZ - radius
                            else -> nz = b.maxZ + radius
                        }
                    }
                }
            }
        }

        for (i in glooWalls.indices) {
            val g = glooWalls[i]
            val rad = Math.toRadians(g.yawDeg.toDouble())
            val cosY = cos(rad).toFloat()
            val sinY = sin(rad).toFloat()
            val dx = nx - g.x
            val dz = nz - g.z
            val lx = dx * cosY - dz * sinY
            val lz = dx * sinY + dz * cosY
            val hw = g.width * 0.5f + radius
            val ht = g.thickness * 0.5f + radius
            if (abs(lx) < hw && abs(lz) < ht) {
                val overlapZ = ht - abs(lz)
                val overlapX = hw - abs(lx)
                var nlx = lx
                var nlz = lz
                if (overlapZ < overlapX) {
                    nlz += if (lz >= 0f) overlapZ else -overlapZ
                } else {
                    nlx += if (lx >= 0f) overlapX else -overlapX
                }
                nx = g.x + nlx * cosY + nlz * sinY
                nz = g.z - nlx * sinY + nlz * cosY
            }
        }

        return clampToIsland(nx, nz)
    }

    fun hasLineOfSight(
        ax: Float, ay: Float, az: Float,
        bx: Float, by: Float, bz: Float
    ): Boolean {
        val dx = bx - ax
        val dy = by - ay
        val dz = bz - az
        val dist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(0.01f)
        val hit = raycastBlocking(ax, ay, az, dx / dist, dy / dist, dz / dist, dist)
        return hit >= dist - 0.8f
    }

    fun raycastBlocking(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        maxDist: Float
    ): Float {
        var best = maxDist
        for (i in obstacles.indices) {
            val t = intersectRayAabb(ox, oy, oz, dx, dy, dz, obstacles[i], best)
            if (t != null && t < best) best = t
        }
        val step = 1.6f
        var t = step
        while (t < best) {
            val px = ox + dx * t
            val py = oy + dy * t
            val pz = oz + dz * t
            if (py < sampleHeight(px, pz)) {
                best = t
                break
            }
            t += step
        }
        return best
    }

    fun isPointClear(x: Float, z: Float, margin: Float = 1.2f): Boolean {
        if (sqrt(x * x + z * z) > playableRadius - margin) return false
        val gy = sampleHeight(x, z)
        if (gy < waterLevel + 0.25f) return false
        for (i in obstacles.indices) {
            val b = obstacles[i]
            if (x > b.minX - margin && x < b.maxX + margin &&
                z > b.minZ - margin && z < b.maxZ + margin &&
                b.maxY > gy + 0.85f && b.minY < gy + 2.0f
            ) {
                return false
            }
        }
        return true
    }

    private fun intersectRayAabb(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        b: ObstacleBox,
        maxT: Float
    ): Float? {
        var tMin = 0.05f
        var tMax = maxT
        if (abs(dx) < 1e-6f) {
            if (ox < b.minX || ox > b.maxX) return null
        } else {
            val inv = 1f / dx
            var t1 = (b.minX - ox) * inv
            var t2 = (b.maxX - ox) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1); tMax = min(tMax, t2)
            if (tMin > tMax) return null
        }
        if (abs(dy) < 1e-6f) {
            if (oy < b.minY || oy > b.maxY) return null
        } else {
            val inv = 1f / dy
            var t1 = (b.minY - oy) * inv
            var t2 = (b.maxY - oy) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1); tMax = min(tMax, t2)
            if (tMin > tMax) return null
        }
        if (abs(dz) < 1e-6f) {
            if (oz < b.minZ || oz > b.maxZ) return null
        } else {
            val inv = 1f / dz
            var t1 = (b.minZ - oz) * inv
            var t2 = (b.maxZ - oz) * inv
            if (t1 > t2) { val tmp = t1; t1 = t2; t2 = tmp }
            tMin = max(tMin, t1); tMax = min(tMax, t2)
            if (tMin > tMax) return null
        }
        return if (tMin in 0.05f..maxT) tMin else null
    }

    companion object {
        const val PLAYABLE_RADIUS_DEFAULT = 100f

        private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
            val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        /**
         * Mirrors `island_height(x, z)` in `bermuda_arena.glb` exactly!
         */
        fun analyticIslandHeight(x: Float, z: Float): Float {
            val r = sqrt(x * x + z * z)
            val plazaFlat = 1f - smoothstep(20f, 34f, r)
            val roadFlatN = if (abs(z) < 92f) 1f - smoothstep(5.5f, 11f, abs(x)) else 0f
            val roadFlatE = if (abs(x) < 92f) 1f - smoothstep(5.5f, 11f, abs(z)) else 0f
            val roadFlat = max(roadFlatN, roadFlatE)

            val facDx = max(0f, abs(x) - 24f)
            val facDz = max(0f, abs(z + 60f) - 18f)
            val facFlat = 1f - smoothstep(0f, 12f, sqrt(facDx * facDx + facDz * facDz))

            val flatMask = max(plazaFlat, max(roadFlat, facFlat))

            val hills = (
                sin(x * 0.042f + 0.4f) * cos(z * 0.038f - 0.3f) * 2.1f +
                    sin((x - z) * 0.068f) * 0.85f +
                    1.1f
                )
            var h = max(0f, hills) * (1f - flatMask)

            val shore = smoothstep(94f, 119f, r)
            h = h * (1f - shore) + (-1.2f) * shore

            if (z > 58f && z < 92f && abs(x) > 10f && x < 54f) {
                val coveX = 1f - smoothstep(12f, 22f, abs(x - 32f))
                val coveZ = 1f - smoothstep(7f, 14f, abs(z - 74f))
                h -= 1.3f * coveX * coveZ
            }
            return h
        }

        fun loadFromAssets(context: Context): TerrainMap {
            return try {
                val text = context.assets.open("models/bermuda_data.json").bufferedReader().use { it.readText() }
                parseJson(JSONObject(text))
            } catch (_: Throwable) {
                defaultFallback()
            }
        }

        private fun parseJson(root: JSONObject): TerrainMap {
            val obstacles = mutableListOf<ObstacleBox>()
            val obsArr = root.optJSONArray("obstacles")
            if (obsArr != null) {
                for (i in 0 until obsArr.length()) {
                    val o = obsArr.getJSONObject(i)
                    obstacles += ObstacleBox(
                        minX = o.getDouble("minX").toFloat(),
                        maxX = o.getDouble("maxX").toFloat(),
                        minY = o.getDouble("minY").toFloat(),
                        maxY = o.getDouble("maxY").toFloat(),
                        minZ = o.getDouble("minZ").toFloat(),
                        maxZ = o.getDouble("maxZ").toFloat(),
                        kind = o.optString("kind", "wall")
                    )
                }
            }

            val houses = mutableListOf<LandmarkPoint>()
            val hArr = root.optJSONArray("houses")
            if (hArr != null) {
                for (i in 0 until hArr.length()) {
                    val h = hArr.getJSONObject(i)
                    houses += LandmarkPoint(h.getDouble("x").toFloat(), h.getDouble("z").toFloat())
                }
            }

            val fObj = root.optJSONObject("factory")
            val factory = if (fObj != null) {
                LandmarkRect(
                    fObj.getDouble("x").toFloat(),
                    fObj.getDouble("z").toFloat(),
                    fObj.getDouble("w").toFloat(),
                    fObj.getDouble("d").toFloat()
                )
            } else LandmarkRect(0f, -60f, 44f, 30f)

            val ctObj = root.optJSONObject("clockTower")
            val clockTower = if (ctObj != null) {
                LandmarkCircle(
                    ctObj.getDouble("x").toFloat(),
                    ctObj.getDouble("z").toFloat(),
                    ctObj.getDouble("r").toFloat()
                )
            } else LandmarkCircle(0f, 0f, 21f)

            val brObj = root.optJSONObject("bridge")
            val bridge = if (brObj != null) {
                LandmarkRect(
                    brObj.getDouble("x").toFloat(),
                    brObj.getDouble("z").toFloat(),
                    brObj.getDouble("w").toFloat(),
                    brObj.getDouble("d").toFloat()
                )
            } else LandmarkRect(32f, 74f, 24f, 7.4f)

            val tsObj = root.optJSONObject("trainingSpawn")
            val trainingSpawn = if (tsObj != null) {
                LandmarkPoint(tsObj.getDouble("x").toFloat(), tsObj.getDouble("z").toFloat())
            } else LandmarkPoint(0f, 28f)

            val targets = mutableListOf<LandmarkPoint>()
            val tArr = root.optJSONArray("trainingTargets")
            if (tArr != null) {
                for (i in 0 until tArr.length()) {
                    val t = tArr.getJSONObject(i)
                    targets += LandmarkPoint(t.getDouble("x").toFloat(), t.getDouble("z").toFloat())
                }
            }

            return TerrainMap(
                worldHalfExtent = root.optDouble("worldHalfExtent", 122.0).toFloat(),
                playableRadius = root.optDouble("playableRadius", PLAYABLE_RADIUS_DEFAULT.toDouble()).toFloat(),
                waterLevel = root.optDouble("waterLevel", -0.35).toFloat(),
                obstacles = obstacles,
                houses = houses,
                factory = factory,
                clockTower = clockTower,
                bridge = bridge,
                trainingSpawn = trainingSpawn,
                trainingTargets = targets
            )
        }

        private fun defaultFallback(): TerrainMap = TerrainMap(
            worldHalfExtent = 122f,
            playableRadius = PLAYABLE_RADIUS_DEFAULT,
            waterLevel = -0.35f,
            obstacles = emptyList(),
            houses = emptyList(),
            factory = LandmarkRect(0f, -60f, 44f, 30f),
            clockTower = LandmarkCircle(0f, 0f, 21f),
            bridge = LandmarkRect(32f, 74f, 24f, 7.4f),
            trainingSpawn = LandmarkPoint(0f, 28f),
            trainingTargets = listOf(
                LandmarkPoint(-11f, 11f),
                LandmarkPoint(0f, 9f),
                LandmarkPoint(11f, 11f),
                LandmarkPoint(-18f, -6f),
                LandmarkPoint(18f, -6f)
            )
        )
    }
}
