package com.explorationremix.entity.body;

import com.explorationremix.ExplorationRemix;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/**
 * A dead player's body's message (2026-12-03): a game that has seen its ragdoll come to rest says where each of its six
 * pieces lies and how it is turned, so the server keeps the body lying that way for everyone ({@link PlayerBody#rest}).
 */
public final class BodyNet {
    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(new ResourceLocation(ExplorationRemix.MOD_ID, "bodies"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    /** How far a player may be from a body they report on (blocks). */
    static final double NEAR = 96.0;

    private BodyNet() {}

    public static void register() {
        CHANNEL.messageBuilder(Rest.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Rest::write).decoder(Rest::read).consumerMainThread(Rest::handle).add();
    }

    /** Body {@code id} has come to rest: its pieces' places in the world ({@code at}, x y z each) and turns ({@code q}, x y z w each). */
    public record Rest(int id, double[] at, float[] q) {
        public Rest {
            if (at.length != BodyPose.PIECES.length * 3 || q.length != BodyPose.PIECES.length * 4)
                throw new IllegalArgumentException("a body has " + BodyPose.PIECES.length + " pieces");
        }

        void write(FriendlyByteBuf b) {
            b.writeVarInt(id);
            for (double d : at) b.writeDouble(d);
            for (float f : q) b.writeFloat(f);
        }

        static Rest read(FriendlyByteBuf b) {
            int id = b.readVarInt();
            double[] at = new double[BodyPose.PIECES.length * 3];
            for (int i = 0; i < at.length; i++) at[i] = b.readDouble();
            float[] q = new float[BodyPose.PIECES.length * 4];
            for (int i = 0; i < q.length; i++) q[i] = b.readFloat();
            return new Rest(id, at, q);
        }

        void handle(Supplier<NetworkEvent.Context> ctx) {
            ctx.get().setPacketHandled(true);
            ServerPlayer p = ctx.get().getSender();
            if (p == null) return;
            Entity e = p.level().getEntity(id);
            if (!(e instanceof PlayerBody body) || p.distanceToSqr(body) > NEAR * NEAR) return;
            body.rest(at, q);
        }
    }
}
