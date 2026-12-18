package com.explorationremix.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.CherryParticle;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.core.particles.SimpleParticleType;

/**
 * Wisteria's petals (biome overhaul, Phase 2, 0.39.9): vanilla's cherry petal, its drift, spin and settling on the
 * ground, with wisteria's own sprites, purple or white (textures/particle/wisteria_petal_*, tools/plants_temperate.py).
 */
public final class WisteriaPetals extends CherryParticle {
    private WisteriaPetals(ClientLevel level, double x, double y, double z, SpriteSet sprites) {
        super(level, x, y, z, sprites);
    }

    public record Provider(SpriteSet sprites) implements ParticleProvider<SimpleParticleType> {
        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double dx, double dy, double dz) {
            return new WisteriaPetals(level, x, y, z, sprites);
        }
    }
}
