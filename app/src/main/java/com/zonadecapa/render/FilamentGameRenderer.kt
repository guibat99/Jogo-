package com.zonadecapa.render

import android.content.Context
import android.opengl.Matrix
import android.view.Choreographer
import android.view.Surface
import android.view.SurfaceView
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.Animator
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.FilamentInstance
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import com.zonadecapa.game.AnimState
import com.zonadecapa.game.CharacterSkin
import com.zonadecapa.game.GameEngine
import com.zonadecapa.game.GamePlayMode
import com.zonadecapa.game.GameScreenMode
import com.zonadecapa.game.MatchPhase
import com.zonadecapa.game.SkinCatalog
import com.zonadecapa.game.TerrainMap
import com.zonadecapa.game.WeaponType
import com.zonadecapa.game.ObstacleBox
import java.nio.ByteBuffer
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private class CharacterRenderSlot(
    val instance: FilamentInstance,
    val skin: CharacterSkin,
    val animMap: Map<AnimState, Int>,
    val centerOffsetX: Float,
    val centerOffsetZ: Float,
    val minYOffset: Float,
    val baseScale: Float,
    val rightHandEntity: Int,
    var inScene: Boolean = false,
    var lastAnim: AnimState = AnimState.IDLE,
    var prevAnim: AnimState = AnimState.IDLE,
    var animTime: Float = 0f,
    var prevAnimTime: Float = 0f,
    var crossFadeTimer: Float = 1f,
    var appliedStyleId: String = ""
)

private class PropRenderSlot(
    val instance: FilamentInstance,
    var inScene: Boolean = false
)

/**
 * Upgraded Filament 3D Renderer for Bermuda Arena:
 * - Renders `models/bermuda_arena.glb` at identity scale (1.0f, ZERO rotation) preserving all 20 embedded PNG PBR textures
 * - Dedicated 3D weapons (`weapon_scar/mp40/m1887/desert.glb`) anchored to live `mixamorigRightHand` bone
 * - Dedicated `muzzle_flash.glb`, soft `contact_shadow.glb`, hollow pulsing `loot_ring.glb`, and translucent `safe_zone_ring.glb`
 * - Smooth Mixamo animation crossfade (`applyCrossFade`) with real `Idle A` on both characters & centered hips
 */
class FilamentGameRenderer(
    private val context: Context,
    private val surfaceView: SurfaceView,
    private val gameEngine: GameEngine,
    private val onWorldReady: (TerrainMap) -> Unit
) : Choreographer.FrameCallback {

    private val choreographer = Choreographer.getInstance()
    private val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
    private val displayHelper = DisplayHelper(context)

    private lateinit var engine: Engine
    private lateinit var renderer: Renderer
    private lateinit var scene: Scene
    private lateinit var view: View
    private lateinit var camera: Camera
    private lateinit var materialProvider: UbershaderProvider
    private lateinit var assetLoader: AssetLoader
    private lateinit var resourceLoader: ResourceLoader

    private var swapChain: SwapChain? = null
    private var sunEntity: Int = 0
    private var rimEntity: Int = 0
    private var cameraEntity: Int = 0
    private var indirectLight: IndirectLight? = null
    private var skybox: Skybox? = null
    private var terrainMap: TerrainMap? = null

    private var mapAsset: FilamentAsset? = null
    private var outerMapAsset: FilamentAsset? = null
    private var planeAsset: FilamentAsset? = null
    private var planeSlot: PropRenderSlot? = null
    private var planeBaseScale: Float = 1f
    private var planeCenterX: Float = 0f
    private var planeCenterY: Float = 0f
    private var planeCenterZ: Float = 0f
    private var parachuteAsset: FilamentAsset? = null
    private val parachuteSlots = mutableListOf<PropRenderSlot>()
    private var sectorBoxAsset: FilamentAsset? = null
    private val sectorBoxSlots = mutableListOf<PropRenderSlot>()
    private var sectorObstacles: List<ObstacleBox> = emptyList()
    private var soldierAsset: FilamentAsset? = null
    private var rivalAsset: FilamentAsset? = null
    private var glooAsset: FilamentAsset? = null
    private var lootAsset: FilamentAsset? = null
    private var zoneAsset: FilamentAsset? = null
    private var shadowAsset: FilamentAsset? = null
    private var lootRingAsset: FilamentAsset? = null
    private var flashAsset: FilamentAsset? = null
    private var tracerAsset: FilamentAsset? = null
    private var sparkAsset: FilamentAsset? = null
    private var tracerBoxExtentZ: Float = 0.5f
    private var sparkBoxRadius: Float = 0.5f
    private val weaponAssets = mutableMapOf<WeaponType, FilamentAsset>()

    private val soldierSlots = mutableListOf<CharacterRenderSlot>()
    private val rivalSlots = mutableListOf<CharacterRenderSlot>()
    private val combatantSlotMap = mutableMapOf<Int, CharacterRenderSlot>()
    private var lobbySoldierSlot: CharacterRenderSlot? = null
    private var lobbyRivalSlot: CharacterRenderSlot? = null

    private val glooSlots = mutableListOf<PropRenderSlot>()
    private val lootSlots = mutableListOf<PropRenderSlot>()
    private val lootRingSlots = mutableListOf<PropRenderSlot>()
    private val shadowSlots = mutableListOf<PropRenderSlot>()
    private val flashSlots = mutableListOf<PropRenderSlot>()
    private val tracerSlots = mutableListOf<PropRenderSlot>()
    private val sparkSlots = mutableListOf<PropRenderSlot>()
    private val weaponPools = mutableMapOf<WeaponType, MutableList<PropRenderSlot>>()
    private var zoneRingSlot: PropRenderSlot? = null

    private var lastFrameNanos = 0L
    private var elapsedTime = 0f
    private var isResumed = false
    private var isDestroyed = false
    private var lastAspect = 16.0 / 9.0
    private val tempMat = FloatArray(16)
    private val handMat = FloatArray(16)

    init {
        Utils.init()
        Filament.init()
        setupEngine()
        loadAllModels()
        setupSurface()
    }

    private fun setupEngine() {
        engine = Engine.create()
        renderer = engine.createRenderer()
        scene = engine.createScene()
        view = engine.createView()
        cameraEntity = EntityManager.get().create()
        camera = engine.createCamera(cameraEntity)

        view.scene = scene
        view.camera = camera
        view.isShadowingEnabled = false
        view.isPostProcessingEnabled = true
        view.setColorGrading(
            ColorGrading.Builder()
                .toneMapper(ToneMapper.ACESLegacy())
                .exposure(-0.22f)
                .saturation(1.16f)
                .contrast(1.10f)
                .build(engine)
        )
        // Distant crisp tropical horizon fog suited to 4.8 km Bermuda Island & airplane flight
        view.fogOptions = View.FogOptions().apply {
            enabled = true
            distance = 480f
            maximumOpacity = 0.34f
            height = 240f
            heightFalloff = 0.008f
            color = floatArrayOf(0.46f, 0.74f, 0.94f)
            density = 0.00055f
            inScatteringStart = 320f
            inScatteringSize = 180f
            fogColorFromIbl = false
        }

        // Vivid Bermuda tropical sky blue
        skybox = Skybox.Builder()
            .color(0.24f, 0.58f, 0.90f, 1.0f)
            .build(engine)
        scene.skybox = skybox

        val sh = floatArrayOf(
            0.58f, 0.65f, 0.76f,
            0.12f, 0.16f, 0.22f,
            0.19f, 0.23f, 0.27f,
            0.04f, 0.04f, 0.04f,
            0.02f, 0.02f, 0.02f,
            0.03f, 0.03f, 0.03f,
            0.04f, 0.04f, 0.03f,
            0.02f, 0.02f, 0.02f,
            0.02f, 0.02f, 0.02f
        )
        indirectLight = IndirectLight.Builder()
            .irradiance(3, sh)
            .intensity(24_000f)
            .build(engine)
        scene.indirectLight = indirectLight

        // Strong warm tropical sun
        sunEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(1.0f, 0.96f, 0.86f)
            .intensity(86_000f)
            .direction(-0.42f, -0.82f, -0.38f)
            .castShadows(false)
            .build(engine, sunEntity)
        scene.addEntity(sunEntity)

        // Cool-warm rim fill light so dark outfits preserve fabric folds and depth
        rimEntity = EntityManager.get().create()
        LightManager.Builder(LightManager.Type.DIRECTIONAL)
            .color(0.84f, 0.92f, 1.0f)
            .intensity(32_000f)
            .direction(0.52f, -0.34f, 0.76f)
            .castShadows(false)
            .build(engine, rimEntity)
        scene.addEntity(rimEntity)

        materialProvider = UbershaderProvider(engine)
        assetLoader = AssetLoader(engine, materialProvider, EntityManager.get())
        resourceLoader = ResourceLoader(engine)
    }

    private fun loadAllModels() {
        val map = TerrainMap.loadFromAssets(context)
        terrainMap = map

        // 1. Custom textured 240m central Bermuda Arena (identity transform, embedded PNG PBR textures intact!)
        readAssetBytes("models/bermuda_arena.glb")?.let { buf ->
            val asset = assetLoader.createAsset(buf)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                val tm = engine.transformManager
                if (!tm.hasComponent(asset.root)) tm.create(asset.root)
                val inst = tm.getInstance(asset.root)
                Matrix.setIdentityM(tempMat, 0)
                tm.setTransform(inst, tempMat)
                scene.addEntities(asset.entities)
                mapAsset = asset
            }
        }

        // 1b. 400x area-expanded outer island terrain, beaches, highways & ocean plate
        readAssetBytes("models/bermuda_outer_terrain.glb")?.let { buf ->
            val asset = assetLoader.createAsset(buf)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                val tm = engine.transformManager
                if (!tm.hasComponent(asset.root)) tm.create(asset.root)
                val inst = tm.getInstance(asset.root)
                Matrix.setIdentityM(tempMat, 0)
                tm.setTransform(inst, tempMat)
                scene.addEntities(asset.entities)
                outerMapAsset = asset
            }
        }

        // 1c. 3D Free Fire Airplane (`freefire_plane.glb`)
        readAssetBytes("models/freefire_plane.glb")?.let { buf ->
            val instances = arrayOfNulls<FilamentInstance>(1)
            val asset = assetLoader.createInstancedAsset(buf, instances)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                val box = asset.boundingBox
                val maxSpan = maxOf(box.halfExtent[0], box.halfExtent[1], box.halfExtent[2]) * 2f
                planeBaseScale = 52f / maxSpan.coerceAtLeast(0.5f)
                planeCenterX = box.center[0]
                planeCenterY = box.center[1]
                planeCenterZ = box.center[2]
                planeSlot = instances[0]?.let { PropRenderSlot(it) }
                planeAsset = asset
            }
        }

        // 1d. Tactical Parafoil Parachute canopies (pool of 12)
        readAssetBytes("models/parachute_canopy.glb")?.let { buf ->
            val instances = arrayOfNulls<FilamentInstance>(12)
            val asset = assetLoader.createInstancedAsset(buf, instances)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                instances.forEach { fi -> if (fi != null) parachuteSlots += PropRenderSlot(fi) }
                parachuteAsset = asset
            }
        }

        // 1e. 1:1 outer sector buildings & tactical cover boxes (pool of 48 nearest)
        sectorObstacles = map.obstacles.filter {
            it.kind.startsWith("sector_") || (kotlin.math.abs(it.minX) > 105f || kotlin.math.abs(it.minZ) > 105f)
        }
        readAssetBytes("models/world_box.glb")?.let { buf ->
            val instances = arrayOfNulls<FilamentInstance>(48)
            val asset = assetLoader.createInstancedAsset(buf, instances)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                instances.forEach { fi -> if (fi != null) sectorBoxSlots += PropRenderSlot(fi) }
                sectorBoxAsset = asset
            }
        }

        // 2. Instanced Soldiers (13 slots — now includes real Idle A + centered hips!)
        readAssetBytes("models/player_soldier.glb")?.let { buf ->
            val instances = arrayOfNulls<FilamentInstance>(13)
            val asset = assetLoader.createInstancedAsset(buf, instances)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                val box = asset.boundingBox
                val scale = 1.82f / (box.halfExtent[1] * 2f).coerceAtLeast(1f)
                val minY = box.center[1] - box.halfExtent[1]
                instances.forEach { fi ->
                    if (fi != null) {
                        soldierSlots += CharacterRenderSlot(
                            instance = fi,
                            skin = CharacterSkin.SOLDIER,
                            animMap = buildAnimMap(fi.animator),
                            centerOffsetX = box.center[0],
                            centerOffsetZ = box.center[2],
                            minYOffset = minY,
                            baseScale = scale,
                            rightHandEntity = findRightHandEntity(fi)
                        )
                    }
                }
                lobbySoldierSlot = soldierSlots.lastOrNull()
                soldierAsset = asset
            }
        }

        // 3. Instanced Rivals (13 slots — centered hips!)
        readAssetBytes("models/player_rival.glb")?.let { buf ->
            val instances = arrayOfNulls<FilamentInstance>(13)
            val asset = assetLoader.createInstancedAsset(buf, instances)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                val box = asset.boundingBox
                val scale = 1.76f / (box.halfExtent[1] * 2f).coerceAtLeast(1f)
                val minY = box.center[1] - box.halfExtent[1]
                instances.forEach { fi ->
                    if (fi != null) {
                        rivalSlots += CharacterRenderSlot(
                            instance = fi,
                            skin = CharacterSkin.RIVAL,
                            animMap = buildAnimMap(fi.animator),
                            centerOffsetX = box.center[0],
                            centerOffsetZ = box.center[2],
                            minYOffset = minY,
                            baseScale = scale,
                            rightHandEntity = findRightHandEntity(fi)
                        )
                    }
                }
                lobbyRivalSlot = rivalSlots.lastOrNull()
                rivalAsset = asset
            }
        }

        // 4. Deployed Gloo Walls (strictly used for Gloo Walls!)
        readAssetBytes("models/gloo_wall.glb")?.let { buf ->
            val instances = arrayOfNulls<FilamentInstance>(20)
            val asset = assetLoader.createInstancedAsset(buf, instances)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                tintAsset(asset, 0.05f, 0.72f, 0.96f, 0.18f, 0.28f)
                instances.forEach { fi -> if (fi != null) glooSlots += PropRenderSlot(fi) }
                glooAsset = asset
            }
        }

        // 5. Realistic Dead Loot Crates (pool of 32)
        readAssetBytes("models/dead_loot.glb")?.let { buf ->
            val instances = arrayOfNulls<FilamentInstance>(32)
            val asset = assetLoader.createInstancedAsset(buf, instances)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                instances.forEach { fi -> if (fi != null) lootSlots += PropRenderSlot(fi) }
                lootAsset = asset
            }
        }

        // 6. Dedicated translucent Safe Zone perimeter ring cylinder (scaled to radius at runtime!)
        readAssetBytes("models/safe_zone_ring.glb")?.let { buf ->
            val instances = arrayOfNulls<FilamentInstance>(1)
            val asset = assetLoader.createInstancedAsset(buf, instances)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                zoneRingSlot = instances[0]?.let { PropRenderSlot(it) }
                zoneAsset = asset
            }
        }

        // 7. True circular soft Contact Shadow discs (pool of 14)
        readAssetBytes("models/contact_shadow.glb")?.let { buf ->
            val instances = arrayOfNulls<FilamentInstance>(14)
            val asset = assetLoader.createInstancedAsset(buf, instances)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                instances.forEach { fi -> if (fi != null) shadowSlots += PropRenderSlot(fi) }
                shadowAsset = asset
            }
        }

        // 8. True hollow golden pulsing Loot Rings (pool of 32)
        readAssetBytes("models/loot_ring.glb")?.let { buf ->
            val instances = arrayOfNulls<FilamentInstance>(32)
            val asset = assetLoader.createInstancedAsset(buf, instances)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                instances.forEach { fi -> if (fi != null) lootRingSlots += PropRenderSlot(fi) }
                lootRingAsset = asset
            }
        }

        // 9. Dedicated 3D Weapons (one pool per WeaponType!)
        val weaponFiles = mapOf(
            WeaponType.SCAR to "models/weapon_scar.glb",
            WeaponType.MP40 to "models/weapon_mp40.glb",
            WeaponType.M1887 to "models/weapon_m1887.glb",
            WeaponType.DESERT to "models/weapon_desert.glb"
        )
        weaponFiles.forEach { (wt, path) ->
            val pool = mutableListOf<PropRenderSlot>()
            weaponPools[wt] = pool
            readAssetBytes(path)?.let { buf ->
                val instances = arrayOfNulls<FilamentInstance>(16)
                val asset = assetLoader.createInstancedAsset(buf, instances)
                if (asset != null) {
                    resourceLoader.loadResources(asset)
                    instances.forEach { fi -> if (fi != null) pool += PropRenderSlot(fi) }
                    weaponAssets[wt] = asset
                }
            }
        }

        // 10. Dedicated crossed-star Muzzle Flash bursts (pool of 12) + 3D Tracers (16) + Impact Sparks (16)
        readAssetBytes("models/muzzle_flash.glb")?.let { buf ->
            val instances = arrayOfNulls<FilamentInstance>(12)
            val asset = assetLoader.createInstancedAsset(buf, instances)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                instances.forEach { fi -> if (fi != null) flashSlots += PropRenderSlot(fi) }
                flashAsset = asset
            }
        }
        readAssetBytes("models/muzzle_flash.glb")?.let { buf ->
            val instances = arrayOfNulls<FilamentInstance>(16)
            val asset = assetLoader.createInstancedAsset(buf, instances)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                val he = asset.boundingBox.halfExtent
                tracerBoxExtentZ = maxOf(he[0], he[1], he[2]).coerceAtLeast(0.05f)
                tintAsset(asset, 1.0f, 0.90f, 0.55f, 0.12f, 0.0f)
                instances.forEach { fi -> if (fi != null) tracerSlots += PropRenderSlot(fi) }
                tracerAsset = asset
            }
        }
        readAssetBytes("models/muzzle_flash.glb")?.let { buf ->
            val instances = arrayOfNulls<FilamentInstance>(16)
            val asset = assetLoader.createInstancedAsset(buf, instances)
            if (asset != null) {
                resourceLoader.loadResources(asset)
                val he = asset.boundingBox.halfExtent
                sparkBoxRadius = maxOf(he[0], he[1], he[2]).coerceAtLeast(0.05f)
                tintAsset(asset, 1.0f, 0.72f, 0.18f, 0.15f, 0.1f)
                instances.forEach { fi -> if (fi != null) sparkSlots += PropRenderSlot(fi) }
                sparkAsset = asset
            }
        }

        onWorldReady(map)
    }

    private fun findRightHandEntity(instance: FilamentInstance): Int {
        val asset = instance.asset
        return instance.entities.firstOrNull { entity ->
            val name = asset.getName(entity) ?: ""
            name.equals("mixamorigRightHand", ignoreCase = true) ||
                name.endsWith("RightHand", ignoreCase = true)
        } ?: 0
    }

    private fun tintAsset(asset: FilamentAsset, r: Float, g: Float, b: Float, rough: Float, metal: Float) {
        val rm = engine.renderableManager
        for (entity in asset.entities) {
            val ri = rm.getInstance(entity)
            if (ri == 0) continue
            for (p in 0 until rm.getPrimitiveCount(ri)) {
                try {
                    val mi = rm.getMaterialInstanceAt(ri, p)
                    mi.setParameter("baseColorFactor", r, g, b, 1.0f)
                    mi.setParameter("roughnessFactor", rough)
                    mi.setParameter("metallicFactor", metal)
                } catch (_: Throwable) {}
            }
        }
    }

    private fun applySkinStyle(slot: CharacterRenderSlot, styleId: String) {
        if (slot.appliedStyleId == styleId) return
        slot.appliedStyleId = styleId
        val st = SkinCatalog.byId(styleId)
        val rm = engine.renderableManager
        for (entity in slot.instance.entities) {
            val ri = rm.getInstance(entity)
            if (ri == 0) continue
            for (p in 0 until rm.getPrimitiveCount(ri)) {
                try {
                    val mi = rm.getMaterialInstanceAt(ri, p)
                    if (st.isOriginal) {
                        // Leave original character texture colors intact!
                        mi.setParameter("baseColorFactor", 1.0f, 1.0f, 1.0f, 1.0f)
                    } else {
                        val boost = 0.85f
                        mi.setParameter(
                            "baseColorFactor",
                            (st.tintR * boost).coerceAtMost(1.45f),
                            (st.tintG * boost).coerceAtMost(1.45f),
                            (st.tintB * boost).coerceAtMost(1.45f),
                            1.0f
                        )
                    }
                } catch (_: Throwable) {}
            }
        }
    }

    private fun buildAnimMap(animator: Animator): Map<AnimState, Int> {
        val map = mutableMapOf<AnimState, Int>()
        val count = animator.animationCount
        if (count == 0) return map
        for (i in 0 until count) {
            val name = animator.getAnimationName(i).lowercase()
            when {
                name.contains("idle") -> map[AnimState.IDLE] = i
                name.contains("jog") || name.contains("run") -> map[AnimState.JOG] = i
                name.contains("crouch") -> map[AnimState.CROUCH] = i
                name.contains("walk") -> map[AnimState.WALK] = i
                name.contains("death") -> map[AnimState.DEATH] = i
                name.contains("jump") -> map[AnimState.JUMP] = i
            }
        }
        val def = map[AnimState.IDLE] ?: map[AnimState.WALK] ?: 0
        AnimState.entries.forEach { st ->
            if (!map.containsKey(st)) map[st] = map[AnimState.WALK] ?: def
        }
        return map
    }

    private fun setupSurface() {
        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                swapChain?.let { engine.destroySwapChain(it) }
                swapChain = engine.createSwapChain(surface)
                displayHelper.attach(renderer, surfaceView.display)
            }
            override fun onDetachedFromSurface() {
                displayHelper.detach()
                swapChain?.let {
                    engine.destroySwapChain(it)
                    engine.flushAndWait()
                    swapChain = null
                }
            }
            override fun onResized(width: Int, height: Int) {
                view.viewport = Viewport(0, 0, width, height)
                lastAspect = if (height > 0) width.toDouble() / height.toDouble() else 16.0 / 9.0
                gameEngine.setViewportSize(width, height)
            }
        }
        uiHelper.attachTo(surfaceView)
    }

    fun onResume() {
        if (isDestroyed) return
        isResumed = true
        lastFrameNanos = 0L
        choreographer.postFrameCallback(this)
    }

    fun onPause() {
        isResumed = false
        choreographer.removeFrameCallback(this)
    }

    fun onDestroy() {
        if (isDestroyed) return
        isDestroyed = true
        isResumed = false
        choreographer.removeFrameCallback(this)
        uiHelper.detach()
        displayHelper.detach()
        try {
            val allAssets = buildList {
                mapAsset?.let(this::add)
                outerMapAsset?.let(this::add)
                planeAsset?.let(this::add)
                parachuteAsset?.let(this::add)
                sectorBoxAsset?.let(this::add)
                soldierAsset?.let(this::add)
                rivalAsset?.let(this::add)
                glooAsset?.let(this::add)
                lootAsset?.let(this::add)
                zoneAsset?.let(this::add)
                shadowAsset?.let(this::add)
                lootRingAsset?.let(this::add)
                flashAsset?.let(this::add)
                tracerAsset?.let(this::add)
                sparkAsset?.let(this::add)
                addAll(weaponAssets.values)
            }
            allAssets.forEach { assetLoader.destroyAsset(it) }
            indirectLight?.let { engine.destroyIndirectLight(it) }
            skybox?.let { engine.destroySkybox(it) }
            if (sunEntity != 0) engine.destroyEntity(sunEntity)
            if (rimEntity != 0) engine.destroyEntity(rimEntity)
            if (cameraEntity != 0) engine.destroyEntity(cameraEntity)
            resourceLoader.destroy()
            assetLoader.destroy()
            materialProvider.destroy()
            engine.destroyRenderer(renderer)
            engine.destroyView(view)
            engine.destroyScene(scene)
            engine.destroyCameraComponent(cameraEntity)
            engine.destroy()
        } catch (_: Throwable) {}
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!isResumed || isDestroyed) return
        choreographer.postFrameCallback(this)
        val dt = if (lastFrameNanos == 0L) 0.016f else {
            ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
        }
        lastFrameNanos = frameTimeNanos
        elapsedTime += dt
        gameEngine.step(dt)
        syncScene(dt)
        val sc = swapChain ?: return
        if (renderer.beginFrame(sc, frameTimeNanos)) {
            renderer.render(view)
            renderer.endFrame()
        }
    }

    private fun syncScene(dt: Float) {
        val state = gameEngine.uiState.value
        val map = terrainMap ?: return

        if (state.mode == GameScreenMode.LOBBY || state.mode == GameScreenMode.LOADING) {
            syncLobbyShowcase(state.settings.selectedSkin, state.profile.equippedSkinId, map, dt)
            return
        }

        lobbySoldierSlot?.let { setSlotVisible(it, false) }
        lobbyRivalSlot?.let { setSlotVisible(it, false) }

        val fog = view.fogOptions
        if (state.outsideZone && state.matchPhase == MatchPhase.COMBAT) {
            fog.color = floatArrayOf(0.84f, 0.24f, 0.26f)
            fog.density = 0.012f
            fog.distance = 22f
            fog.maximumOpacity = 0.62f
        } else if (state.matchPhase == MatchPhase.AIRPLANE || state.matchPhase == MatchPhase.FREEFALL || state.matchPhase == MatchPhase.PARACHUTING) {
            fog.color = floatArrayOf(0.46f, 0.74f, 0.94f)
            fog.density = 0.00028f
            fog.distance = 1200f
            fog.maximumOpacity = 0.28f
        } else {
            fog.color = floatArrayOf(0.46f, 0.74f, 0.94f)
            fog.density = 0.00055f
            fog.distance = 480f
            fog.maximumOpacity = 0.34f
        }
        view.fogOptions = fog

        val cam = gameEngine.cameraPose
        camera.setProjection(cam.fovDeg.toDouble(), lastAspect, 0.2, 4800.0, Camera.Fov.VERTICAL)
        camera.lookAt(
            cam.eyeX.toDouble(), cam.eyeY.toDouble(), cam.eyeZ.toDouble(),
            cam.lookX.toDouble(), cam.lookY.toDouble(), cam.lookZ.toDouble(),
            0.0, 1.0, 0.0
        )

        val tm = engine.transformManager

        // Sync 3D Airplane (`freefire_plane.glb`)
        planeSlot?.let { ps ->
            val plane = gameEngine.planeState
            setPropVisible(ps, plane.active)
            if (plane.active) {
                val pti = tm.getInstance(ps.instance.root)
                if (pti != 0) {
                    val bankDeg = sin(elapsedTime * 0.9f) * 3.5f
                    Matrix.setIdentityM(tempMat, 0)
                    Matrix.translateM(tempMat, 0, plane.x, plane.altitudeY, plane.z)
                    Matrix.rotateM(tempMat, 0, -plane.yawDeg, 0f, 1f, 0f)
                    Matrix.rotateM(tempMat, 0, bankDeg, 0f, 0f, 1f)
                    Matrix.scaleM(tempMat, 0, planeBaseScale, planeBaseScale, planeBaseScale)
                    Matrix.translateM(tempMat, 0, -planeCenterX, -planeCenterY, -planeCenterZ)
                    tm.setTransform(pti, tempMat)
                }
            }
        }

        // Sync nearest 48 outer sector buildings/cover obstacles
        if (sectorBoxSlots.isNotEmpty() && sectorObstacles.isNotEmpty()) {
            val visibleObstacles = sectorObstacles
                .asSequence()
                .map { b ->
                    val bx = (b.minX + b.maxX) * 0.5f - cam.eyeX
                    val bz = (b.minZ + b.maxZ) * 0.5f - cam.eyeZ
                    b to (bx * bx + bz * bz)
                }
                .filter { it.second <= 1800f * 1800f }
                .sortedBy { it.second }
                .take(sectorBoxSlots.size)
                .toList()
            for (i in sectorBoxSlots.indices) {
                val slot = sectorBoxSlots[i]
                if (i < visibleObstacles.size) {
                    val b = visibleObstacles[i].first
                    setPropVisible(slot, true)
                    val ti = tm.getInstance(slot.instance.root)
                    if (ti != 0) {
                        val cx = (b.minX + b.maxX) * 0.5f
                        val cy = (b.minY + b.maxY) * 0.5f
                        val cz = (b.minZ + b.maxZ) * 0.5f
                        val sx = (b.maxX - b.minX).coerceAtLeast(0.5f)
                        val sy = (b.maxY - b.minY).coerceAtLeast(0.5f)
                        val sz = (b.maxZ - b.minZ).coerceAtLeast(0.5f)
                        Matrix.setIdentityM(tempMat, 0)
                        Matrix.translateM(tempMat, 0, cx, cy, cz)
                        Matrix.scaleM(tempMat, 0, sx, sy, sz)
                        tm.setTransform(ti, tempMat)
                    }
                    when {
                        b.kind == "sector_building" -> tintInstance(slot.instance, 0.80f, 0.72f, 0.60f)
                        b.kind == "sector_roof" -> tintInstance(slot.instance, 0.68f, 0.30f, 0.22f)
                        else -> tintInstance(slot.instance, 0.48f, 0.54f, 0.58f)
                    }
                } else {
                    setPropVisible(slot, false)
                }
            }
        }

        // Dynamic nearest-slot pooling so 50-player BR renders smoothly on mobile GPUs
        val maxRenderPerSkin = 11
        val soldierCandidates = gameEngine.combatants
            .filter { !it.inPlane && it.skin == CharacterSkin.SOLDIER && (it.alive || it.deathTimer < 2.0f) }
            .sortedWith(compareByDescending<com.zonadecapa.game.Combatant> { it.isPlayer }.thenBy {
                val dx = it.x - cam.eyeX; val dz = it.z - cam.eyeZ; dx * dx + dz * dz
            })
            .take(maxRenderPerSkin)
        val rivalCandidates = gameEngine.combatants
            .filter { !it.inPlane && it.skin == CharacterSkin.RIVAL && (it.alive || it.deathTimer < 2.0f) }
            .sortedWith(compareByDescending<com.zonadecapa.game.Combatant> { it.isPlayer }.thenBy {
                val dx = it.x - cam.eyeX; val dz = it.z - cam.eyeZ; dx * dx + dz * dz
            })
            .take(maxRenderPerSkin)
        val visibleCombatants = soldierCandidates + rivalCandidates

        val activeIds = visibleCombatants.map { it.id }.toSet()
        // Release slots for combatants no longer in visible set BEFORE allocating new ones
        combatantSlotMap.keys.filter { it !in activeIds }.forEach { id ->
            combatantSlotMap.remove(id)?.let { setSlotVisible(it, false) }
        }

        var shadowIdx = 0
        var flashIdx = 0
        var parachuteIdx = 0
        val usedWeapons = mutableMapOf<WeaponType, Int>()

        for (c in visibleCombatants) {
            val slot = combatantSlotMap.getOrPut(c.id) { allocateCharacterSlot(c.skin) }
            setSlotVisible(slot, true)

            applySkinStyle(slot, c.skinStyleId)
            placeCharacter(slot, c.x, c.y, c.z, c.yawDeg + 180f)
            updateCharacterAnimation(slot, c.animState, dt)

            // Tactical Parafoil Parachute Canopy above parachuting combatants
            if (c.isParachuting && c.alive && parachuteIdx < parachuteSlots.size) {
                val chute = parachuteSlots[parachuteIdx++]
                setPropVisible(chute, true)
                val pti = tm.getInstance(chute.instance.root)
                if (pti != 0) {
                    val sway = sin(elapsedTime * 2.4f + c.id) * 4f
                    Matrix.setIdentityM(tempMat, 0)
                    Matrix.translateM(tempMat, 0, c.x, c.y, c.z)
                    Matrix.rotateM(tempMat, 0, -c.yawDeg, 0f, 1f, 0f)
                    Matrix.rotateM(tempMat, 0, sway, 0f, 0f, 1f)
                    tm.setTransform(pti, tempMat)
                }
            }

            // Soft circular contact shadow anchored cleanly to ground surface
            if (shadowIdx < shadowSlots.size) {
                val sh = shadowSlots[shadowIdx++]
                val gy = map.sampleHeight(c.x, c.z)
                val alt = c.y - gy
                if (alt < 12f) {
                    setPropVisible(sh, true)
                    val ti = tm.getInstance(sh.instance.root)
                    if (ti != 0) {
                        val s = (1f - (alt * 0.08f)).coerceIn(0.35f, 1.0f) * 1.15f
                        Matrix.setIdentityM(tempMat, 0)
                        Matrix.translateM(tempMat, 0, c.x, gy + 0.04f, c.z)
                        Matrix.scaleM(tempMat, 0, s, 1f, s)
                        tm.setTransform(ti, tempMat)
                    }
                } else {
                    setPropVisible(sh, false)
                }
            }

            // Dedicated 3D weapon anchored to live mixamorigRightHand bone + fallback
            if (c.alive) {
                val wt = c.activeWeapon.type
                val pool = weaponPools[wt]
                val wIdx = usedWeapons.getOrDefault(wt, 0)
                val ws = pool?.getOrNull(wIdx)
                if (ws != null) {
                    usedWeapons[wt] = wIdx + 1
                    setPropVisible(ws, true)
                    val yawRad = Math.toRadians(c.yawDeg.toDouble())
                    val fx = sin(yawRad).toFloat(); val fz = -cos(yawRad).toFloat()
                    val rx = cos(yawRad).toFloat(); val rz = sin(yawRad).toFloat()
                    val recoilBack = (if (c.muzzleFlashTimer > 0f) 0.08f else 0f) + c.recoilVisual * 0.14f
                    val recoilPitch = c.recoilVisual * 14f
                    val reloadCurve = sin(c.reloadAnimProgress.coerceIn(0f, 1f) * Math.PI).toFloat()
                    val reloadDrop = reloadCurve * 0.26f
                    val reloadTilt = reloadCurve * 42f

                    val anchor = resolveRightHandPosition(slot, c.x, c.y, c.z, rx, rz, fx, fz, c.isCrouching)
                    val wx = anchor.first + fx * (0.14f - recoilBack)
                    val wy = anchor.second + 0.02f - reloadDrop
                    val wz = anchor.third + fz * (0.14f - recoilBack)

                    val wti = tm.getInstance(ws.instance.root)
                    if (wti != 0) {
                        Matrix.setIdentityM(tempMat, 0)
                        Matrix.translateM(tempMat, 0, wx, wy, wz)
                        Matrix.rotateM(tempMat, 0, -c.yawDeg, 0f, 1f, 0f)
                        Matrix.rotateM(tempMat, 0, c.pitchDeg * 0.72f + recoilPitch - reloadTilt * 0.45f, 1f, 0f, 0f)
                        if (reloadCurve > 0.01f) {
                            Matrix.rotateM(tempMat, 0, reloadTilt, 0f, 0f, 1f)
                        }
                        Matrix.scaleM(tempMat, 0, 1.15f, 1.15f, 1.15f)
                        tm.setTransform(wti, tempMat)
                    }

                    // Dedicated crossed-star muzzle flash burst at barrel tip
                    if (c.muzzleFlashTimer > 0f && flashIdx < flashSlots.size) {
                        val fl = flashSlots[flashIdx++]
                        setPropVisible(fl, true)
                        val tipDist = when (wt) {
                            WeaponType.SCAR -> 0.56f
                            WeaponType.M1887 -> 0.54f
                            WeaponType.MP40 -> 0.44f
                            WeaponType.DESERT -> 0.28f
                        }
                        val fti = tm.getInstance(fl.instance.root)
                        if (fti != 0) {
                            val pulse = 0.85f + (c.muzzleFlashTimer * 8.5f)
                            Matrix.setIdentityM(tempMat, 0)
                            Matrix.translateM(tempMat, 0, wx + fx * tipDist, wy + 0.03f, wz + fz * tipDist)
                            Matrix.rotateM(tempMat, 0, -c.yawDeg, 0f, 1f, 0f)
                            Matrix.rotateM(tempMat, 0, elapsedTime * 720f, 0f, 0f, 1f)
                            Matrix.scaleM(tempMat, 0, pulse, pulse, pulse * 1.2f)
                            tm.setTransform(fti, tempMat)
                        }
                    }
                }
            }
        }
        for (i in shadowIdx until shadowSlots.size) setPropVisible(shadowSlots[i], false)
        for (i in flashIdx until flashSlots.size) setPropVisible(flashSlots[i], false)
        for (i in parachuteIdx until parachuteSlots.size) setPropVisible(parachuteSlots[i], false)
        weaponPools.forEach { (wt, pool) ->
            val start = usedWeapons.getOrDefault(wt, 0)
            for (i in start until pool.size) setPropVisible(pool[i], false)
        }

        // Deployed Gloo Walls
        val glooList = gameEngine.glooWalls
        for (i in glooSlots.indices) {
            val slot = glooSlots[i]
            if (i < glooList.size) {
                val g = glooList[i]
                setPropVisible(slot, true)
                val ti = tm.getInstance(slot.instance.root)
                if (ti != 0) {
                    val dmgScaleY = 0.72f + 0.28f * (g.hp.toFloat() / g.maxHp.toFloat()).coerceIn(0f, 1f)
                    Matrix.setIdentityM(tempMat, 0)
                    Matrix.translateM(tempMat, 0, g.x, g.y, g.z)
                    Matrix.rotateM(tempMat, 0, -g.yawDeg, 0f, 1f, 0f)
                    Matrix.scaleM(tempMat, 0, 0.96f, dmgScaleY, 0.92f)
                    tm.setTransform(ti, tempMat)
                }
            } else {
                setPropVisible(slot, false)
            }
        }

        // Dead Loot Crates + hollow pulsing golden ring
        val crateList = gameEngine.lootCrates
        for (i in lootSlots.indices) {
            val slot = lootSlots[i]
            val ring = lootRingSlots.getOrNull(i)
            if (i < crateList.size) {
                val lc = crateList[i]
                setPropVisible(slot, true)
                val bob = sin(elapsedTime * 3.0f + lc.id) * 0.05f
                val ti = tm.getInstance(slot.instance.root)
                if (ti != 0) {
                    Matrix.setIdentityM(tempMat, 0)
                    Matrix.translateM(tempMat, 0, lc.x, lc.y + 0.06f + bob, lc.z)
                    Matrix.rotateM(tempMat, 0, (elapsedTime * 40f + lc.id * 35f) % 360f, 0f, 1f, 0f)
                    Matrix.scaleM(tempMat, 0, 1.45f, 1.45f, 1.45f)
                    tm.setTransform(ti, tempMat)
                }
                if (ring != null) {
                    setPropVisible(ring, true)
                    val rti = tm.getInstance(ring.instance.root)
                    if (rti != 0) {
                        val pulse = 1.05f + sin(elapsedTime * 4.5f + lc.id) * 0.16f
                        Matrix.setIdentityM(tempMat, 0)
                        Matrix.translateM(tempMat, 0, lc.x, lc.y + 0.05f, lc.z)
                        Matrix.scaleM(tempMat, 0, pulse, 1f, pulse)
                        tm.setTransform(rti, tempMat)
                    }
                }
            } else {
                setPropVisible(slot, false)
                if (ring != null) setPropVisible(ring, false)
            }
        }

        // Dedicated translucent Safe Zone perimeter cylinder ring (Battle Royale & LAN BR)
        zoneRingSlot?.let { ring ->
            val showZone = state.playMode == GamePlayMode.BATTLE_ROYALE || state.playMode == GamePlayMode.LAN_BR
            setPropVisible(ring, showZone)
            if (showZone) {
                val sz = gameEngine.safeZone
                val ti = tm.getInstance(ring.instance.root)
                if (ti != 0) {
                    Matrix.setIdentityM(tempMat, 0)
                    Matrix.translateM(tempMat, 0, sz.currentX, -0.4f, sz.currentZ)
                    Matrix.scaleM(tempMat, 0, sz.currentRadius, 22f, sz.currentRadius)
                    tm.setTransform(ti, tempMat)
                }
            }
        }

        // 3D world-space stretched bullet tracers
        val worldTracers = gameEngine.activeWorldTracers
        for (i in tracerSlots.indices) {
            val slot = tracerSlots[i]
            if (i < worldTracers.size) {
                val tr = worldTracers[i]
                val dx = tr.ex - tr.sx
                val dy = tr.ey - tr.sy
                val dz = tr.ez - tr.sz
                val hDist = sqrt(dx * dx + dz * dz)
                val dist = sqrt(dx * dx + dy * dy + dz * dz)
                if (dist > 0.25f) {
                    setPropVisible(slot, true)
                    val fade = (1f - (tr.age / tr.lifetime)).coerceIn(0f, 1f)
                    val yaw = Math.toDegrees(atan2(dx.toDouble(), -dz.toDouble())).toFloat()
                    val pitch = Math.toDegrees(atan2(dy.toDouble(), hDist.toDouble())).toFloat()
                    val mx = (tr.sx + tr.ex) * 0.5f
                    val my = (tr.sy + tr.ey) * 0.5f
                    val mz = (tr.sz + tr.ez) * 0.5f
                    val thickness = (if (tr.isHeadshot) 0.14f else 0.08f) * (0.4f + fade * 0.6f)
                    val scaleZ = (dist * 0.5f) / tracerBoxExtentZ
                    val ti = tm.getInstance(slot.instance.root)
                    if (ti != 0) {
                        Matrix.setIdentityM(tempMat, 0)
                        Matrix.translateM(tempMat, 0, mx, my, mz)
                        Matrix.rotateM(tempMat, 0, -yaw, 0f, 1f, 0f)
                        Matrix.rotateM(tempMat, 0, pitch, 1f, 0f, 0f)
                        Matrix.scaleM(tempMat, 0, thickness, thickness, scaleZ)
                        tm.setTransform(ti, tempMat)
                    }
                    when {
                        tr.isHeadshot -> tintInstance(slot.instance, 1.0f, 0.22f, 0.28f)
                        tr.isEnemy -> tintInstance(slot.instance, 1.0f, 0.72f, 0.22f)
                        else -> tintInstance(slot.instance, 1.0f, 0.96f, 0.78f)
                    }
                } else {
                    setPropVisible(slot, false)
                }
            } else {
                setPropVisible(slot, false)
            }
        }

        // 3D world-space impact spark bursts (gold body, crimson capa, cyan gloo)
        val worldSparks = gameEngine.activeWorldSparks
        for (i in sparkSlots.indices) {
            val slot = sparkSlots[i]
            if (i < worldSparks.size) {
                val sp = worldSparks[i]
                val progress = (sp.age / sp.lifetime).coerceIn(0f, 1f)
                setPropVisible(slot, true)
                val baseSize = when {
                    sp.isHeadshot -> 0.55f
                    sp.isGloo -> 0.42f
                    else -> 0.32f
                }
                val pulse = (baseSize * (0.5f + progress * 1.35f) * (1f - progress * 0.35f)) / sparkBoxRadius
                val ti = tm.getInstance(slot.instance.root)
                if (ti != 0) {
                    Matrix.setIdentityM(tempMat, 0)
                    Matrix.translateM(tempMat, 0, sp.x, sp.y, sp.z)
                    Matrix.rotateM(tempMat, 0, elapsedTime * 520f + sp.id * 47f, 0f, 1f, 0f)
                    Matrix.rotateM(tempMat, 0, sp.id * 29f, 1f, 0f, 1f)
                    Matrix.scaleM(tempMat, 0, pulse, pulse, pulse)
                    tm.setTransform(ti, tempMat)
                }
                when {
                    sp.isHeadshot -> tintInstance(slot.instance, 1.0f, 0.16f, 0.26f)
                    sp.isGloo -> tintInstance(slot.instance, 0.18f, 0.90f, 1.0f)
                    else -> tintInstance(slot.instance, 1.0f, 0.84f, 0.24f)
                }
            } else {
                setPropVisible(slot, false)
            }
        }
    }

    private fun tintInstance(instance: FilamentInstance, r: Float, g: Float, b: Float) {
        val rm = engine.renderableManager
        for (entity in instance.entities) {
            val ri = rm.getInstance(entity)
            if (ri == 0) continue
            for (p in 0 until rm.getPrimitiveCount(ri)) {
                try {
                    val mi = rm.getMaterialInstanceAt(ri, p)
                    mi.setParameter("baseColorFactor", r, g, b, 1.0f)
                } catch (_: Throwable) {}
            }
        }
    }

    private fun resolveRightHandPosition(
        slot: CharacterRenderSlot,
        fallbackX: Float,
        fallbackY: Float,
        fallbackZ: Float,
        rx: Float,
        rz: Float,
        fx: Float,
        fz: Float,
        isCrouching: Boolean
    ): Triple<Float, Float, Float> {
        if (slot.rightHandEntity != 0) {
            val tm = engine.transformManager
            val handInst = tm.getInstance(slot.rightHandEntity)
            if (handInst != 0) {
                tm.getWorldTransform(handInst, handMat)
                val hx = handMat[12]
                val hy = handMat[13]
                val hz = handMat[14]
                // Sanity-check against extreme bone bounds before accepting
                if (hy in (fallbackY - 0.5f)..(fallbackY + 2.6f)) {
                    return Triple(hx, hy, hz)
                }
            }
        }
        return Triple(
            fallbackX + rx * 0.36f + fx * 0.28f,
            fallbackY + (if (isCrouching) 0.85f else 1.24f),
            fallbackZ + rz * 0.36f + fz * 0.28f
        )
    }

    private fun syncLobbyShowcase(selectedSkin: CharacterSkin, equippedStyleId: String, map: TerrainMap, dt: Float) {
        combatantSlotMap.values.forEach { setSlotVisible(it, false) }
        planeSlot?.let { setPropVisible(it, false) }
        parachuteSlots.forEach { setPropVisible(it, false) }
        sectorBoxSlots.forEach { setPropVisible(it, false) }
        glooSlots.forEach { setPropVisible(it, false) }
        lootSlots.forEach { setPropVisible(it, false) }
        lootRingSlots.forEach { setPropVisible(it, false) }
        zoneRingSlot?.let { setPropVisible(it, false) }
        flashSlots.forEach { setPropVisible(it, false) }
        tracerSlots.forEach { setPropVisible(it, false) }
        sparkSlots.forEach { setPropVisible(it, false) }
        weaponPools.values.forEach { pool -> pool.forEach { setPropVisible(it, false) } }

        val activeSlot = if (selectedSkin == CharacterSkin.SOLDIER) lobbySoldierSlot else lobbyRivalSlot
        val inactiveSlot = if (selectedSkin == CharacterSkin.SOLDIER) lobbyRivalSlot else lobbySoldierSlot
        inactiveSlot?.let { setSlotVisible(it, false) }

        // Stand proudly on the sunlit Clock Tower plaza with the tower framing the background!
        val lx = 0f
        val lz = 14f
        val groundY = map.sampleHeight(lx, lz)
        activeSlot?.let { slot ->
            setSlotVisible(slot, true)
            applySkinStyle(slot, equippedStyleId)
            placeCharacter(slot, lx, groundY, lz, gameEngine.lobbyYawDeg)
            updateCharacterAnimation(slot, AnimState.IDLE, dt)

            // Show signature SCAR anchored to lobby character's right hand!
            weaponPools[WeaponType.SCAR]?.firstOrNull()?.let { ws ->
                setPropVisible(ws, true)
                val yr = Math.toRadians(gameEngine.lobbyYawDeg.toDouble())
                val fx = sin(yr).toFloat(); val fz = -cos(yr).toFloat()
                val rx = cos(yr).toFloat(); val rz = sin(yr).toFloat()
                val anchor = resolveRightHandPosition(slot, lx, groundY, lz, rx, rz, fx, fz, false)
                val ti = engine.transformManager.getInstance(ws.instance.root)
                if (ti != 0) {
                    Matrix.setIdentityM(tempMat, 0)
                    Matrix.translateM(tempMat, 0, anchor.first, anchor.second + 0.04f, anchor.third)
                    Matrix.rotateM(tempMat, 0, -gameEngine.lobbyYawDeg + 180f, 0f, 1f, 0f)
                    Matrix.rotateM(tempMat, 0, -28f, 1f, 0f, 0f)
                    Matrix.scaleM(tempMat, 0, 1.05f, 1.05f, 1.05f)
                    engine.transformManager.setTransform(ti, tempMat)
                }
            }
        }

        // Soft circular contact shadow beneath showcase character
        shadowSlots.firstOrNull()?.let { sh ->
            setPropVisible(sh, true)
            val ti = engine.transformManager.getInstance(sh.instance.root)
            if (ti != 0) {
                Matrix.setIdentityM(tempMat, 0)
                Matrix.translateM(tempMat, 0, lx, groundY + 0.04f, lz)
                Matrix.scaleM(tempMat, 0, 1.25f, 1f, 1.25f)
                engine.transformManager.setTransform(ti, tempMat)
            }
        }
        for (i in 1 until shadowSlots.size) setPropVisible(shadowSlots[i], false)

        val fog = view.fogOptions
        fog.color = floatArrayOf(0.42f, 0.72f, 0.94f)
        fog.density = 0.0018f
        fog.distance = 138f
        fog.maximumOpacity = 0.30f
        view.fogOptions = fog

        // Low cinematic lobby camera framing hero on right-left + Clock Tower towering behind!
        camera.setProjection(48.0, lastAspect, 0.15, 420.0, Camera.Fov.VERTICAL)
        camera.lookAt(
            -1.45, groundY + 1.50, lz + 4.1,
            0.55, groundY + 1.25, lz - 1.5,
            0.0, 1.0, 0.0
        )
    }

    private fun allocateCharacterSlot(skin: CharacterSkin): CharacterRenderSlot {
        val pool = if (skin == CharacterSkin.SOLDIER) soldierSlots else rivalSlots
        val used = combatantSlotMap.values.toSet()
        return pool.firstOrNull { it !in used && it != lobbySoldierSlot && it != lobbyRivalSlot } ?: pool.first()
    }

    private fun setSlotVisible(slot: CharacterRenderSlot, visible: Boolean) {
        if (visible && !slot.inScene) {
            scene.addEntities(slot.instance.entities); slot.inScene = true
        } else if (!visible && slot.inScene) {
            scene.removeEntities(slot.instance.entities); slot.inScene = false
        }
    }

    private fun setPropVisible(slot: PropRenderSlot, visible: Boolean) {
        if (visible && !slot.inScene) {
            scene.addEntities(slot.instance.entities); slot.inScene = true
        } else if (!visible && slot.inScene) {
            scene.removeEntities(slot.instance.entities); slot.inScene = false
        }
    }

    private fun placeCharacter(slot: CharacterRenderSlot, x: Float, y: Float, z: Float, yawDeg: Float) {
        val tm = engine.transformManager
        val ti = tm.getInstance(slot.instance.root)
        if (ti == 0) return
        Matrix.setIdentityM(tempMat, 0)
        Matrix.translateM(tempMat, 0, x, y, z)
        Matrix.rotateM(tempMat, 0, -yawDeg, 0f, 1f, 0f)
        Matrix.scaleM(tempMat, 0, slot.baseScale, slot.baseScale, slot.baseScale)
        Matrix.translateM(tempMat, 0, -slot.centerOffsetX, -slot.minYOffset, -slot.centerOffsetZ)
        tm.setTransform(ti, tempMat)
    }

    private fun updateCharacterAnimation(slot: CharacterRenderSlot, state: AnimState, dt: Float) {
        val animator = slot.instance.animator
        if (animator.animationCount == 0) return
        if (slot.lastAnim != state) {
            slot.prevAnim = slot.lastAnim
            slot.prevAnimTime = slot.animTime
            slot.lastAnim = state
            slot.animTime = 0f
            slot.crossFadeTimer = 0f
        }

        val currIdx = slot.animMap[state] ?: 0
        val currDur = animator.getAnimationDuration(currIdx).coerceAtLeast(0.1f)
        val currSpeed = animSpeedFor(state)
        slot.animTime += dt * currSpeed
        val currT = if (state == AnimState.DEATH || state == AnimState.JUMP) {
            slot.animTime.coerceAtMost(currDur - 0.02f)
        } else {
            slot.animTime % currDur
        }

        if (slot.crossFadeTimer < CROSS_FADE_SEC && slot.prevAnim != state) {
            slot.crossFadeTimer = (slot.crossFadeTimer + dt).coerceAtMost(CROSS_FADE_SEC)
            val prevIdx = slot.animMap[slot.prevAnim] ?: currIdx
            val prevDur = animator.getAnimationDuration(prevIdx).coerceAtLeast(0.1f)
            slot.prevAnimTime += dt * animSpeedFor(slot.prevAnim)
            val prevT = if (slot.prevAnim == AnimState.DEATH || slot.prevAnim == AnimState.JUMP) {
                slot.prevAnimTime.coerceAtMost(prevDur - 0.02f)
            } else {
                slot.prevAnimTime % prevDur
            }
            val alpha = (slot.crossFadeTimer / CROSS_FADE_SEC).coerceIn(0f, 1f)
            animator.applyAnimation(currIdx, currT)
            animator.applyCrossFade(prevIdx, prevT, alpha)
        } else {
            animator.applyAnimation(currIdx, currT)
        }
        animator.updateBoneMatrices()
    }

    private fun animSpeedFor(state: AnimState): Float = when (state) {
        AnimState.IDLE -> 1.0f
        AnimState.WALK -> 1.08f
        AnimState.JOG -> 1.32f
        AnimState.CROUCH -> 0.92f
        AnimState.JUMP -> 1.0f
        AnimState.DEATH -> 1.0f
    }

    private fun readAssetBytes(path: String): ByteBuffer? {
        return try {
            val bytes = context.assets.open(path).use { it.readBytes() }
            ByteBuffer.allocateDirect(bytes.size).apply { put(bytes); rewind() }
        } catch (_: Throwable) { null }
    }

    companion object {
        private const val CROSS_FADE_SEC = 0.18f
    }
}
