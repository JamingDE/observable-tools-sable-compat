#version 150
uniform sampler2D Sampler0;
out vec4 fragColor;
void main() {
    vec3 base = texelFetch(Sampler0, ivec2(gl_FragCoord.xy), 0).rgb;
    float gray = dot(base, vec3(0.2126, 0.7152, 0.0722));
    fragColor = vec4(vec3(0.035 + 0.36 * gray), 1.0);
}
