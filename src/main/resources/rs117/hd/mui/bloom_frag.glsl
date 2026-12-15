#version 330 core
uniform sampler2D sourceTexture;
uniform vec2 direction;
uniform float threshold;
uniform int passMode;
uniform float intensity;
uniform sampler2D bloomTexture;
in vec2 uv;
out vec4 fragColor;
vec3 extractBright(vec3 c) {
    float peak = max(c.r, max(c.g, c.b));
    return c * smoothstep(threshold, max(threshold + 0.15, 1.0), peak);
}
void main() {
    if (passMode == 0) {
        vec2 d = 0.5 / vec2(textureSize(sourceTexture, 0));
        vec3 c = extractBright(texture(sourceTexture, uv + vec2(d.x,d.y)).rgb);
        c += extractBright(texture(sourceTexture, uv + vec2(-d.x,d.y)).rgb);
        c += extractBright(texture(sourceTexture, uv + vec2(d.x,-d.y)).rgb);
        c += extractBright(texture(sourceTexture, uv - d).rgb);
        fragColor = vec4(c * 0.25, 1.0);
    } else if (passMode == 1) {
        vec3 c = texture(sourceTexture, uv).rgb * 0.227027;
        c += (texture(sourceTexture, uv + direction * 1.384615).rgb + texture(sourceTexture, uv - direction * 1.384615).rgb) * 0.316216;
        c += (texture(sourceTexture, uv + direction * 3.230769).rgb + texture(sourceTexture, uv - direction * 3.230769).rgb) * 0.070270;
        fragColor = vec4(c, 1.0);
    } else {
        vec4 base = texture(sourceTexture, uv);
        vec3 glow = texture(bloomTexture, uv).rgb * intensity;
        fragColor = vec4(base.rgb + glow * (1.0 - clamp(base.rgb, 0.0, 1.0)), base.a);
    }
}
