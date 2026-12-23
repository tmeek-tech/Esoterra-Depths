package com.explorationremix.client.dh;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.CaveAtmosphere;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.config.ERConfig;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.Shape;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.config.EDhApiVerticalQuality;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiFogFalloff;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiHeightFogMixMode;
import com.seibel.distanthorizons.api.interfaces.config.IDhApiConfigValue;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiCullingFrustum;
import com.seibel.distanthorizons.api.interfaces.override.rendering.IDhApiShadowCullingFrustum;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderProxy;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeDeferredRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeFogRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiCancelableEventParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiFogRenderParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiMutableFogRenderParam;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiMat4f;
import com.seibel.distanthorizons.coreapi.interfaces.dependencyInjection.IOverrideInjector;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;

import java.awt.Color;
import java.lang.reflect.Method;
import java.util.List;

/**
 * Makes Distant Horizons draw the deep world as it is (0.38.9). Loaded only when Distant Horizons is installed
 * (client.ClientSetup), through its API (7.1.0 and on: Distant Horizons 3.3.0 and on), with two mixins into it
 * (mixin.compat.DhColumnsMixin, DhFadeMixin) and two of its own settings set while deep, never saved to its file.
 *
 * <p>Without it, deep underground, Distant Horizons fills every far cave in with rock (cave culling, on by default, below
 * y 60), spends its few slabs a column on the whole 1,104-block height when it does not, wipes out the cave fog (it
 * turns vanilla's terrain fog off), and draws the far land 256 chunks out, all of it behind the cave fog. So, while the
 * camera is in a deep layer:
 * <ul>
 *   <li>only that layer's zone of height is drawn far away (DeepView.zones, DhColumns), with cave culling off, and the
 *   far land is redrawn when the camera moves into another zone;</li>
 *   <li>(0.39.3) each far column is fitted into the slabs Distant Horizons has for it with its caves open and its rock
 *   its own colour (ColumnSimplifier), and it gets more slabs (dhCaveDetail, its vertical quality, HIGH unless set);</li>
 *   <li>while the camera is in cave fog vanilla's fog is kept on, so the cave fog shows, and it carries on into the far
 *   land (DeepView.lodFog) in the fog's colour;</li>
 *   <li>far land wholly behind the fog is left undrawn: past the fog's end a section at a time, and all of it when the
 *   fog ends at the edge of the drawn world; then (0.39.5) neither the sky (client.CaveAtmosphere#hidesSky) nor Distant
 *   Horizons' fade of the farthest blocks into its far land (DhFadeMixin) is drawn either.</li>
 * </ul>
 * And (0.45.7) new far land is only made in the layers it can be seen from (FarCaves), which is most of its work saved.
 * Anything that goes wrong with Distant Horizons' side is logged once and left as Distant Horizons has it.
 */
public final class DhLink {
    private static final String NAME = "Esoterra: Depths";
    /** How long after the camera moves into another zone the far land is redrawn, in ticks. */
    private static final int REDRAW_DELAY = 20;
    private static final String CULLING = "com.seibel.distanthorizons.core.config.Config$Client$Advanced$Graphics$Culling";

    private static boolean started;
    private static int zone = DeepView.SURFACE;
    private static int redrawIn;
    private static boolean vanillaFog, cullingOff, warnedCulling, warnedSetting, warnedQuality;
    /** The vertical quality set while deep, or null while the player's own is used. */
    private static EDhApiVerticalQuality raisedTo;
    /** The vertical quality the slab counts were last worked out for. */
    private static EDhApiVerticalQuality slicesFor;
    private static Shape shape, fallback;
    private static List<DeepView.Zone> zones = List.of();
    private static IDhApiConfigValue<Boolean> rendering, keepVanillaFog;
    private static IDhApiConfigValue<Integer> lodRadius;
    private static IDhApiConfigValue<Boolean> caveCulling;
    private static IDhApiConfigValue<EDhApiVerticalQuality> verticalQuality;

    private DhLink() {}

    /** Hooks into Distant Horizons. Called once, on the client, when it is installed. */
    public static void start() {
        if (started) return;
        started = true;
        int major = DhApi.getApiMajorVersion(), minor = DhApi.getApiMinorVersion();
        if (major < 7) {
            ExplorationRemix.LOGGER.warn("Distant Horizons' API {}.{} is older than 7.1 (Distant Horizons 3.3.0): the deep layers are left to its own drawing", major, minor);
            return;
        }
        try {
            DhApi.events.bind(DhApiBeforeRenderEvent.class, new HideFar());
            DhApi.events.bind(DhApiBeforeDeferredRenderEvent.class, new HideFarDeferred());
            DhApi.events.bind(DhApiBeforeFogRenderEvent.class, new FarFog());
        } catch (RuntimeException | LinkageError e) {
            ExplorationRemix.LOGGER.warn("Could not hook Esoterra: Depths' cave fog into Distant Horizons", e);
        }
        try {
            DhApi.overrides.bind(IDhApiCullingFrustum.class, new FogReach(IDhApiCullingFrustum.class));
            DhApi.overrides.bind(IDhApiShadowCullingFrustum.class, new ShadowFogReach());
        } catch (RuntimeException | LinkageError e) {
            // the far land behind the fog is drawn; the rest still works
            ExplorationRemix.LOGGER.warn("Could not have Distant Horizons skip far land behind the cave fog", e);
        }
        FarCaves.start();
        MinecraftForge.EVENT_BUS.addListener(DhLink::tick);
        ExplorationRemix.LOGGER.info("Esoterra: Depths draws its deep layers through Distant Horizons' API {}.{}", major, minor);
    }

    // ============================================================================================== every tick

    private static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || DhApi.Delayed.configs == null) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        boolean drawing = level != null && drawing();
        Shape s = drawing && ERClientConfig.INSTANCE.dhLayers.get() ? shapeFor(level) : null;

        int want = DeepView.SURFACE;
        Vec3 at = null;
        if (s != null) {
            Camera camera = mc.gameRenderer.getMainCamera();
            at = camera.isInitialized() ? camera.getPosition() : mc.player != null ? mc.player.getEyePosition() : null;
            want = DeepView.zoneAt(s, zones, at != null ? at.y : s.packFloor, zone);
        }
        boolean reloads = false;
        if (want != zone) {
            // Distant Horizons redraws by itself after a change to its settings: then this does not redraw it again
            reloads = setZone(want, level);
            redrawIn = level == null || reloads ? 0 : REDRAW_DELAY;
        }
        if (!reloads && setQuality(DhColumns.trimming() ? wantedQuality() : null)) redrawIn = 0;
        if (redrawIn > 0 && --redrawIn == 0) redraw();
        updateSlices();

        // vanilla's fog stays on (so the cave fog shows) from 1% cave fog, and goes off again under 0.5%
        float share = drawing && ERClientConfig.INSTANCE.dhFog.get() ? CaveAtmosphere.fogShare() : 0;
        boolean fog = share >= (vanillaFog ? 0.005F : 0.01F);
        if (fog != vanillaFog) setVanillaFog(fog);
        LodFog.carryOn = vanillaFog;
        FarCaves.tick(level, s, zones, zone, at);
    }

    /** The deep world's shape when {@code level} is its overworld, or null. */
    private static Shape shapeFor(ClientLevel level) {
        if (level.dimension() != Level.OVERWORLD) return null;
        Shape s = DeepWorld.shape();
        if (s == null) {
            // on a server's client the world's own shape is the server's: this config's is the same when the floor is
            if (fallback == null) {
                try {
                    fallback = new Shape(ERConfig.INSTANCE.toSettings(), DeepWorld.packFloor());
                } catch (RuntimeException e) {
                    return null;
                }
            }
            s = fallback;
        }
        if (level.getMinBuildHeight() != s.floorY) return null;
        if (s != shape) {
            shape = s;
            zones = DeepView.zones(s);
        }
        return s;
    }

    /** @return whether Distant Horizons redraws the far land by itself (a setting of its own changed) */
    private static boolean setZone(int z, ClientLevel level) {
        zone = z;
        if (z >= 0 && level != null && z < zones.size()) {
            DeepView.Zone k = zones.get(z);
            DhColumns.keep(level.getMinBuildHeight(), k.lo(), k.hi());
        } else {
            DhColumns.keepAll();
        }
        // cave culling would fill the layer's caves in again; it goes off only while a zone is kept
        boolean off = DhColumns.trimming(), reloads = false;
        if (off != cullingOff) {
            cullingOff = off;
            reloads = setCaveCulling(off ? Boolean.FALSE : null);
        }
        // more slabs for the layer's caves while deep, the player's own again above
        if (setQuality(off ? wantedQuality() : null)) reloads = true;
        return reloads;
    }

    /** The vertical quality wanted while deep (dhCaveDetail), or null for the player's own. */
    private static EDhApiVerticalQuality wantedQuality() {
        ERClientConfig.CaveDetail d = ERClientConfig.INSTANCE.dhCaveDetail.get();
        if (d == ERClientConfig.CaveDetail.YOURS) return null;
        try {
            return EDhApiVerticalQuality.valueOf(d.name());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Sets Distant Horizons' vertical quality to {@code q} through its API (never saved to its settings), or hands it
     * back to the player's own (null). Never lowers the player's own.
     *
     * @return whether it changed (Distant Horizons then redraws the far land by itself)
     */
    private static boolean setQuality(EDhApiVerticalQuality q) {
        if (q == raisedTo) return false;
        try {
            if (verticalQuality == null) verticalQuality = DhApi.Delayed.configs.graphics().verticalQuality();
            if (q == null) {
                raisedTo = null;
                verticalQuality.clearValue();
                return true;
            }
            EDhApiVerticalQuality own = raisedTo == null ? verticalQuality.getValue() : verticalQuality.getTrueValue();
            if (own != null && own.ordinal() >= q.ordinal()) {
                // the player's own is as fine or finer: keep it
                if (raisedTo == null) return false;
                raisedTo = null;
                verticalQuality.clearValue();
                return true;
            }
            raisedTo = q;
            apiSet(verticalQuality, q);
            return true;
        } catch (RuntimeException | LinkageError e) {
            raisedTo = q;
            if (!warnedQuality) {
                warnedQuality = true;
                ExplorationRemix.LOGGER.warn("Could not set Distant Horizons' vertical quality for the deep layers", e);
            }
            return false;
        }
    }

    /** Tells DhColumns how many slabs a column keeps at each detail level, when Distant Horizons' quality changes. */
    private static void updateSlices() {
        EDhApiVerticalQuality q;
        try {
            if (verticalQuality == null) verticalQuality = DhApi.Delayed.configs.graphics().verticalQuality();
            q = verticalQuality.getValue();
        } catch (RuntimeException | LinkageError e) {
            q = null;
        }
        if (q == slicesFor) return;
        slicesFor = q;
        if (q == null) {
            DhColumns.slices(null);
            return;
        }
        int[] byDetail = new int[q.maxVerticalData.length];
        for (int d = 0; d < byDetail.length; d++) byDetail[d] = q.calculateMaxNumberOfVerticalSlicesAtDetailLevel((byte) d);
        DhColumns.slices(byDetail);
    }

    private static void redraw() {
        IDhApiRenderProxy proxy = DhApi.Delayed.renderProxy;
        if (proxy == null) return;
        try {
            // API 7.3.0 (Distant Horizons 3.4.0): keeps the far land drawn until each piece is rebuilt
            Method reload = IDhApiRenderProxy.class.getMethod("reloadRenderDataCache");
            reload.invoke(proxy);
            return;
        } catch (NoSuchMethodException e) {
            // older: clear it and rebuild
        } catch (ReflectiveOperationException | RuntimeException e) {
            ExplorationRemix.LOGGER.debug("Distant Horizons' reload failed, clearing instead", e);
        }
        try {
            proxy.clearRenderDataCache();
        } catch (RuntimeException e) {
            ExplorationRemix.LOGGER.warn("Could not have Distant Horizons redraw the far land", e);
        }
    }

    // ============================================================================================== settings

    private static boolean drawing() {
        try {
            if (rendering == null) rendering = DhApi.Delayed.configs.graphics().renderingEnabled();
            return Boolean.TRUE.equals(rendering.getValue());
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Distant Horizons' far land's radius in blocks, or 0. */
    static float lodBlocks() {
        try {
            if (lodRadius == null) lodRadius = DhApi.Delayed.configs.graphics().chunkRenderDistance();
            Integer chunks = lodRadius.getValue();
            return chunks == null ? 0 : chunks * 16F;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private static void setVanillaFog(boolean on) {
        vanillaFog = on;
        try {
            if (keepVanillaFog == null) keepVanillaFog = DhApi.Delayed.configs.graphics().fog().enableVanillaFog();
            if (on) apiSet(keepVanillaFog, Boolean.TRUE);
            else keepVanillaFog.clearValue();
        } catch (RuntimeException e) {
            vanillaFog = false;
            if (!warnedSetting) {
                warnedSetting = true;
                ExplorationRemix.LOGGER.warn("Could not keep vanilla's fog on under Distant Horizons; the cave fog won't show with it", e);
            }
        }
    }

    /** Sets an API value, naming this mod where the API takes a name (7.2.0 and on). */
    private static <T> void apiSet(IDhApiConfigValue<T> value, T v) {
        try {
            Method named = IDhApiConfigValue.class.getMethod("setValue", Object.class, String.class);
            named.invoke(value, v, NAME);
            return;
        } catch (NoSuchMethodException e) {
            // 7.1.0
        } catch (ReflectiveOperationException e) {
            ExplorationRemix.LOGGER.debug("Distant Horizons' named setValue failed", e);
        }
        value.setValue(v);
    }

    /**
     * Distant Horizons' cave culling, set (false) or handed back to the player's own setting (null) through its API
     * (graphics().caveCullingEnabled(), API 7.1 and on), which it never saves. Before 0.39.3 this went to its config
     * entry's API value by reflection, as {@code setApiValue(Object)} (3.3.0) or {@code
     * setApiValueWithoutFiringEvents(Object, String)} (3.4.0): Distant Horizons 3.3.3 has neither (it takes {@code
     * setApiValue(Object, String)}), so cave culling stayed on and every far cave was filled in. That way stays as the
     * fallback, with all three.
     *
     * @return whether Distant Horizons redraws the far land by itself for it
     */
    private static boolean setCaveCulling(Boolean v) {
        RuntimeException apiFailure = null;
        try {
            if (caveCulling == null) caveCulling = DhApi.Delayed.configs.graphics().caveCullingEnabled();
            if (v == null) caveCulling.clearValue();
            else apiSet(caveCulling, v);
            return true;
        } catch (RuntimeException e) {
            apiFailure = e;
        } catch (LinkageError e) {
            // older API: the config entry below
        }
        try {
            Object entry = Class.forName(CULLING).getField("enableCaveCulling").get(null);
            Class<?> c = entry.getClass();
            for (Method m : c.getMethods()) {
                if (m.getName().equals("setApiValueWithoutFiringEvents") && m.getParameterCount() == 2) {
                    m.invoke(entry, v, NAME);
                    return false;
                }
            }
            for (Method m : c.getMethods()) {
                if (m.getName().equals("setApiValue") && m.getParameterCount() == 2) {
                    m.invoke(entry, v, NAME);
                    return true;
                }
            }
            c.getMethod("setApiValue", Object.class).invoke(entry, v);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!warnedCulling) {
                warnedCulling = true;
                if (apiFailure != null) e.addSuppressed(apiFailure);
                ExplorationRemix.LOGGER.warn("Could not turn Distant Horizons' cave culling off in the deep layers; far caves may show filled in", e);
            }
            return false;
        }
    }

    // ============================================================================================== Distant Horizons' hooks

    /** Skips drawing the far land when the cave fog would cover all of it. */
    static final class HideFar extends DhApiBeforeRenderEvent {
        @Override
        public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> event) {
            if (LodFog.hidden()) event.cancelEvent();
        }
    }

    /** The same for the deferred (translucent) pass. */
    static final class HideFarDeferred extends DhApiBeforeDeferredRenderEvent {
        @Override
        public void beforeRender(DhApiCancelableEventParam<DhApiRenderParam> event) {
            if (LodFog.hidden()) event.cancelEvent();
        }
    }

    /** Carries the cave fog on into the far land. */
    static final class FarFog extends DhApiBeforeFogRenderEvent {
        @Override
        public void beforeRender(DhApiCancelableEventParam<DhApiBeforeFogRenderEvent.EventParam> event) {
            DhApiBeforeFogRenderEvent.EventParam p = event.value;
            float lod = lodBlocks();
            if (p == null || lod <= 0) return;
            DhApiFogRenderParam own = p.getOriginalFogRenderParam();
            if (own != null) {
                // what the cave fog closes in from (CaveAtmosphere.fogDistance)
                float n = Math.max(0, own.getFarFogStartPercent()) * lod;
                LodFog.baseNear = n;
                LodFog.baseFar = Math.max(n + 16, own.getFarFogEndPercent() * lod);
            }
            if (!LodFog.active()) return;
            float near = LodFog.near, far = LodFog.far;
            float[] f = DeepView.lodFog(near, far, LodFog.edge);
            float start = f == null ? near : f[0], end = f == null ? far : f[1];
            DhApiMutableFogRenderParam fog = p.getFogRenderParam();
            fog.setFogColor(new Color(unit(LodFog.red), unit(LodFog.green), unit(LodFog.blue)));
            fog.setFarFogFalloff(EDhApiFogFalloff.LINEAR);
            fog.setFarFogStartPercent(start / lod);
            fog.setFarFogEndPercent(Math.max(end, start + 1) / lod);
            fog.setFarFogMinThickness(0);
            fog.setFarFogMaxThickness(1);
            fog.setFarFogDensity(1);
            // no height fog: the cave fog is by distance across the ground, as vanilla's is far out
            fog.setHeightFogMixingMode(EDhApiHeightFogMixMode.CYLINDRICAL);
        }

        private static float unit(float v) {
            return Math.max(0, Math.min(1, v));
        }
    }

    /**
     * Leaves undrawn the far sections wholly past the cave fog's end, as long as the camera is wholly in it, and leaves
     * everything else to the frustum it stands in front of: the next one down in priority (a shader mod's, which binds
     * at the default 10) or Distant Horizons' own. Distant Horizons keeps one frustum a priority and quietly drops the
     * old one when another binds at the same, so this takes a priority of its own, {@link #PRIORITY}.
     */
    static class FogReach implements IDhApiCullingFrustum {
        static final int PRIORITY = 24;
        private final Class<? extends IDhApiCullingFrustum> key;
        private IDhApiCullingFrustum under;
        private double camX, camZ, reach = -1;

        FogReach(Class<? extends IDhApiCullingFrustum> key) {
            this.key = key;
        }

        @Override
        public int getPriority() {
            return PRIORITY;
        }

        @Override
        public void update(int worldMinBlockY, int worldMaxBlockY, DhApiMat4f worldViewProjection) {
            IDhApiCullingFrustum o = under = under();
            if (o != null) o.update(worldMinBlockY, worldMaxBlockY, worldViewProjection);
            double r = LodFog.reach();
            if (r >= 0) {
                Camera camera = Minecraft.getInstance().gameRenderer.getMainCamera();
                Vec3 at = camera.getPosition();
                camX = at.x;
                camZ = at.z;
            }
            reach = r;
        }

        @Override
        public boolean intersects(int lodBlockPosMinX, int lodBlockPosMinZ, int lodBlockWidth, int lodDetailLevel) {
            if (reach >= 0 && DeepView.pastFog(camX, camZ, lodBlockPosMinX, lodBlockPosMinZ, lodBlockWidth, reach)) return false;
            IDhApiCullingFrustum o = under;
            return o == null || o.intersects(lodBlockPosMinX, lodBlockPosMinZ, lodBlockWidth, lodDetailLevel);
        }

        /** The frustum next under this one, looked up each frame, since a shader mod binds and unbinds its own. */
        private IDhApiCullingFrustum under() {
            for (int p = PRIORITY - 1; p >= IOverrideInjector.MIN_NON_CORE_OVERRIDE_PRIORITY; p--) {
                IDhApiCullingFrustum o = DhApi.overrides.get(key, p);
                if (o != null && o != this) return o;
            }
            IDhApiCullingFrustum o = DhApi.overrides.get(key, IOverrideInjector.CORE_PRIORITY);
            return o == this ? null : o;
        }
    }

    /** The same for a shader pack's shadow pass. */
    static final class ShadowFogReach extends FogReach implements IDhApiShadowCullingFrustum {
        ShadowFogReach() {
            super(IDhApiShadowCullingFrustum.class);
        }
    }
}
