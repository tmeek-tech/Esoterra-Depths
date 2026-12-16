package com.explorationremix.client.dh;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.CaveAtmosphere;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.config.ERConfig;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.Shape;
import com.seibel.distanthorizons.api.DhApi;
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
 * (client.ClientSetup), through its API (7.1.0 and on: Distant Horizons 3.3.0 and on), with one mixin into it
 * (mixin.compat.DhColumnsMixin) and two of its own settings set while deep, never saved to its file.
 *
 * <p>Without it, deep underground, Distant Horizons fills every far cave in with rock (cave culling, on by default, below
 * y 60), spends its few slabs a column on the whole 1,104-block height when it does not, wipes out the cave fog (it
 * turns vanilla's terrain fog off), and draws the far land 256 chunks out, all of it behind the cave fog. So, while the
 * camera is in a deep layer:
 * <ul>
 *   <li>only that layer's zone of height is drawn far away (DeepView.zones, DhColumns), with cave culling off, and the
 *   far land is redrawn when the camera moves into another zone;</li>
 *   <li>while the camera is in cave fog vanilla's fog is kept on, so the cave fog shows, and it carries on into the far
 *   land (DeepView.lodFog) in the fog's colour;</li>
 *   <li>far land wholly behind the fog is left undrawn: past the fog's end a section at a time, and all of it when the
 *   fog ends at the edge of the drawn world.</li>
 * </ul>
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
    private static boolean vanillaFog, cullingOff, warnedCulling, warnedSetting;
    private static Shape shape, fallback;
    private static List<DeepView.Zone> zones = List.of();
    private static IDhApiConfigValue<Boolean> rendering, keepVanillaFog;
    private static IDhApiConfigValue<Integer> lodRadius;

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
        if (s != null) {
            Camera camera = mc.gameRenderer.getMainCamera();
            double y = camera.isInitialized() ? camera.getPosition().y : mc.player != null ? mc.player.getEyeY() : s.packFloor;
            want = DeepView.zoneAt(s, zones, y, zone);
        }
        if (want != zone) {
            setZone(want, level);
            redrawIn = level == null ? 0 : REDRAW_DELAY;
        }
        if (redrawIn > 0 && --redrawIn == 0) redraw();

        // vanilla's fog stays on (so the cave fog shows) from 1% cave fog, and goes off again under 0.5%
        float share = drawing && ERClientConfig.INSTANCE.dhFog.get() ? CaveAtmosphere.fogShare() : 0;
        boolean fog = share >= (vanillaFog ? 0.005F : 0.01F);
        if (fog != vanillaFog) setVanillaFog(fog);
        LodFog.carryOn = vanillaFog;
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

    private static void setZone(int z, ClientLevel level) {
        zone = z;
        if (z >= 0 && level != null && z < zones.size()) {
            DeepView.Zone k = zones.get(z);
            DhColumns.keep(level.getMinBuildHeight(), k.lo(), k.hi());
        } else {
            DhColumns.keepAll();
        }
        // cave culling would fill the layer's caves in again; it goes off only while a zone is kept
        boolean off = DhColumns.trimming();
        if (off != cullingOff) {
            cullingOff = off;
            setCaveCulling(off ? Boolean.FALSE : null);
        }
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
     * Distant Horizons' cave culling, which its API does not offer: set (false) or handed back to the player's own
     * setting (null) through its config entry's API value, which it never saves. 3.4.0 and on set it without redrawing
     * (this redraws itself, once); 3.3.0 redraws on its own a moment later.
     */
    private static void setCaveCulling(Boolean v) {
        try {
            Object entry = Class.forName(CULLING).getField("enableCaveCulling").get(null);
            try {
                entry.getClass().getMethod("setApiValueWithoutFiringEvents", Object.class, String.class).invoke(entry, v, NAME);
            } catch (NoSuchMethodException e) {
                entry.getClass().getMethod("setApiValue", Object.class).invoke(entry, v);
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!warnedCulling) {
                warnedCulling = true;
                ExplorationRemix.LOGGER.warn("Could not turn Distant Horizons' cave culling off in the deep layers; far caves may show filled in", e);
            }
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
