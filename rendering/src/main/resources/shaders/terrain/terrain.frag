#ifdef GL_ES
precision mediump float;
#endif
uniform vec3 u_lightDir;
uniform float u_restricted;
varying vec3 v_normal;
varying vec3 v_color;
void main() {
    float light = 0.35 + 0.65 * max(dot(normalize(v_normal), normalize(-u_lightDir)), 0.0);
    vec3 base = mix(v_color, vec3(0.58, 0.12, 0.72), u_restricted);
    gl_FragColor = vec4(base * light, 1.0);
}
