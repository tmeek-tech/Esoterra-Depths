package com.github.alexthe666.citadel.client.model;

/** A stand-in for Citadel's cube, for the tests only: its corners (pixels), by Citadel's names. */
public final class TabulaModelRenderUtils {
    private TabulaModelRenderUtils() {}

    public static final class ModelBox {
        public final float posX1, posY1, posZ1, posX2, posY2, posZ2;

        public ModelBox(float x, float y, float z, float w, float h, float d) {
            posX1 = x;
            posY1 = y;
            posZ1 = z;
            posX2 = x + w;
            posY2 = y + h;
            posZ2 = z + d;
        }
    }
}
