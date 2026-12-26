package com.zonadecapa.game

import android.content.Context
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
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

data class MapSector(
    val name: String,
    val x: Float,
    val z: Float,
    val radius: Float,
    val accentHex: Long = 0xFFFF9E00
)

/**
 * 400x area-expanded Bermuda Island map (`worldHalfExtent = 2400m`, `playableRadius = 2000m`,
 * literally 20x wider on X and 20x wider on Z = 400x the original ~240m arena area!).
 *
 * Preserves the exact high-detail Clock Tower / Factory center from `bermuda_data.json`
 * while adding 9 named Free Fire-style sectors across the massive island with
 * deterministic synced cover structures so physics, raycasts, bots, and 3D rendering align 1:1.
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
    val trainingTargets: List<LandmarkPoint>,
    val sectors: List<MapSector>
) {
    fun sampleHeight(x: Float, z: Float): Float {
        var h = analyticIslandHeight(x, z)

        // Central Clock Tower paved concrete plaza (high-detail GLB sits at origin)
        if (abs(x) <= 21.0f && abs(z) <= 21.0f) {
            h = max(h, 0.09f)
        }
        // Central cross roads
        if (abs(x) <= 3.8f && abs(z) <= 89.0f && abs(z) >= 19.0f) {
            h = max(h, 0.10f)
        }
        if (abs(z) <= 3.8f && abs(x) <= 89.0f && abs(x) >= 19.0f) {
            h = max(h, 0.10f)
        }
        // Central Factory concrete pad
        if (abs(x) <= factory.w * 0.5f && abs(z - factory.z) <= factory.d * 0.5f) {
            val fy = analyticIslandHeight(factory.x, factory.z)
            h = max(h, fy + 0.175f)
        }
        // Southern cove stone bridge
        if (abs(x - bridge.x) <= bridge.w * 0.5f && abs(z - bridge.z) <= bridge.d * 0.5f) {
            h = max(h, 0.55f)
        }
        return h
    }

    fun sectorNameAt(x: Float, z: Float): String {
        var best = sectors.firstOrNull() ?: return "Torre do Relógio"
        var bestDist = hypot(x - best.x, z - best.z)
        for (i in 1 until sectors.size) {
            val s = sectors[i]
            val d = hypot(x - s.x, z - s.z)
            if (d < bestDist) {
                bestDist = d
                best = s
            }
        }
        return best.name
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
        val groundY = sampleHeight(nx, nz)

        for (i in obstacles.indices) {
            val b = obstacles[i]
            // Fast spatial reject for huge 400x world
            if (nx < b.minX - radius || nx > b.maxX + radius || nz < b.minZ - radius || nz > b.maxZ + radius) {
                continue
            }
            val closestX = nx.coerceIn(b.minX, b.maxX)
            val closestZ = nz.coerceIn(b.minZ, b.maxZ)
            val dx = nx - closestX
            val dz = nz - closestZ
            val distSq = dx * dx + dz * dz
            if (distSq < radius * radius) {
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
            if (abs(nx - g.x) > 5f || abs(nz - g.z) > 5f) continue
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
        val rayMinX = min(ox, ox + dx * maxDist) - 1f
        val rayMaxX = max(ox, ox + dx * maxDist) + 1f
        val rayMinZ = min(oz, oz + dz * maxDist) - 1f
        val rayMaxZ = max(oz, oz + dz * maxDist) + 1f

        for (i in obstacles.indices) {
            val b = obstacles[i]
            if (b.maxX < rayMinX || b.minX > rayMaxX || b.maxZ < rayMinZ || b.minZ > rayMaxZ) continue
            val t = intersectRayAabb(ox, oy, oz, dx, dy, dz, b, best)
            if (t != null && t < best) best = t
        }
        val step = if (maxDist > 120f) 4.0f else 1.8f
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
        // 20x linear on X and Z = 400x total island area!
        const val AREA_LINEAR_SCALE = 20f
        const val WORLD_HALF_EXTENT_400X = 2400f
        const val PLAYABLE_RADIUS_400X = 2000f

        val DEFAULT_SECTORS: List<MapSector> = listOf(
            MapSector("Torre do Relógio", 0f, 0f, 140f, 0xFFFF7A00),
            MapSector("Fábrica", 0f, -680f, 220f, 0xFFFFA033),
            MapSector("Pico", 760f, -420f, 240f, 0xFFFF4D4D),
            MapSector("Pochinok", -780f, 260f, 210f, 0xFF39D98A),
            MapSector("Usina", 980f, 640f, 220f, 0xFF00D4FF),
            MapSector("Bimasakti", -420f, -1080f, 220f, 0xFFFFB703),
            MapSector("Katulistiwa", -1180f, -380f, 200f, 0xFF8BE9FD),
            MapSector("Rim Nam", 480f, 1180f, 210f, 0xFF50FA7B),
            MapSector("Sentosa", -940f, 1120f, 200f, 0xFFBD93F9)
        )

        private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
            val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }

        /**
         * Analytic heightfield across the 4.8km × 4.8km (400x area) island:
         * - Keeps the exact original Bermuda center within radius <= 110m so `bermuda_arena.glb` sits flush!
         * - Smoothly transitions into vast rolling hills, valleys, and beaches out to radius 2000m.
         */
        fun analyticIslandHeight(x: Float, z: Float): Float {
            val r = sqrt(x * x + z * z)
            if (r <= 112f) {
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
                if (z > 58f && z < 92f && abs(x) > 10f && x < 54f) {
                    val coveX = 1f - smoothstep(12f, 22f, abs(x - 32f))
                    val coveZ = 1f - smoothstep(7f, 14f, abs(z - 74f))
                    h -= 1.3f * coveX * coveZ
                }
                return h
            }

            // Smooth outer 400x macro island terrain with rolling ridges and sector plateaus
            val blendIn = smoothstep(112f, 185f, r)
            val macroHills = (
                sin(x * 0.0042f + 0.3f) * cos(z * 0.0038f - 0.2f) * 9.5f +
                    sin((x - z) * 0.0068f) * 4.2f +
                    cos((x + z) * 0.011f) * 2.1f +
                    5.2f
                )
            var h = max(0.35f, macroHills)

            // Flatten each named outer sector slightly for clean combat plazas
            for (i in 1 until DEFAULT_SECTORS.size) {
                val s = DEFAULT_SECTORS[i]
                val d = hypot(x - s.x, z - s.z)
                if (d < 120f) {
                    val flat = 1f - smoothstep(38f, 120f, d)
                    h = h * (1f - flat * 0.72f) + 2.2f * (flat * 0.72f)
                }
            }

            // Outer island shoreline drop into ocean past 1880m..2380m
            val shore = smoothstep(1880f, 2380f, r)
            h = h * (1f - shore) + (-2.4f) * shore
            return h * blendIn + 0.25f * (1f - blendIn)
        }

        private fun generateSectorObstacles(sectors: List<MapSector>): List<ObstacleBox> {
            val out = mutableListOf<ObstacleBox>()
            // Generate deterministic tactical cover compounds at each outer sector (skip index 0 = Clock Tower GLB)
            for (i in 1 until sectors.size) {
                val s = sectors[i]
                val offsets = arrayOf(
                    Pair(-22f, -16f),
                    Pair(22f, -16f),
                    Pair(-20f, 20f),
                    Pair(24f, 18f),
                    Pair(0f, -34f),
                    Pair(0f, 34f)
                )
                offsets.forEachIndexed { idx, (ox, oz) ->
                    val bx = s.x + ox
                    val bz = s.z + oz
                    val gy = analyticIslandHeight(bx, bz)
                    val hw = if (idx % 2 == 0) 5.5f else 3.2f
                    val hd = if (idx % 2 == 0) 4.2f else 3.2f
                    val height = if (idx < 4) 4.8f else 2.2f
                    out += ObstacleBox(
                        minX = bx - hw,
                        maxX = bx + hw,
                        minY = gy - 0.5f,
                        maxY = gy + height,
                        minZ = bz - hd,
                        maxZ = bz + hd,
                        kind = if (idx < 4) "sector_building" else "sector_cover"
                    )
                }
            }
            return out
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

            // Add 400x world outer sector landmarks so every POI has real solid cover
            obstacles += generateSectorObstacles(DEFAULT_SECTORS)

            val houses = mutableListOf<LandmarkPoint>()
            val hArr = root.optJSONArray("houses")
            if (hArr != null) {
                for (i in 0 until hArr.length()) {
                    val h = hArr.getJSONObject(i)
                    houses += LandmarkPoint(h.getDouble("x").toFloat(), h.getDouble("z").toFloat())
                }
            }
            DEFAULT_SECTORS.drop(1).forEach { s ->
                houses += LandmarkPoint(s.x, s.z)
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
                worldHalfExtent = WORLD_HALF_EXTENT_400X,
                playableRadius = PLAYABLE_RADIUS_400X,
                waterLevel = root.optDouble("waterLevel", -0.35).toFloat(),
                obstacles = obstacles,
                houses = houses,
                factory = factory,
                clockTower = clockTower,
                bridge = bridge,
                trainingSpawn = trainingSpawn,
                trainingTargets = targets,
                sectors = DEFAULT_SECTORS
            )
        }

        private fun defaultFallback(): TerrainMap = TerrainMap(
            worldHalfExtent = WORLD_HALF_EXTENT_400X,
            playableRadius = PLAYABLE_RADIUS_400X,
            waterLevel = -0.35f,
            obstacles = generateSectorObstacles(DEFAULT_SECTORS),
            houses = DEFAULT_SECTORS.map { LandmarkPoint(it.x, it.z) },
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
            ),
            sectors = DEFAULT_SECTORS
        )
    }
}
