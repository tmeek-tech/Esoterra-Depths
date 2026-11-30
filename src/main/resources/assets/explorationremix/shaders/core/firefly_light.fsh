#version 150

// The fireflies' light (FireflyLight), added onto the picture as eyes are (rendertype_eyes.fsh), drawn once the water
// is down. The depth test runs against the solid world alone, so only rock, creatures and the like hide a firefly.
// CoverDepth is the depth with the water (and glass, ice, particles) in it: where that lies in front of a firefly,
// its light fades over SOFT blocks behind the cover to THROUGH, about the share the game's water lets through, so a
// firefly's glow dipping under a pond's surface goes on under it, dimmed, rather than being cut off at the waterline.

uniform sampler2D Sampler0;
uniform sampler2D CoverDepth;

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform mat4 ProjMat;

in float vertexDistance;
in vec4 vertexColor;
in vec2 texCoord0;

out vec4 fragColor;

const float SOFT = 1.0;
const float THROUGH = 0.3;

float linear_fog_fade(float vertexDistance, float fogStart, float fogEnd) {
    if (vertexDistance <= fogStart) {
        return 1.0;
    } else if (vertexDistance >= fogEnd) {
        return 0.0;
    }

    return smoothstep(fogEnd, fogStart, vertexDistance);
}

// How far in front of the eye (blocks) a point with this depth is.
float view_distance(float depth) {
    return ProjMat[3][2] / (depth * 2.0 - 1.0 + ProjMat[2][2]);
}

void main() {
    float here = gl_FragCoord.z;
    float cover = texelFetch(CoverDepth, ivec2(gl_FragCoord.xy), 0).r;
    float through = 1.0;
    if (cover < here) {
        through = mix(1.0, THROUGH, smoothstep(0.0, SOFT, view_distance(here) - view_distance(cover)));
    }
    vec4 color = texture(Sampler0, texCoord0) * vertexColor;
    fragColor = color * ColorModulator * linear_fog_fade(vertexDistance, FogStart, FogEnd) * through;
}
