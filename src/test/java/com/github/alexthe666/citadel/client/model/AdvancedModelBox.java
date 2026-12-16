package com.github.alexthe666.citadel.client.model;

import java.util.ArrayList;
import java.util.List;

/**
 * A stand-in for Citadel's model box, for the tests only: the fields Depths' ragdolls read and set, by Citadel's names,
 * and a few helpers of the tests' own to build one.
 */
public class AdvancedModelBox {
    public float rotationPointX, rotationPointY, rotationPointZ;
    public float rotateAngleX, rotateAngleY, rotateAngleZ;
    public float scaleX = 1.0F, scaleY = 1.0F, scaleZ = 1.0F;
    public float defaultPositionX, defaultPositionY, defaultPositionZ;
    public float defaultRotationX, defaultRotationY, defaultRotationZ;
    public boolean showModel = true;
    public boolean scaleChildren;
    public List<TabulaModelRenderUtils.ModelBox> cubeList = new ArrayList<>();
    public List<Object> childModels = new ArrayList<>();
    public String boxName = "";

    public AdvancedModelBox(String name, float x, float y, float z) {
        boxName = name;
        rotationPointX = x;
        rotationPointY = y;
        rotationPointZ = z;
    }

    public AdvancedModelBox cube(float x, float y, float z, float w, float h, float d) {
        cubeList.add(new TabulaModelRenderUtils.ModelBox(x, y, z, w, h, d));
        return this;
    }

    public AdvancedModelBox child(AdvancedModelBox c) {
        childModels.add(c);
        return this;
    }

    /** Its pose now kept as its rest (as Citadel's models do once they are made). */
    public void keepAsRest() {
        defaultPositionX = rotationPointX;
        defaultPositionY = rotationPointY;
        defaultPositionZ = rotationPointZ;
        defaultRotationX = rotateAngleX;
        defaultRotationY = rotateAngleY;
        defaultRotationZ = rotateAngleZ;
        for (Object c : childModels) ((AdvancedModelBox) c).keepAsRest();
    }

    public void setScale(float s) {
        scaleX = s;
        scaleY = s;
        scaleZ = s;
    }
}
