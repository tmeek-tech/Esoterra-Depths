package com.explorationremix.client;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.client.dh.DeepView;
import com.explorationremix.client.dh.LodFog;
import com.explorationremix.config.ERClientConfig;
import com.explorationremix.registry.ERParticles;
import com.explorationremix.world.lava.LavaNet;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Each cave biome's air, on the client: fog that tints the distance in the biome's colour without hiding it, light
 * from glowing blocks tinted with the biome's colour (vanilla's is always warm), steam rising off hot pools, embers
 * off lava, the volcanic smoke of the Galleries and the Wasteland, pollen in daylight shafts, and drips falling from
 * ceilings. All of it is worked out from the biome and blocks around the camera, so every player on a server sees the
 * same.
 *
 * <p>Under a shader pack the fog and the light tint do not show: Complementary Reimagined (r5.9.3, Taran's) draws its own
 * grey cave fog, 0.9(1 - e^(-0.015 d)), and a border fog in the sky's colour, and reads vanilla's fog colour only with
 * the eye in lava or powder snow; its block light is always warm. So FOG_REACH and the biomes' fog colours are the look
 * without shaders, and a warm haze must come from particles and blocks: the Galleries' haze is their smoke.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class CaveAtmosphere {
    /** How far the fog lets you see in a biome, as a share of the configured fog distance. */
    private static final Map<ResourceKey<Biome>, Float> FOG_REACH = new HashMap<>();
    private static final ResourceKey<Biome> ROOTVAULTS = key("rootvaults"), SILVER_FERN_RIFT = key("silver_fern_rift"),
            IVORY_ROOT_CAVERN = key("ivory_root_cavern"), LANTERN_LAKE = key("lantern_lake"), EMBER_GARDENS = key("ember_gardens"),
            RUST_SPRINGS = key("rust_springs"), DEEP_BLUE_RIFT = key("deep_blue_rift"), ASURINE_GEODES = key("asurine_geodes"),
            BASALT_GALLERIES = key("basalt_galleries"), OBSIDIAN_TUBES = key("obsidian_tubes"),
            FROZEN_ROOTVAULTS = key("frozen_rootvaults"), SINKHOLE = key("sinkhole"), OASIS_HOLLOW = key("oasis_hollow"),
            FROST_FERN_GROTTO = key("frost_fern_grotto"), LUSH_FERN_RIFT = key("lush_fern_rift"), LUSH_ROOT_CAVERN = key("lush_root_cavern"),
            WASTELAND = key("wasteland"), ASH_HOLLOWS = key("ash_hollows"),
            CALDERA = key("caldera"), CAUSEWAY = key("causeway"), SCORIA_CANYONS = key("scoria_canyons"),
            SEEP_BEDS = key("seep_beds"), CHIMNEY_HALLS = key("chimney_halls"), VENT_DOMES = key("vent_domes"),
            PAINTED_CAVES = key("painted_caves"), GLOWWORM_CAVERNS = key("glowworm_caverns"),
            KUNZITE_HALLS = key("kunzite_halls"), LEPIDOLITE_GROTTO = key("lepidolite_grotto"), PITCHBLENDE_HOLLOWS = key("pitchblende_hollows"),
            CHROMITE_REEFS = key("chromite_reefs"), NICKEL_FALLS = key("nickel_falls"), COBALT_GARDENS = key("cobalt_gardens"),
            BLACKLIGHT_GROVES = key("blacklight_groves"), STARLIT_SEEPS = key("starlit_seeps"), PLUME_FIELDS = key("plume_fields");
    /** Create's ochrum, the desert caves' blobs (0.33.1): it trickles dust in the oasis hollows as their sandstone does. */
    private static final ResourceLocation OCHRUM = new ResourceLocation("create", "ochrum");

    /**
     * The colour light from glowing blocks takes in a biome, and how strongly: {r, g, b, strength}, and a fifth number, 1
     * where what glows there glows only dimly: the dim light then takes the colour in full and bright light little of it
     * (0 where left out: the brighter the light, the more colour). A sixth: how much the dim light is lifted, for pale rock
     * that throws it back (0 where left out).
     */
    private static final Map<ResourceKey<Biome>, float[]> LIGHT_TINT = new HashMap<>();

    static {
        FOG_REACH.put(ROOTVAULTS, 1.3F);
        FOG_REACH.put(SILVER_FERN_RIFT, 1.3F);
        FOG_REACH.put(IVORY_ROOT_CAVERN, 1.3F);
        FOG_REACH.put(LUSH_FERN_RIFT, 1.2F);   // the damp air under a jungle
        FOG_REACH.put(LUSH_ROOT_CAVERN, 1.25F);
        FOG_REACH.put(LANTERN_LAKE, 1.2F);
        FOG_REACH.put(EMBER_GARDENS, 1.0F);   // steam
        FOG_REACH.put(RUST_SPRINGS, 1.0F);    // steam
        FOG_REACH.put(DEEP_BLUE_RIFT, 1.2F);
        FOG_REACH.put(ASURINE_GEODES, 1.2F);
        // Without shaders, the Galleries' haze (0.5.1: "Volcanic Smoke"): the fog ends about 175 blocks out and thickens
        // from about 50, so the far side of the cavern (80 to 160 blocks) reads hazy but in sight. The Caldera is the
        // smokiest, the Causeway's open lava the clearest. Under the shader the smoke itself is the haze (class javadoc).
        FOG_REACH.put(BASALT_GALLERIES, 1.1F);
        FOG_REACH.put(OBSIDIAN_TUBES, 1.0F);
        FOG_REACH.put(WASTELAND, 0.9F);        // smoke, as the old Basalt Galleries
        FOG_REACH.put(ASH_HOLLOWS, 1.1F);      // the refuge's still air, clearer than the tunnels' smoke
        FOG_REACH.put(CALDERA, 1.0F);
        FOG_REACH.put(CAUSEWAY, 1.25F);
        FOG_REACH.put(SCORIA_CANYONS, 1.15F);
        FOG_REACH.put(FROZEN_ROOTVAULTS, 1.3F);
        FOG_REACH.put(SINKHOLE, 1.4F);
        FOG_REACH.put(OASIS_HOLLOW, 1.3F);
        FOG_REACH.put(FROST_FERN_GROTTO, 1.2F);
        FOG_REACH.put(PAINTED_CAVES, 1.5F);      // dry, clear air
        FOG_REACH.put(GLOWWORM_CAVERNS, 1.4F);   // the lights are to be seen right across a lake
        // Deep Gardens round 2, the vent field's bands: dark cool fog, the clearest in the chimneys' still air
        FOG_REACH.put(SEEP_BEDS, 1.1F);
        FOG_REACH.put(CHIMNEY_HALLS, 1.2F);
        FOG_REACH.put(VENT_DOMES, 1.0F);
        // 0.48.2, its other kinds of garden: the glowworms' air is the clearest, their lights and their pools seen far off
        FOG_REACH.put(BLACKLIGHT_GROVES, 1.1F);
        FOG_REACH.put(STARLIT_SEEPS, 1.35F);
        FOG_REACH.put(PLUME_FIELDS, 1.0F);
        // 0.47.0, the elements' caves: a Kunzite Hall is to be seen from end to end, the hollows' sallow air is thick
        FOG_REACH.put(KUNZITE_HALLS, 1.4F);
        FOG_REACH.put(LEPIDOLITE_GROTTO, 1.2F);
        FOG_REACH.put(PITCHBLENDE_HOLLOWS, 0.8F);
        FOG_REACH.put(CHROMITE_REEFS, 1.2F);
        FOG_REACH.put(NICKEL_FALLS, 1.15F);
        FOG_REACH.put(COBALT_GARDENS, 1.2F);
        // Cold blue in the Blue Reaches, red near the heat. The first Deep Gardens biomes and most of the upper caves keep
        // vanilla's warm light.
        LIGHT_TINT.put(DEEP_BLUE_RIFT, new float[]{0.42F, 0.62F, 1.0F, 0.85F});
        LIGHT_TINT.put(ASURINE_GEODES, new float[]{0.45F, 0.66F, 1.0F, 0.85F});
        LIGHT_TINT.put(net.minecraft.world.level.biome.Biomes.DEEP_DARK, new float[]{0.45F, 0.72F, 1.0F, 0.6F});
        LIGHT_TINT.put(RUST_SPRINGS, new float[]{1.0F, 0.52F, 0.32F, 0.55F});
        LIGHT_TINT.put(BASALT_GALLERIES, new float[]{1.0F, 0.5F, 0.28F, 0.5F});
        LIGHT_TINT.put(OBSIDIAN_TUBES, new float[]{1.0F, 0.5F, 0.4F, 0.45F});
        LIGHT_TINT.put(WASTELAND, new float[]{1.0F, 0.5F, 0.28F, 0.5F});
        LIGHT_TINT.put(CALDERA, new float[]{1.0F, 0.5F, 0.28F, 0.5F});
        LIGHT_TINT.put(CAUSEWAY, new float[]{1.0F, 0.5F, 0.28F, 0.5F});
        LIGHT_TINT.put(SCORIA_CANYONS, new float[]{1.0F, 0.5F, 0.28F, 0.5F});
        // The glowworms' dim light is their own light blue (vanilla's dim light is brown); a torch brings its warm light in.
        LIGHT_TINT.put(GLOWWORM_CAVERNS, new float[]{0.46F, 0.68F, 1.0F, 0.95F, 1});
        // The painted caves' light is the selenite's, near white, so that every layer shows its own colour (vanilla's dim light
        // turns them all brown), and their pale walls carry it on: the layers can be made out right across a hall.
        LIGHT_TINT.put(PAINTED_CAVES, new float[]{1.0F, 0.92F, 0.86F, 0.85F, 1, 1.4F});
        // A cool light under the Frost Fern Grotto's ice.
        LIGHT_TINT.put(FROST_FERN_GROTTO, new float[]{0.62F, 0.8F, 1.0F, 0.4F});
        // The elements' caves are lit by their minerals: near white with a breath of pink from the great crystals, so that
        // the pink ones, the green ones and the white rock keep their own colours; lilac off the mica; and a thin yellow
        // green in the hollows, until their reactor wakes (AWAKE_TINT). The metal reefs have less of the lava's red in
        // their light than the Galleries, or white, black, bronze and rose would all be brown.
        LIGHT_TINT.put(KUNZITE_HALLS, new float[]{1.0F, 0.84F, 0.94F, 0.8F, 1, 2.2F});
        LIGHT_TINT.put(LEPIDOLITE_GROTTO, new float[]{0.96F, 0.88F, 1.0F, 0.7F, 1, 4.4F});
        LIGHT_TINT.put(PITCHBLENDE_HOLLOWS, new float[]{0.96F, 1.0F, 0.7F, 0.7F, 1, 3.8F});
        LIGHT_TINT.put(CHROMITE_REEFS, new float[]{1.0F, 0.88F, 0.8F, 0.6F, 1, 2.4F});
        LIGHT_TINT.put(NICKEL_FALLS, new float[]{1.0F, 0.88F, 0.72F, 0.6F, 1, 3.4F});
        LIGHT_TINT.put(COBALT_GARDENS, new float[]{1.0F, 0.8F, 0.8F, 0.6F, 1, 2.4F});
        // Nothing warm in the vent field (Deep Gardens round 2): its light leans to its band's neon, light blue over the
        // seeps, violet in the chimneys, a magenta violet in the domes.
        LIGHT_TINT.put(SEEP_BEDS, new float[]{0.56F, 0.72F, 1.0F, 0.5F});
        LIGHT_TINT.put(CHIMNEY_HALLS, new float[]{0.7F, 0.52F, 1.0F, 0.5F});
        LIGHT_TINT.put(VENT_DOMES, new float[]{0.86F, 0.5F, 1.0F, 0.5F});
        // 0.48.2: a blue violet under the Blacklight Caps, the glowworms' own light blue in the Starlit Seeps as in the
        // caverns above, magenta round the small chimneys.
        LIGHT_TINT.put(BLACKLIGHT_GROVES, new float[]{0.55F, 0.42F, 1.0F, 0.75F});
        LIGHT_TINT.put(STARLIT_SEEPS, new float[]{0.46F, 0.68F, 1.0F, 0.95F, 1});
        LIGHT_TINT.put(PLUME_FIELDS, new float[]{0.95F, 0.5F, 0.95F, 0.5F});
    }

    private static ResourceKey<Biome> key(String id) {
        return ResourceKey.create(Registries.BIOME, new ResourceLocation(ExplorationRemix.MOD_ID, id));
    }

    /** The Pitchblende Hollows' light, fog and reach with their reactor awake (0.47.0): blue, and a little clearer. */
    private static final float[] AWAKE_TINT = {0.5F, 0.72F, 1.0F, 0.85F, 1, 3.2F};
    private static final int AWAKE_FOG = 0x6E9CF0;
    private static final float AWAKE_REACH = 1.0F;

    /** The light of a biome as it is now: {@link #LIGHT_TINT}'s, and in the hollows as blue as their reactor makes it. */
    private static float[] tintOf(ResourceKey<Biome> biome) {
        float[] t = LIGHT_TINT.get(biome);
        float awake = biome == PITCHBLENDE_HOLLOWS ? ReactorGlow.now() : 0;
        if (awake <= 0) return t;
        float[] out = new float[t.length];
        for (int i = 0; i < out.length; i++) out[i] = Mth.lerp(awake, t[i], AWAKE_TINT[i]);
        return out;
    }

    // Smoothed state, so the fog and light never jump at a biome border.
    private static float weight, reach = 1, r, g, b;
    private static volatile float tintR = 1, tintG = 1, tintB = 1, tintStrength, tintDim, tintLift;
    /** The brightest that things which only glow dimly ({@link #LIGHT_TINT}) light a block next to them. */
    private static final float DIM = 8;
    private static long lastFrame = -1, lastTintFrame = -1;

    private CaveAtmosphere() {}

    /** How much of the camera's air is cave fog, 0 to 1: 0 with the cave fog turned off (client.dh.DhLink reads it). */
    public static float fogShare() {
        return ERClientConfig.INSTANCE.caveFog.get() ? weight : 0;
    }

    /**
     * Whether the sky goes undrawn this frame (mixin.client.CaveSkyMixin). With the camera wholly in cave fog, what lies
     * past the fog's end is left undrawn: Embeddium's fog occlusion skips those chunks, and with Distant Horizons so does
     * the far land (client.dh.DhLink's FogReach and HideFar). Vanilla draws the sky first, so it showed through every
     * such gap, in the biome's sky colour: in the Basalt Galleries and the Deep Gardens far brighter than their dimmed
     * fog, holes that moved with the camera (0.39.5). With no sky the gaps keep the clear colour, which is the fog's own,
     * as vanilla does in thick fog and under blindness, and Embeddium under water. A shader pack draws its own sky and
     * fog, so it keeps its sky.
     */
    public static boolean hidesSky(Camera camera) {
        return fogShare() >= LodFog.WHOLLY && camera.getFluidInCamera() == FogType.NONE
                && !com.explorationremix.client.rune.aura.AuraDraw.Shaders.inUse();
    }

    // ============================================================================================== fog

    /** Updates the smoothed fog target from the biomes around the camera. Called once per frame from the colour event. */
    private static void sample(ClientLevel level, Camera camera) {
        BlockPos cam = camera.getBlockPosition();
        float w = 0, rr = 0, gg = 0, bb = 0, reachSum = 0;
        int n = 0;
        for (int dx = -4; dx <= 4; dx += 4) for (int dy = -4; dy <= 4; dy += 4) for (int dz = -4; dz <= 4; dz += 4) {
            Holder<Biome> h = level.getBiome(cam.offset(dx, dy, dz));
            n++;
            Float k = h.unwrapKey().map(FOG_REACH::get).orElse(null);
            if (k == null) continue;
            int c = h.value().getFogColor();
            float awake = h.is(PITCHBLENDE_HOLLOWS) ? ReactorGlow.now() : 0;
            if (awake > 0) k = Mth.lerp(awake, k, AWAKE_REACH);
            w += 1;
            rr += Mth.lerp(awake, (c >> 16) & 255, (AWAKE_FOG >> 16) & 255) / 255F;
            gg += Mth.lerp(awake, (c >> 8) & 255, (AWAKE_FOG >> 8) & 255) / 255F;
            bb += Mth.lerp(awake, c & 255, AWAKE_FOG & 255) / 255F;
            reachSum += k;
        }
        float targetW = w / n;
        // Open sky above (a ravine or a daylight shaft) hands the fog back to the sky.
        float sky = level.getBrightness(LightLayer.SKY, cam) / 15F;
        targetW *= 1 - 0.85F * sky * sky;
        long frame = System.nanoTime() / 16_000_000L;
        float k = lastFrame < 0 ? 1 : Math.min(1, (frame - lastFrame) * 0.06F);
        lastFrame = frame;
        weight += (targetW - weight) * k;
        if (w > 0) {
            // Darker than the biome colour, and darker still where nothing glows: the fog is lit by glowing things,
            // not by daylight, so an unlit cave fades into dusk rather than into a bright haze.
            float glow = level.getBrightness(LightLayer.BLOCK, cam) / 15F;
            float dim = 0.14F + 0.34F * glow;
            r += (rr / w * dim - r) * k;
            g += (gg / w * dim - g) * k;
            b += (bb / w * dim - b) * k;
            reach += (reachSum / w - reach) * k;
        }
    }

    /** Updates the smoothed light tint from the biomes around the camera, once per frame. */
    private static void sampleTint(ClientLevel level, Camera camera) {
        float tr = 0, tg = 0, tb = 0, ts = 0, td = 0, tl = 0;
        int n = 0;
        if (ERClientConfig.INSTANCE.caveLight.get()) {
            BlockPos cam = camera.getBlockPosition();
            for (int dx = -6; dx <= 6; dx += 6) for (int dy = -6; dy <= 6; dy += 6) for (int dz = -6; dz <= 6; dz += 6) {
                n++;
                float[] t = level.getBiome(cam.offset(dx, dy, dz)).unwrapKey().map(CaveAtmosphere::tintOf).orElse(null);
                if (t == null) continue;
                tr += t[0] * t[3];
                tg += t[1] * t[3];
                tb += t[2] * t[3];
                ts += t[3];
                if (t.length > 4) td += t[3] * t[4];
                if (t.length > 5) tl += t[3] * t[5];
            }
        }
        float targetS = n == 0 ? 0 : ts / n;
        long frame = System.nanoTime() / 16_000_000L;
        float k = lastTintFrame < 0 ? 1 : Math.min(1, (frame - lastTintFrame) * 0.04F);
        lastTintFrame = frame;
        tintStrength += (targetS - tintStrength) * k;
        if (ts > 0) {
            tintR += (tr / ts - tintR) * k;
            tintG += (tg / ts - tintG) * k;
            tintB += (tb / ts - tintB) * k;
            tintDim += (td / ts - tintDim) * k;
            tintLift += (tl / ts - tintLift) * k;
        }
    }

    /**
     * The lightmap colour for block light level {@code block} and sky light level {@code sky}, tinted toward the
     * biome's light colour. Keeps the brightness but where a biome lifts its dim light, and leaves daylight alone. ABGR in,
     * ABGR out.
     */
    public static int tintLightmap(int block, int sky, int abgr) {
        int out = tinted(block, sky, abgr);
        if (sky == 0) LIT[block] = out;
        return out;
    }

    /** The lightmap's colours out of daylight as they were last written, by the block light level. */
    private static final int[] LIT = new int[16];
    static { Arrays.fill(LIT, -1); }

    /** The colour (ABGR) that a face glowing by itself at a light level has where no daylight falls: white at most. */
    public static int litBy(int block) { return LIT[block]; }

    private static int tinted(int block, int sky, int abgr) {
        float s = tintStrength;
        if (s < 0.01F || block == 0 && tintDim < 0.01F) return abgr;
        // where only dim things glow, the dark between them takes the colour too
        float dim = block <= DIM ? 1 : 1 - 0.85F * (block - DIM) / (15F - DIM);
        float share = s * Mth.lerp(tintDim, block / 15F, dim) * (1 - (block == 0 ? 1 : 0.8F) * sky / 15F);
        int rr = abgr & 255, gg = (abgr >> 8) & 255, bb = (abgr >> 16) & 255;
        float lum = 0.299F * rr + 0.587F * gg + 0.114F * bb;
        float tl = 0.299F * tintR + 0.587F * tintG + 0.114F * tintB;
        float scale = tl > 0 ? lum / tl : 0, dark = (1 - block / 15F) * (1 - sky / 15F);
        scale *= 1 + tintLift * dark * dark;
        int nr = Mth.clamp((int) Mth.lerp(share, rr, tintR * scale), 0, 255);
        int ng = Mth.clamp((int) Mth.lerp(share, gg, tintG * scale), 0, 255);
        int nb = Mth.clamp((int) Mth.lerp(share, bb, tintB * scale), 0, 255);
        return (abgr & 0xFF000000) | nb << 16 | ng << 8 | nr;
    }

    @SubscribeEvent
    public static void fogColour(ViewportEvent.ComputeFogColor event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        sampleTint(mc.level, event.getCamera());
        if (!ERClientConfig.INSTANCE.caveFog.get()) return;
        Camera camera = event.getCamera();
        if (camera.getFluidInCamera() != FogType.NONE) return;
        sample(mc.level, camera);
        if (weight < 0.01F) return;
        event.setRed(Mth.lerp(weight, event.getRed(), r));
        event.setGreen(Mth.lerp(weight, event.getGreen(), g));
        event.setBlue(Mth.lerp(weight, event.getBlue(), b));
        // Distant Horizons' far land takes the same colour (client.dh.DhLink)
        LodFog.red = event.getRed();
        LodFog.green = event.getGreen();
        LodFog.blue = event.getBlue();
    }

    @SubscribeEvent
    public static void fogDistance(ViewportEvent.RenderFog event) {
        if (event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) return;
        boolean carryOn = LodFog.carryOn;
        if (!ERClientConfig.INSTANCE.caveFog.get() || (weight < 0.01F && !carryOn) || event.getType() != FogType.NONE) {
            LodFog.weight = 0;
            return;
        }
        float far = (float) (ERClientConfig.INSTANCE.fogDistance.get() * reach);
        float vanillaFar = event.getFarPlaneDistance(), vanillaNear = event.getNearPlaneDistance();
        if (carryOn) {
            // Distant Horizons draws on past the edge of the drawn world (client.dh.DhLink), so there is no edge to
            // hand over to: the fog closes in from Distant Horizons' own fog distance as the camera goes into the cave,
            // and the far land carries the same fog on (DhLink's fog, DeepView.lodFog).
            float f = DeepView.blend(weight, LodFog.baseFar, far);
            float n = DeepView.blend(weight, LodFog.baseNear, far * 0.3F);
            event.setFarPlaneDistance(f);
            event.setNearPlaneDistance(n);
            event.setCanceled(true);
            LodFog.near = n;
            LodFog.far = f;
            LodFog.edge = vanillaFar;
            LodFog.weight = weight;
            return;
        }
        LodFog.weight = 0;
        float near;
        if (far < vanillaFar) near = far * 0.3F;
        else {
            // A fog that would reach past the edge of the drawn world hands over to vanilla's edge fog across the next
            // quarter of the view distance, so the near plane never jumps when the smoothed reach crosses the edge (the
            // Basalt Galleries' reach of 1.2 to 1.45 sits right on it at render distance 12 and the default distance).
            float t = (far - vanillaFar) / (0.25F * vanillaFar);
            if (t >= 1) return;
            far = vanillaFar;
            near = Mth.lerp(t, vanillaFar * 0.3F, vanillaNear);
        }
        event.setFarPlaneDistance(Mth.lerp(weight, vanillaFar, far));
        event.setNearPlaneDistance(Mth.lerp(weight, vanillaNear, near));
        event.setCanceled(true);
    }

    // ============================================================================================== particles

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && !mc.isPaused())
            ReactorGlow.tick(mc.level.getBiome(mc.gameRenderer.getMainCamera().getBlockPosition()).is(PITCHBLENDE_HOLLOWS));
        if (!ERClientConfig.INSTANCE.caveParticles.get()) return;
        ClientLevel level = mc.level;
        Player player = mc.player;
        if (level == null || player == null || mc.isPaused()) return;
        RandomSource random = level.random;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos above = new BlockPos.MutableBlockPos();
        int px = player.getBlockX(), py = player.getBlockY(), pz = player.getBlockZ();
        Holder<Biome> here = level.getBiome(player.blockPosition());
        long time = level.getGameTime();
        if (smokeLevel.get() != level) {
            SmokeBudget.clear();
            smokeLevel = new WeakReference<>(level);
        }
        int budget = smokeBudget(mc);
        // The volcanic smoke's plumes: over the Galleries' lava, and from either layer up through the openings between
        // them (SmokeColumns).
        boolean inGalleries = galleries(here);
        if (inGalleries || here.is(WASTELAND) || here.is(ASH_HOLLOWS)) {
            LavaNet.Sync s = LavaWarnings.lastSync();
            BLOCKS.level = level;
            SmokeColumns.puff(BLOCKS, time, px, py, pz, inGalleries, s != null ? s.top() : SmokeColumns.UNKNOWN, s != null ? s.tableY() : 0,
                    (x, y, z, reach, over, plume, far) -> {
                        if (SmokeBudget.admit(plume, far, time, budget))
                            level.addAlwaysVisibleParticle(ERParticles.VOLCANIC_SMOKE.get(), true, x, y, z, reach, over, 0);
                    });
            BLOCKS.level = null;
        }
        if (!makersNear(level, px, py, pz, time)) return;
        for (int i = 0; i < 400; i++) {
            p.set(px + random.nextInt(49) - 24, py + random.nextInt(25) - 12, pz + random.nextInt(49) - 24);
            BlockState s = level.getBlockState(p);
            above.setWithOffset(p, 0, 1, 0);
            FluidState f = s.getFluidState();
            if (!f.isEmpty()) {
                if (!level.getBlockState(above).isAir()) continue;
                Holder<Biome> h = level.getBiome(p);
                if (f.is(FluidTags.WATER) && (h.is(EMBER_GARDENS) || h.is(RUST_SPRINGS))) {
                    // Steam off every hot pool.
                    if (random.nextFloat() < 0.35F)
                        level.addParticle(ERParticles.STEAM.get(), p.getX() + random.nextDouble(), p.getY() + 0.9, p.getZ() + random.nextDouble(), 0, 0, 0);
                } else if (f.is(FluidTags.LAVA) && (h.is(WASTELAND) || h.is(ASH_HOLLOWS) || galleries(h))) {
                    // Embers, and now and then a puff of smoke, off the lava near the player (more smoke in the Galleries;
                    // the plumes stand further out). In the Wasteland's low tunnels a puff soon meets the roof and
                    // spreads along it.
                    if (random.nextFloat() < 0.3F)
                        level.addParticle(ERParticles.EMBER.get(), p.getX() + random.nextDouble(), p.getY() + 1.0, p.getZ() + random.nextDouble(), 0, 0, 0);
                    if (random.nextFloat() < (galleries(h) ? 0.02F : 0.01F) && SmokeBudget.alive(time) < budget)
                        level.addAlwaysVisibleParticle(ERParticles.VOLCANIC_SMOKE.get(), true, p.getX() + random.nextDouble(), p.getY() + 1.1,
                                p.getZ() + random.nextDouble(), 0, 0.1, 0);
                }
                continue;
            }
            if (!s.isAir()) continue;
            BlockState up = level.getBlockState(above);
            if (up.isAir()) {
                // Pollen in a shaft of daylight in the Root Vaults, the sinkholes and the oasis hollows (the biomes are
                // only underground, so no surface check).
                if (random.nextFloat() < 0.08F && level.getBrightness(LightLayer.SKY, p) >= 13) {
                    Holder<Biome> h = level.getBiome(p);
                    if (h.is(ROOTVAULTS) || h.is(SINKHOLE) || h.is(OASIS_HOLLOW))
                        level.addParticle(ERParticles.POLLEN.get(), p.getX() + random.nextDouble(), p.getY() + random.nextDouble(), p.getZ() + random.nextDouble(), 0, 0, 0);
                }
                // 0.47.0: motes hanging in the great crystals' light, pink ones and a few green
                if (random.nextFloat() < 0.005F && level.getBiome(p).is(KUNZITE_HALLS)) {
                    boolean green = random.nextInt(5) == 0;
                    level.addParticle(ERParticles.SPORE.get(), p.getX() + random.nextDouble(), p.getY() + random.nextDouble(), p.getZ() + random.nextDouble(),
                            green ? 0.86 : 1.0, green ? 1.0 : 0.82, green ? 0.82 : 0.95);
                }
                continue;
            }
            // Under a ceiling: water drips in the Deep Gardens and the upper caves; dust trickles from the dry lands' rock in
            // the oasis hollows and the painted caves, in the colour of the layer it comes from (crumbles).
            if (random.nextFloat() < 0.02F && up.isFaceSturdy(level, above, net.minecraft.core.Direction.DOWN)) {
                Holder<Biome> h = level.getBiome(p);
                if (h.is(OASIS_HOLLOW) || h.is(PAINTED_CAVES)) {
                    if (crumbles(up))
                        level.addParticle(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.FALLING_DUST, up),
                                p.getX() + 0.2 + random.nextDouble() * 0.6, p.getY() + 0.95, p.getZ() + 0.2 + random.nextDouble() * 0.6, 0, 0, 0);
                } else if (h.is(LANTERN_LAKE) || h.is(EMBER_GARDENS) || h.is(RUST_SPRINGS) || h.is(IVORY_ROOT_CAVERN) || h.is(SILVER_FERN_RIFT)
                        || h.is(ROOTVAULTS) || h.is(SINKHOLE) || h.is(FROST_FERN_GROTTO) || h.is(LUSH_FERN_RIFT) || h.is(LUSH_ROOT_CAVERN)
                        || h.is(GLOWWORM_CAVERNS) || h.is(PITCHBLENDE_HOLLOWS) || h.is(LEPIDOLITE_GROTTO)) {
                    level.addParticle(ParticleTypes.DRIPPING_WATER, p.getX() + 0.2 + random.nextDouble() * 0.6, p.getY() + 0.95, p.getZ() + 0.2 + random.nextDouble() * 0.6, 0, 0, 0);
                }
            }
        }
    }

    /**
     * Rock that dust trickles from: sand and sandstone, the ochrum in it (0.33.1), and the painted layers' clay and
     * smooth sandstone (0.46.3).
     */
    private static boolean crumbles(BlockState rock) {
        return rock.is(net.minecraft.tags.BlockTags.SAND) || rock.is(net.minecraft.tags.BlockTags.TERRACOTTA)
                || rock.is(net.minecraft.world.level.block.Blocks.SANDSTONE) || rock.is(net.minecraft.world.level.block.Blocks.RED_SANDSTONE)
                || rock.is(net.minecraft.world.level.block.Blocks.SMOOTH_SANDSTONE) || rock.is(net.minecraft.world.level.block.Blocks.SMOOTH_RED_SANDSTONE)
                || OCHRUM.equals(net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(rock.getBlock()));
    }

    /** The biomes the loop over the blocks round the player makes something in (each of its biome tests). */
    private static final java.util.Set<ResourceKey<Biome>> MAKERS = java.util.Set.of(EMBER_GARDENS, RUST_SPRINGS, BASALT_GALLERIES,
            OBSIDIAN_TUBES, WASTELAND, ASH_HOLLOWS, CALDERA, CAUSEWAY, SCORIA_CANYONS, ROOTVAULTS, SINKHOLE, OASIS_HOLLOW,
            LANTERN_LAKE, IVORY_ROOT_CAVERN, SILVER_FERN_RIFT, FROST_FERN_GROTTO, LUSH_FERN_RIFT, LUSH_ROOT_CAVERN,
            PAINTED_CAVES, GLOWWORM_CAVERNS, KUNZITE_HALLS, LEPIDOLITE_GROTTO, PITCHBLENDE_HOLLOWS, CHROMITE_REEFS, NICKEL_FALLS,
            COBALT_GARDENS);
    /** Blocks the player may move from where the biomes were last looked over, and ticks between looks. */
    static final int NEAR_SLACK = 8, NEAR_EVERY = 40;
    private static WeakReference<ClientLevel> nearLevel = new WeakReference<>(null);
    private static long nearAt;
    private static int nearX, nearY, nearZ;
    private static boolean near;

    /**
     * Whether a biome the loop makes something in ({@link #MAKERS}) is near enough for its reads to find (0.38.1): every
     * cell of the biome map that a read within its reach of the player could be given (vanilla's blending looks one
     * cell further) and {@link #NEAR_SLACK} blocks more, looked over every {@link #NEAR_EVERY} ticks, and at once when
     * the player has moved that far. Where there is none (on the surface, in vanilla's caves and the quiet biomes) the
     * loop's 800 block reads a tick would find nothing to make, and are left out.
     */
    private static boolean makersNear(ClientLevel level, int px, int py, int pz, long time) {
        if (nearLevel.get() != level || time - nearAt >= NEAR_EVERY || time < nearAt
                || Math.abs(px - nearX) > NEAR_SLACK || Math.abs(py - nearY) > NEAR_SLACK || Math.abs(pz - nearZ) > NEAR_SLACK) {
            nearLevel = new WeakReference<>(level);
            nearAt = time;
            nearX = px;
            nearY = py;
            nearZ = pz;
            near = scanMakers(level, px, py, pz);
        }
        return near;
    }

    private static boolean scanMakers(ClientLevel level, int px, int py, int pz) {
        int r = 24 + NEAR_SLACK, ry = 12 + NEAR_SLACK;
        // vanilla's biome at a block blends the cells round (block - 2) / 4 and the next ones up
        int qx0 = (px - r - 2) >> 2, qx1 = ((px + r - 2) >> 2) + 1;
        int qy0 = (py - ry - 2) >> 2, qy1 = ((py + ry - 2) >> 2) + 1;
        int qz0 = (pz - r - 2) >> 2, qz1 = ((pz + r - 2) >> 2) + 1;
        for (int qx = qx0; qx <= qx1; qx++)
            for (int qz = qz0; qz <= qz1; qz++)
                for (int qy = qy0; qy <= qy1; qy++)
                    if (level.getNoiseBiome(qx, qy, qz).unwrapKey().map(MAKERS::contains).orElse(false)) return true;
        return false;
    }

    /** The Basalt Galleries' lifeless biomes, all over the one lava sea. */
    private static boolean galleries(Holder<Biome> h) {
        return h.is(BASALT_GALLERIES) || h.is(OBSIDIAN_TUBES) || h.is(CALDERA) || h.is(CAUSEWAY) || h.is(SCORIA_CANYONS)
                || h.is(CHROMITE_REEFS) || h.is(NICKEL_FALLS) || h.is(COBALT_GARDENS);
    }

    /** The level the smoke's count belongs to (a new one has none of the old one's puffs, and another clock). */
    private static WeakReference<ClientLevel> smokeLevel = new WeakReference<>(null);

    /** The blocks round the player, as the plumes read them. Client thread only. */
    private static final LevelBlocks BLOCKS = new LevelBlocks();

    private static final class LevelBlocks implements SmokeColumns.Blocks {
        ClientLevel level;
        private final BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();

        @Override
        public boolean open(int x, int y, int z) { return level.getBlockState(p.set(x, y, z)).isAir(); }

        @Override
        public boolean lava(int x, int y, int z) { return level.getBlockState(p.set(x, y, z)).getFluidState().is(FluidTags.LAVA); }
    }

    /** How many puffs of smoke may be alive: SmokeBudget.MAX, a half at "Decreased" particles, a quarter at "Minimal". */
    static int smokeBudget(Minecraft mc) {
        return switch (mc.options.particles().get()) {
            case ALL -> SmokeBudget.MAX;
            case DECREASED -> SmokeBudget.MAX / 2;
            case MINIMAL -> SmokeBudget.MAX / 4;
        };
    }
}
