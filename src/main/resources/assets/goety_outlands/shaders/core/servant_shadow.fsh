#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform vec4 GroundPlane;
in vec2 uv;
out vec4 fragColor;

void main() {
    vec4 sampleColor = texture(Sampler0, uv);
    // Additive eye/glow layers can contribute RGB without writing alpha.
    float coverage = max(sampleColor.a, max(sampleColor.r, max(sampleColor.g, sampleColor.b)));
    if (coverage <= 0.0) discard;
    float depth = texture(Sampler1, uv).r;
    if (dot(GroundPlane, vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0)) < 0.0) discard;
    float luma = dot(sampleColor.rgb, vec3(0.2126, 0.7152, 0.0722)) / coverage;
    float shade = mix(0.035, 0.28, clamp(luma, 0.0, 1.0));
    fragColor = vec4(vec3(shade), 0.45 * coverage);
}
