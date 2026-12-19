#version 150

uniform sampler2D Sampler0; // void_nebula_layer
uniform sampler2D Sampler1; // void_stars_layer

uniform vec4 ColorModulator;
uniform float GameTime;
uniform vec3 RiftCenter;
uniform vec3 RiftRight;
uniform vec3 RiftUp;
uniform vec3 RiftNormal;
uniform vec2 RiftState; // x = openProgress [0..1], y = collapseAlpha [0..1]

in vec3 vRelCam;
in vec2 vUv;
in vec4 vColor;

out vec4 fragColor;

vec2 rotate2d(vec2 p, float a) {
    float c = cos(a);
    float s = sin(a);
    return vec2(p.x * c - p.y * s, p.x * s + p.y * c);
}

vec2 projectParallaxLayer(vec3 rayDir, float depthOffset, float scale) {
    vec3 planeOrigin = RiftCenter - RiftNormal * depthOffset;
    float denom = dot(rayDir, -RiftNormal);
    float safeDenom = (denom >= 0.0) ? max(0.18, denom) : min(-0.18, denom);
    float t = dot(planeOrigin, -RiftNormal) / safeDenom;
    vec3 hit = rayDir * t - planeOrigin;
    return vec2(dot(hit, RiftRight), dot(hit, RiftUp)) * scale;
}

void main() {
    float mask = vColor.a;
    if (mask <= 0.005 || RiftState.y <= 0.005) {
        discard;
    }

    vec3 rayDir = normalize(vRelCam);
    float time = GameTime * 60.0;

    // 1. Deepest Abyss & Distant Starfield Layers (high virtual depth = rich 3D parallax)
    vec2 uvStarsFar = projectParallaxLayer(rayDir, 68.0, 0.012);
    uvStarsFar = rotate2d(uvStarsFar, time * 0.005);
    vec3 starsFar = texture(Sampler1, uvStarsFar).rgb;

    vec2 uvStarsMid = projectParallaxLayer(rayDir, 38.0, 0.018);
    uvStarsMid = rotate2d(uvStarsMid, -time * 0.010 + 0.7);
    vec3 starsMid = texture(Sampler1, uvStarsMid).rgb;

    // 2. Multi-Depth Swirling Void Nebula Layers
    vec2 uvNebDeep = projectParallaxLayer(rayDir, 46.0, 0.014);
    uvNebDeep += vec2(time * 0.008, -time * 0.005);
    vec3 nebDeep = texture(Sampler0, uvNebDeep).rgb;

    vec2 uvNebMid = projectParallaxLayer(rayDir, 22.0, 0.022);
    uvNebMid = rotate2d(uvNebMid, 0.42) + vec2(-time * 0.014, time * 0.009);
    vec3 nebMid = texture(Sampler0, uvNebMid).rgb;

    vec2 uvNebFore = projectParallaxLayer(rayDir, 8.0, 0.034);
    uvNebFore = rotate2d(uvNebFore, -0.35) + vec2(time * 0.022, time * 0.012);
    vec3 nebFore = texture(Sampler0, uvNebFore).rgb;

    // Luminous dimensional void cosmos + glowing amethyst-magenta nebula core
    vec3 voidCol = vec3(0.05, 0.01, 0.12);
    voidCol += starsFar * vec3(0.85, 0.72, 1.00) * 1.45;
    voidCol += nebDeep * vec3(0.58, 0.18, 0.96) * 1.95;
    voidCol += starsMid * vec3(1.00, 0.88, 1.00) * 1.60;
    voidCol += nebMid * vec3(0.92, 0.36, 1.00) * 2.15;
    voidCol += nebFore * vec3(1.00, 0.68, 1.00) * 1.45;

    // Brilliant magenta-violet rift energy rim along the jagged fracture perimeter (never muddy grey against twilight sky)
    float rimGlow = smoothstep(0.02, 0.34, mask) * (1.0 - smoothstep(0.34, 0.84, mask));
    vec3 rimTint = mix(vec3(0.70, 0.18, 1.00), vec3(1.00, 0.68, 1.00), vColor.r);
    voidCol = mix(rimTint * 0.95, voidCol, smoothstep(0.18, 0.62, mask));
    voidCol += rimTint * rimGlow * (1.25 + 0.30 * sin(time * 2.0));

    // Extra radiant surge during the 10-second sky-cracking ritual
    float crackBoost = mix(1.30, 1.05, smoothstep(0.0, 1.0, RiftState.x));
    voidCol = clamp(voidCol * crackBoost, 0.0, 1.35);

    float alpha = smoothstep(0.01, 0.32, mask) * RiftState.y;
    fragColor = vec4(voidCol, alpha) * ColorModulator;
}
