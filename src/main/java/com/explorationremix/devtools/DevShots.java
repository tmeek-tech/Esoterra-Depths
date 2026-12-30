package com.explorationremix.devtools;

import com.explorationremix.ExplorationRemix;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Development only, and only when the environment variable ER_SHOTS names a shot list: once a world is open (single
 * player, or a server where the player is an operator), takes a screenshot of each listed biome from the best view
 * /depths view finds, then quits. Each line of the list is "file-name biome [n]", "file-name biome [n] near x z" (the
 * view searched for round x z), "file-name @ x y z yaw pitch" for a picture from a chosen spot, or "file-name here
 * [ticks]" for a picture from where the camera is now, with no teleport: it waits that many client ticks (20 if not
 * given) for the server's messages and the particles they bring, then for the usual quiet and still view, but without
 * the least wait of ER_SHOTS_SETTLE (0.9.0, spec 6.7: a held quake or eruption, pictured from the spot the last view
 * left the camera at), or "file-name now [ticks]" for a picture from where the camera is after that many client ticks
 * (0 if not given) after the line before it, with no settling at all, once the renderer has no section left to build
 * (at most 40 ticks more): a moment that does not hold still, such as a block crashing down or a bomb's blast a few
 * ticks after it (the driver's breath of 40 ticks between lines is left out before it). Three more kinds of line take no picture: "! command" runs a command (for example "! remix lava
 * level 40", to set the Basalt Galleries' flood before the next pictures) and waits for its reply, "! wait ticks" idles
 * that many client ticks (to let the server finish work the last command started), and "! waitgame ticks" waits until
 * the level's game time has gone that many server ticks past the line's start (the rig's client runs slower than the
 * server, so a moment of an eruption is reached by the server's clock, not the client's). Steps for testing gear press, hold and release keys,
 * turn, pick a hotbar slot, show the HUD and snap a frame at once (see clientStep). Screenshots go to the game's
 * screenshots folder.
 */
@Mod.EventBusSubscriber(modid = ExplorationRemix.MOD_ID, value = Dist.CLIENT)
public final class DevShots {
    private static final String LIST = System.getenv("ER_SHOTS");
    /** The least ticks to wait at each view (ER_SHOTS_SETTLE), for slow renderers. */
    private static final int SETTLE = Integer.getInteger("er.shots.settle", envInt("ER_SHOTS_SETTLE", 300));
    /** How many chunks around the camera must be loaded before the picture (ER_SHOTS_RADIUS): 6, or more to be sure the
     * whole view is there, up to the render distance. */
    private static final int RADIUS = envInt("ER_SHOTS_RADIUS", 6);
    /** How many frames in a row the count of drawn sections must stand still before the picture (ER_SHOTS_FRAMES). */
    private static final int STILL_FRAMES = Math.max(1, envInt("ER_SHOTS_FRAMES", 20));
    /** Client ticks in the world before the list starts (ER_SHOTS_START): 200, or less for the rig's quick runs, whose
     * first picture waits for its ground anyway. */
    private static final int START = Math.max(20, envInt("ER_SHOTS_START", 200));
    /** After this many ticks at a view the picture is taken anyway, and the log and the shot list say it never settled. */
    private static final int GIVE_UP = Math.max(12000, SETTLE + 600);

    private static int envInt(String name, int fallback) {
        try {
            String v = System.getenv(name);
            return v == null ? fallback : Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /** A "here" line's wait for messages and particles when it gives none, in client ticks. */
    private static final int HERE_WAIT = 20;

    private enum Phase { WAIT_WORLD, SETUP, NEXT, VIEWING, HERE, NOW, SETTLING, SHOOT, COMMAND, WAITING, WAIT_GAME, DONE }

    private static Phase phase = Phase.WAIT_WORLD;
    private static List<String[]> shots;
    private static int index = -1, ticks, quiet, still, lastChunks, lastSections, frameCount, lastFrame, settleFrame, waitTicks;
    private static boolean gaveUp;
    /** The picture under way is a "here" one: it settles without the {@link #SETTLE} floor. */
    private static boolean here;
    /** The game time a "! waitgame" line waits for. */
    private static long gameUntil;
    private static volatile boolean viewDone;
    /** System chat lines received while the shots run (the view commands' replies), and the last of them. */
    private static volatile int replies;
    private static volatile String lastReply = "";
    private static int repliesBefore;
    private static double startX, startY, startZ;
    private static final List<String> log = new ArrayList<>();
    /** The slot of the open container screen whose tooltip is drawn as if hovered ("! tip slot n"), or -1. */
    private static int tipSlot = -1;
    /** "! fog n": the terrain fog pushed out to end n blocks off ("! fog off": the game's own), or -1. */
    private static float fogFar = -1;
    /** "! fogcolor r g b": the fog's and the backdrop's colour (0 to 1 each; "! fogcolor off": the game's own), or null. */
    private static float[] fogColor;

    private DevShots() {}

    /** "! tip slot n": that slot's tooltip, drawn where a pointer over it would show it, on every frame until "! tip off". */
    @SubscribeEvent
    public static void screenDrawn(net.minecraftforge.client.event.ScreenEvent.Render.Post e) {
        if (LIST == null || tipSlot < 0 || !(e.getScreen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> scr)) return;
        if (tipSlot >= scr.getMenu().slots.size()) return;
        net.minecraft.world.inventory.Slot slot = scr.getMenu().getSlot(tipSlot);
        if (!slot.hasItem()) return;
        e.getGuiGraphics().renderTooltip(Minecraft.getInstance().font, slot.getItem(), scr.getGuiLeft() + slot.x + 8, scr.getGuiTop() + slot.y + 8);
    }

    /**
     * "! fog n": the Nether's own fog closes in from a twentieth of the view distance and hides all by half of it (at most
     * 96 blocks), so a picture of a wall 30 blocks off shows mostly fog; this pushes it out for pictures of shapes (after
     * every other handler, the mod's cave fog too).
     */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST, receiveCanceled = true)
    public static void fog(net.minecraftforge.client.event.ViewportEvent.RenderFog e) {
        if (LIST == null || fogFar <= 0 || e.getMode() != net.minecraft.client.renderer.FogRenderer.FogMode.FOG_TERRAIN
                || e.getType() != net.minecraft.world.level.material.FogType.NONE) return;
        e.setNearPlaneDistance(fogFar * 0.75F);
        e.setFarPlaneDistance(fogFar);
        e.setCanceled(true);
    }

    /**
     * "! fogcolor r g b": night vision lifts the fog's colour to its brightest (the Nether's dark red turns bright red, a
     * soul sand valley's teal turns cyan), which shows as the backdrop once "! fog" pushes the fog out; this sets it.
     */
    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void fogColour(net.minecraftforge.client.event.ViewportEvent.ComputeFogColor e) {
        if (LIST == null || fogColor == null) return;
        e.setRed(fogColor[0]);
        e.setGreen(fogColor[1]);
        e.setBlue(fogColor[2]);
    }

    @SubscribeEvent
    public static void frame(TickEvent.RenderTickEvent e) {
        if (LIST != null && e.phase == TickEvent.Phase.END) frameCount++;
    }

    @SubscribeEvent
    public static void chat(net.minecraftforge.client.event.ClientChatReceivedEvent e) {
        if (LIST == null || !e.isSystem()) return;
        lastReply = e.getMessage().getString();
        replies++;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (LIST == null || e.phase != TickEvent.Phase.END || phase == Phase.DONE) return;
        Minecraft mc = Minecraft.getInstance();
        IntegratedServer server = mc.getSingleplayerServer();
        if (mc.level == null || mc.player == null || mc.getConnection() == null) return;
        boolean remote = server == null;
        ticks++;
        switch (phase) {
            case WAIT_WORLD -> {
                if (ticks < START) return;
                try {
                    shots = new ArrayList<>();
                    for (String line : Files.readAllLines(Path.of(LIST), StandardCharsets.UTF_8)) {
                        line = line.trim();
                        if (!line.isEmpty() && !line.startsWith("#")) shots.add(line.split("\\s+"));
                    }
                } catch (IOException ex) {
                    ExplorationRemix.LOGGER.error("[shots] cannot read {}", LIST, ex);
                    phase = Phase.DONE;
                    return;
                }
                mc.options.hideGui = true;
                mc.options.fov().set(80);
                // the Basalt Galleries' lava is held at its table too: rising lava and the warnings' shake never let a
                // view settle (and with the lava clock held no quake or eruption starts on its own). The camera player
                // is a spectator, so spectators are made actors: without that no debris falls and no Caldera erupts
                // round it when a command starts one
                String[] setup = {"time set noon", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
                        "gamerule doMobSpawning false", "weather clear", "remix lava level 0",
                        "remix quake spectators act"};
                if (remote) {
                    // /depths view generates chunks on the server thread, which can go quiet for longer than the
                    // client's 30 second read timeout. Give this test connection ten minutes instead.
                    io.netty.channel.Channel ch = mc.getConnection().getConnection().channel();
                    if (ch.pipeline().get("timeout") != null)
                        ch.pipeline().replace("timeout", "timeout", new io.netty.handler.timeout.ReadTimeoutHandler(600));
                    mc.getConnection().sendCommand("gamemode spectator");
                    for (String cmd : setup) mc.getConnection().sendCommand(cmd);
                } else {
                    server.execute(() -> {
                        ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
                        if (sp != null) sp.setGameMode(GameType.SPECTATOR);
                        for (String cmd : setup) run(server, null, cmd);
                    });
                }
                phase = Phase.NEXT;
                ticks = 0;
            }
            case NEXT -> {
                // a breath between lines, but none before a "now" line: its ticks count from the line before it
                boolean now = index + 1 < shots.size() && shots.get(index + 1).length >= 2 && shots.get(index + 1)[1].equals("now");
                if (ticks < 40 && !now) return;
                index++;
                if (index >= shots.size()) {
                    finish(mc);
                    return;
                }
                String[] s = shots.get(index);
                if (s[0].equals("!")) {
                    // a step without a picture: a command, a pause, or something the player does
                    if (s.length >= 2 && clientStep(mc, s)) {
                        // the next line follows at once (the game reads the keys in its next tick)
                        ticks = 39;
                        return;
                    }
                    if (s.length == 3 && s[1].equals("wait")) {
                        waitTicks = count(s[2], 0);
                        ExplorationRemix.LOGGER.info("[shots] {} of {}: waiting {} ticks", index + 1, shots.size(), waitTicks);
                        phase = Phase.WAITING;
                    } else if (s.length == 3 && s[1].equals("waitgame")) {
                        int n = count(s[2], 0);
                        gameUntil = mc.level.getGameTime() + n;
                        ExplorationRemix.LOGGER.info("[shots] {} of {}: waiting {} game ticks, until game time {}", index + 1, shots.size(), n,
                                gameUntil);
                        phase = Phase.WAIT_GAME;
                    } else if (s.length > 1) {
                        String command = String.join(" ", java.util.Arrays.copyOfRange(s, 1, s.length));
                        ExplorationRemix.LOGGER.info("[shots] {} of {}: command {}", index + 1, shots.size(), command);
                        repliesBefore = replies;
                        if (remote) mc.getConnection().sendCommand(command);
                        else server.execute(() -> run(server, server.getPlayerList().getPlayer(mc.player.getUUID()), command));
                        phase = Phase.COMMAND;
                    }
                    ticks = 0;
                    return;
                }
                if (s.length >= 2 && s[1].equals("now")) {
                    // a picture of a passing moment from where the camera is: no settling, only the sections built
                    waitTicks = s.length > 2 ? count(s[2], 0) : 0;
                    ExplorationRemix.LOGGER.info("[shots] {} of {}: now, after {} ticks", index + 1, shots.size(), waitTicks);
                    phase = Phase.NOW;
                    ticks = 0;
                    return;
                }
                if (s.length >= 2 && s[1].equals("here")) {
                    // a picture from where the camera is: no command, only a wait for the server's messages and their
                    // particles before the usual settling
                    waitTicks = s.length > 2 ? count(s[2], HERE_WAIT) : HERE_WAIT;
                    ExplorationRemix.LOGGER.info("[shots] {} of {}: here, after {} ticks", index + 1, shots.size(), waitTicks);
                    here = true;
                    phase = Phase.HERE;
                    ticks = 0;
                    return;
                }
                here = false;
                int near = java.util.Arrays.asList(s).indexOf("near");
                String cmd = s[1].equals("@") && s.length >= 7 ? "tp @s " + String.join(" ", java.util.Arrays.copyOfRange(s, 2, 7))
                        : near > 0 && near + 2 < s.length
                        ? "execute positioned " + s[near + 1] + " 64 " + s[near + 2] + " run remix view " + s[1] + (near > 2 ? " " + s[2] : "")
                        : "remix view " + s[1] + (s.length > 2 ? " " + s[2] : "");
                ExplorationRemix.LOGGER.info("[shots] {} of {}: {}", index + 1, shots.size(), cmd);
                viewDone = false;
                repliesBefore = replies;
                startX = mc.player.getX();
                startY = mc.player.getY();
                startZ = mc.player.getZ();
                if (remote) {
                    // On a server the command runs there; the view is ready when the server moves the player.
                    mc.getConnection().sendCommand(cmd);
                } else {
                    server.execute(() -> {
                        ServerPlayer sp = server.getPlayerList().getPlayer(mc.player.getUUID());
                        run(server, sp, cmd);
                        viewDone = true;
                    });
                }
                phase = Phase.VIEWING;
                ticks = 0;
            }
            case VIEWING -> {
                if (remote) {
                    // The server answers every view command (after moving the player, if it found a view); far views
                    // can take minutes while it generates the land round them.
                    if (replies == repliesBefore && ticks < 6000) return;
                    String reply = lastReply;
                    if (reply.startsWith("No ") || reply.startsWith("Unknown") || reply.startsWith("There ")) {
                        ExplorationRemix.LOGGER.info("[shots] skipped: {}", reply);
                        log.add(shots.get(index)[0] + ".png skipped: " + reply);
                        phase = Phase.NEXT;
                        ticks = 0;
                        return;
                    }
                } else if (!viewDone) return;
                settle();
            }
            case HERE -> {
                if (ticks < waitTicks) return;
                settle();
            }
            case NOW -> {
                if (ticks < waitTicks || !mc.levelRenderer.hasRenderedAllChunks() && ticks < waitTicks + 40) return;
                gaveUp = false;
                ExplorationRemix.LOGGER.info("[shots] now after {} ticks, build queue empty {}", ticks, mc.levelRenderer.hasRenderedAllChunks());
                phase = Phase.SHOOT;
                ticks = 0;
            }
            case SETTLING -> {
                // Let the chunks arrive, get lit and every section in view get built before the picture. On a busy server
                // the chunk count can stand still for seconds while chunks are still being generated, so every chunk
                // within RADIUS of the camera must be there too, for more than 80 ticks. And an empty build queue says
                // little: the renderer builds the sections in view a few at a time and finds the ones behind a section
                // only once that one is built, so the count of drawn sections must also stand still for STILL_FRAMES
                // frames. On a software renderer that takes minutes, and a shader shows its sky through every section
                // not drawn yet.
                int chunks = mc.level.getChunkSource().getLoadedChunksCount();
                int view = mc.options.getEffectiveRenderDistance();
                boolean all = missing(mc, Math.min(RADIUS, view)) == 0;
                boolean calm = all && mc.level.isLightUpdateQueueEmpty() && mc.levelRenderer.hasRenderedAllChunks() && chunks == lastChunks;
                lastChunks = chunks;
                quiet = calm ? quiet + 1 : 0;
                if (frameCount != lastFrame) {
                    lastFrame = frameCount;
                    int sections = mc.levelRenderer.countRenderedChunks();
                    still = calm && sections == lastSections ? still + 1 : 0;
                    lastSections = sections;
                }
                boolean settled = (here || ticks > SETTLE) && quiet > 80 && still >= STILL_FRAMES;
                if (settled || ticks > GIVE_UP) {
                    gaveUp = !settled;
                    net.minecraft.core.BlockPos eye = net.minecraft.core.BlockPos.containing(mc.player.getEyePosition());
                    ExplorationRemix.LOGGER.info("[shots] {} after {} ticks and {} frames, {} still: chunks within {} {}, missing within the "
                                    + "render distance {}: {}, sections drawn {}, build queue empty {}, light at the eye sky {} block {}",
                            settled ? "settled" : "gave up waiting", ticks, frameCount - settleFrame, still, Math.min(RADIUS, view), all,
                            view, missing(mc, view), lastSections, mc.levelRenderer.hasRenderedAllChunks(),
                            mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, eye),
                            mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, eye));
                    phase = Phase.SHOOT;
                    ticks = 0;
                }
            }
            case SHOOT -> {
                String name = shots.get(index)[0] + ".png";
                Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), msg -> {});
                String where = String.format(java.util.Locale.ROOT, "%s %.1f %.1f %.1f yaw %.0f pitch %.0f%s", name, mc.player.getX(), mc.player.getY(),
                        mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot(), gaveUp ? " (never settled)" : "");
                log.add(where);
                // the particles alive and the frame rate over the last wait, for the effects' cost
                ExplorationRemix.LOGGER.info("[shots] took {} (particles {}, fps {})", where, mc.particleEngine.countParticles(), mc.getFps());
                phase = Phase.NEXT;
                ticks = 0;
            }
            case COMMAND -> {
                // the command's reply (most commands answer at once; stop waiting after 200 ticks)
                if (replies == repliesBefore && ticks < 200) return;
                String reply = replies == repliesBefore ? "(no reply)" : lastReply;
                ExplorationRemix.LOGGER.info("[shots] command replied: {}", reply);
                log.add("! " + String.join(" ", java.util.Arrays.copyOfRange(shots.get(index), 1, shots.get(index).length)) + ": " + reply);
                phase = Phase.NEXT;
                ticks = 0;
            }
            case WAITING -> {
                if (ticks < waitTicks) return;
                phase = Phase.NEXT;
                // the next line follows at once: the wait was the pause
                ticks = 39;
            }
            case WAIT_GAME -> {
                // the game time comes from the server with every time update, a second apart; stop waiting after
                // GIVE_UP client ticks all the same
                if (mc.level.getGameTime() < gameUntil && ticks < GIVE_UP) return;
                if (mc.level.getGameTime() < gameUntil) {
                    ExplorationRemix.LOGGER.info("[shots] gave up waiting for game time {} (it is {})", gameUntil, mc.level.getGameTime());
                    log.add("! " + String.join(" ", java.util.Arrays.copyOfRange(shots.get(index), 1, shots.get(index).length))
                            + ": gave up at game time " + mc.level.getGameTime());
                }
                phase = Phase.NEXT;
                ticks = 0;
            }
            default -> {}
        }
    }

    /**
     * What the player does, for testing gear in the game: "! press use|attack|cast|inventory" (one click of that
     * key), "! hold use|attack|cast" and "! release use|attack|cast" (keep it held down until released), "! slot n" (hotbar slot
     * 0 to 8), "! look yaw pitch", "! gui on|off" (the hotbar and HUD), "! fov n" (the field of view, 30 to 110), "! fog n|off"
     * (the terrain fog pushed out to n blocks, or the game's own), "! fogcolor r g b|off" (the fog's colour), "!
     * hitboxes on|off" (the boxes swings land on),
     * "! view first|third|front" (the camera),
     * "! swing light|strong combo tau" (the player's own timed swing held still tau ticks in; "! swing off" lets go),
     * "! heave radius strength [tau]" (the ground heaving before the player as an axe's slam heaves it, held still tau
     * ticks in; "! heave off" lets go),
     * "! aura clock t" (the rune looks on weapons and armor held still at tick t of their clock; "! aura clock off" lets
     * go), "! aura sweep age" (every weapon's ready sweep held that many ticks in; "! aura sweep off" lets go; "flare"
     * is its old name), "! aura force
     * on|off" (every rune weapon in hand shows its look, whatever its energy),
     * "! tip slot n|off" (the open container screen's slot n shows its tooltip as if hovered, its lines logged),
     * "! table gear|choose|hover|set|out arg" (the enchanting table's rune view, open: show a piece of gear's sockets
     * (hand, helmet, chestplate, leggings or boots), choose a socket, hold the mouse over a socket, a risen rune, a box
     * of the gear column ("gear helmet"), a set of the tally ("set mend") or "out", set a rune, take one out), "! close" (the open screen), "! respawn" (a dead tester respawns), "! lid x y z open|shut" (a chest's lid there, on this client) and "! snap name"
     * (a picture of this very frame, without moving or settling, for things in flight and screens). False if the
     * line is none of these.
     */
    private static boolean clientStep(Minecraft mc, String[] s) {
        String what = s[1], arg = s.length > 2 ? s[2] : "";
        switch (what) {
            case "press", "hold", "release" -> {
                net.minecraft.client.KeyMapping key = switch (arg) {
                    case "use" -> mc.options.keyUse;
                    case "attack" -> mc.options.keyAttack;
                    case "inventory" -> mc.options.keyInventory;
                    case "cast" -> com.explorationremix.client.rune.RuneKeys.CAST;
                    // walking about (0.16.0, the fireflies: running through a flying swarm, creeping up on a landed one)
                    case "forward" -> mc.options.keyUp;
                    case "back" -> mc.options.keyDown;
                    case "left" -> mc.options.keyLeft;
                    case "right" -> mc.options.keyRight;
                    case "sprint" -> mc.options.keySprint;
                    case "sneak" -> mc.options.keyShift;
                    case "jump" -> mc.options.keyJump;
                    default -> null;
                };
                if (key == null) return false;
                if (!what.equals("release")) net.minecraft.client.KeyMapping.click(key.getKey());
                if (!what.equals("press")) key.setDown(what.equals("hold"));
            }
            case "slot" -> {
                try {
                    mc.player.getInventory().selected = Math.max(0, Math.min(8, Integer.parseInt(arg)));
                } catch (NumberFormatException ex) {
                    return false;
                }
            }
            case "look" -> {
                if (s.length < 4) return false;
                try {
                    float yaw = Float.parseFloat(s[2]), pitch = Float.parseFloat(s[3]);
                    mc.player.setYRot(yaw);
                    mc.player.setXRot(pitch);
                    mc.player.yRotO = yaw;
                    mc.player.xRotO = pitch;
                    mc.player.setYHeadRot(yaw);
                } catch (NumberFormatException ex) {
                    return false;
                }
            }
            case "gui" -> mc.options.hideGui = !arg.equals("on");
            case "fog" -> {
                try {
                    fogFar = arg.equals("off") ? -1 : Math.max(8, Float.parseFloat(arg));
                } catch (NumberFormatException ex) {
                    return false;
                }
            }
            case "fogcolor" -> {
                if (arg.equals("off")) fogColor = null;
                else {
                    if (s.length < 5) return false;
                    try {
                        fogColor = new float[]{Float.parseFloat(s[2]), Float.parseFloat(s[3]), Float.parseFloat(s[4])};
                    } catch (NumberFormatException ex) {
                        return false;
                    }
                }
            }
            // "! fov n" (30 to 110): the field of view, narrowed to look closer at something small, as a held weapon seen
            // from behind in third person; the shots start at 80
            case "fov" -> {
                try {
                    mc.options.fov().set(Math.max(30, Math.min(110, Integer.parseInt(arg))));
                } catch (NumberFormatException ex) {
                    return false;
                }
            }
            // "! hitboxes on|off": the boxes the game strikes and picks by (F3+B), parts' boxes too, so a picture can
            // show whether a creature is drawn where it can be hit
            case "hitboxes" -> mc.getEntityRenderDispatcher().setRenderHitBoxes(arg.equals("on"));
            case "swing" -> {
                // "! swing light|strong|jump combo tau [chain]": the player's own swing held still that many ticks in (with
                // "chain", a light one starts where the chain's swings before it left the hand, pressed as fast as they go; a
                // jump attack comes down 12 ticks in); "! swing off"
                if (arg.equals("off")) {
                    com.explorationremix.client.combat.SwingClient.devPose(com.explorationremix.combat.swing.SwingKind.LIGHT, 0, -1.0F, false);
                } else {
                    if (s.length < 5) return false;
                    try {
                        com.explorationremix.client.combat.SwingClient.devPose(arg.equals("strong") ? com.explorationremix.combat.swing.SwingKind.STRONG
                                : arg.equals("jump") ? com.explorationremix.combat.swing.SwingKind.JUMP
                                : com.explorationremix.combat.swing.SwingKind.LIGHT, Integer.parseInt(s[3]), Float.parseFloat(s[4]),
                                s.length > 5 && s[5].equals("chain"));
                    } catch (NumberFormatException ex) {
                        return false;
                    }
                }
            }
            case "strike" -> {
                // "! strike punch|chop|jab|forehand tau": the player's own blow with anything but a sword or an axe, held
                // still that many ticks in (2026-12-03); "! strike off"
                if (arg.equals("off")) {
                    com.explorationremix.client.combat.SwingClient.devStrike(com.explorationremix.client.combat.SwingStance.Strike.PUNCH, -1.0F);
                } else {
                    if (s.length < 4) return false;
                    try {
                        com.explorationremix.client.combat.SwingClient.devStrike(
                                com.explorationremix.client.combat.SwingStance.Strike.valueOf(arg.toUpperCase(java.util.Locale.ROOT)),
                                Float.parseFloat(s[3]));
                    } catch (IllegalArgumentException ex) {
                        return false;
                    }
                }
            }
            case "heave" -> {
                // "! heave radius strength [tau]": the ground heaves round the spot a block before the player as an axe's
                // slam heaves it (a shockwave that wide, that hard), every heave held still tau ticks in if given; "! heave
                // off" lets them go
                if (arg.equals("off")) {
                    com.explorationremix.entity.GroundHeave.devHold(-1.0F);
                } else {
                    if (s.length < 4 || mc.player == null || mc.level == null) return false;
                    try {
                        double radius = Double.parseDouble(arg);
                        float strength = Float.parseFloat(s[3]);
                        com.explorationremix.entity.GroundHeave.devHold(s.length > 4 ? Float.parseFloat(s[4]) : -1.0F);
                        net.minecraft.world.phys.Vec3 look = mc.player.getLookAngle();
                        net.minecraft.world.phys.Vec3 flat = new net.minecraft.world.phys.Vec3(look.x, 0.0, look.z);
                        net.minecraft.world.phys.Vec3 at = mc.player.position().add(0.0, 0.05, 0.0)
                                .add(flat.lengthSqr() < 1.0E-4 ? net.minecraft.world.phys.Vec3.ZERO : flat.normalize());
                        com.explorationremix.client.rune.fx.RuneFxClient.startHeave(mc.level, at, radius, strength);
                    } catch (NumberFormatException ex) {
                        return false;
                    }
                }
            }
            case "guardpose" -> {
                // "! guardpose armX armY armZ grip twist": the guard seen from outside posed outright (radians); "! guardpose off"
                if (arg.equals("off")) {
                    com.explorationremix.client.combat.SwingPoses.devGuard(null);
                } else {
                    if (s.length < 7) return false;
                    try {
                        float[] v = new float[5];
                        for (int i = 0; i < 5; i++) v[i] = Float.parseFloat(s[2 + i]);
                        com.explorationremix.client.combat.SwingPoses.devGuard(v);
                    } catch (NumberFormatException ex) {
                        return false;
                    }
                }
            }
            // "! poselog": the next guard pose set on a player's model, and the arm as its item is drawn, to the log
            case "poselog" -> com.explorationremix.client.combat.SwingPoses.devLog();
            case "skyward" -> {
                // "! skyward fp x y z yaw pitch roll" (first person, raised) or "! skyward tp armX armY armZ wrist turn" (from
                // outside) set Skyward's raised pose outright; "! skyward fp off", "! skyward tp off" (0.35.9)
                boolean fp = arg.equals("fp");
                if (!fp && !arg.equals("tp")) return false;
                if (s.length > 3 && s[3].equals("off")) {
                    if (fp) com.explorationremix.client.rune.skyward.SkywardPose.devHeld(null);
                    else com.explorationremix.client.rune.skyward.SkywardPose.devOutside(null);
                } else {
                    int n = fp ? 6 : 5;
                    if (s.length < 3 + n) return false;
                    try {
                        float[] v = new float[n];
                        for (int i = 0; i < n; i++) v[i] = Float.parseFloat(s[3 + i]);
                        if (fp) com.explorationremix.client.rune.skyward.SkywardPose.devHeld(v);
                        else com.explorationremix.client.rune.skyward.SkywardPose.devOutside(v);
                    } catch (NumberFormatException ex) {
                        return false;
                    }
                }
            }
            // "! bats": what this client holds of the Cave Bats colonies near, and how often they were drawn, to the log
            case "bats" -> com.explorationremix.client.render.BatColonyRenderer.devLog(mc);
            // "! crickets": the biome the tester stands in, the land over it, and how loud the crickets are there, to the log
            case "crickets" -> com.explorationremix.client.UpperCaveSounds.devLog(mc);
            // "! land_sounds": what lies round the tester on the surface and which of its sounds play how loud, to the log;
            // "! land_sounds soon": the small sounds that come minutes apart are due now, each where something can make it
            case "land_sounds" -> {
                if (arg.equals("soon")) com.explorationremix.client.LandCalls.devSoon();
                else com.explorationremix.client.LandSounds.devLog(mc);
            }
            case "aura" -> {
                if (s.length < 4) return false;
                String value = s[3];
                try {
                    switch (arg) {
                        case "clock" -> com.explorationremix.client.rune.aura.HeldAura.devClock(value.equals("off") ? -1.0F : Float.parseFloat(value));
                        case "sweep", "flare" -> com.explorationremix.client.rune.aura.HeldAura.devFlare(value.equals("off") ? -1.0F : Float.parseFloat(value));
                        case "force" -> com.explorationremix.client.rune.aura.HeldAura.devForce(value.equals("on"));
                        default -> {
                            return false;
                        }
                    }
                } catch (NumberFormatException ex) {
                    return false;
                }
            }
            case "view" -> mc.options.setCameraType(switch (arg) {
                case "third" -> net.minecraft.client.CameraType.THIRD_PERSON_BACK;
                case "front" -> net.minecraft.client.CameraType.THIRD_PERSON_FRONT;
                default -> net.minecraft.client.CameraType.FIRST_PERSON;
            });
            case "table" -> {
                // "! table gear|choose|hover|set|out arg": the enchanting table's rune view (RuneTableScreen.dev)
                if (!com.explorationremix.client.rune.table.RuneTableScreen.dev(arg,
                        s.length > 3 ? String.join(" ", java.util.Arrays.copyOfRange(s, 3, s.length)) : "")) return false;
            }
            case "close" -> {
                if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) mc.player.closeContainer();
                else if (mc.screen != null) mc.setScreen(null);
            }
            // "! respawn" (0.36.0): a dead tester presses the death screen's Respawn (the server's answer closes the screen)
            case "respawn" -> {
                if (mc.player != null && mc.player.isDeadOrDying()) mc.player.respawn();
            }
            // "! lid x y z open|shut" (0.30.0): the chest there opens or shuts its lid on this client alone, as if someone
            // had opened it, so a picture can show a lid open without the chest's screen in the way
            case "lid" -> {
                if (s.length < 6) return false;
                try {
                    BlockPos pos = new BlockPos(Integer.parseInt(s[2]), Integer.parseInt(s[3]), Integer.parseInt(s[4]));
                    if (mc.level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest)
                        chest.triggerEvent(1, s[5].equals("open") ? 1 : 0);
                    else ExplorationRemix.LOGGER.info("[shots] no chest at {}", pos);
                } catch (NumberFormatException ex) {
                    return false;
                }
            }
            case "tip" -> {
                // "! tip slot n" / "! tip off": a slot's tooltip drawn as if hovered (screenDrawn), its lines to the log
                if (arg.equals("off")) { tipSlot = -1; break; }
                if (!arg.equals("slot") || s.length < 4) return false;
                tipSlot = Integer.parseInt(s[3]);
                if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> scr && tipSlot < scr.getMenu().slots.size()) {
                    net.minecraft.world.item.ItemStack stack = scr.getMenu().getSlot(tipSlot).getItem();
                    StringBuilder lines = new StringBuilder();
                    for (net.minecraft.network.chat.Component c : net.minecraft.client.gui.screens.Screen.getTooltipFromItem(mc, stack)) {
                        lines.append(lines.length() == 0 ? "" : " | ").append(c.getString());
                    }
                    log.add("! tip slot " + tipSlot + ": " + lines);
                }
            }
            case "snap" -> {
                if (arg.isEmpty()) return false;
                String name = arg + ".png";
                Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(), msg -> {});
                String where = String.format(java.util.Locale.ROOT, "%s %.1f %.1f %.1f yaw %.0f pitch %.0f (snap%s)", name, mc.player.getX(),
                        mc.player.getY(), mc.player.getZ(), mc.player.getYRot(), mc.player.getXRot(),
                        mc.screen == null ? "" : ", screen " + mc.screen.getClass().getSimpleName());
                log.add(where);
                ExplorationRemix.LOGGER.info("[shots] snapped {}", where);
            }
            default -> {
                return false;
            }
        }
        ExplorationRemix.LOGGER.info("[shots] {} of {}: {}", index + 1, shots.size(), String.join(" ", java.util.Arrays.copyOfRange(s, 1, s.length)));
        if (!what.equals("snap")) log.add("! " + String.join(" ", java.util.Arrays.copyOfRange(s, 1, s.length)));
        return true;
    }

    /** Starts settling at the view the camera has now (after a view's teleport, or at once for a "here" line). */
    private static void settle() {
        phase = Phase.SETTLING;
        ticks = 0;
        quiet = 0;
        still = 0;
        lastChunks = -1;
        lastSections = -1;
        lastFrame = frameCount;
        settleFrame = frameCount;
    }

    /** A line's count of ticks, or {@code fallback} when it is not a number; never below 0. */
    private static int count(String word, int fallback) {
        try {
            return Math.max(0, Integer.parseInt(word));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    /** How many chunks within radius (a circle) of the camera the client has not got yet. */
    private static int missing(Minecraft mc, int radius) {
        int pcx = mc.player.getBlockX() >> 4, pcz = mc.player.getBlockZ() >> 4, n = 0;
        for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++)
                if (dx * dx + dz * dz <= radius * radius && mc.level.getChunkSource().getChunk(pcx + dx, pcz + dz,
                        net.minecraft.world.level.chunk.ChunkStatus.FULL, false) == null) n++;
        return n;
    }

    private static void run(IntegratedServer server, ServerPlayer player, String command) {
        CommandSourceStack src = server.createCommandSourceStack();
        if (player != null) src = src.withEntity(player).withPosition(player.position()).withLevel(player.serverLevel());
        server.getCommands().performPrefixedCommand(src, command);
    }

    private static void finish(Minecraft mc) {
        phase = Phase.DONE;
        try {
            Files.write(mc.gameDirectory.toPath().resolve("screenshots").resolve("shots_done.txt"), log, StandardCharsets.UTF_8);
        } catch (IOException ex) {
            ExplorationRemix.LOGGER.error("[shots] cannot write the shot log", ex);
        }
        ExplorationRemix.LOGGER.info("[shots] all done, quitting");
        mc.stop();
    }
}
