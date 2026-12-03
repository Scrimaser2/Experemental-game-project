attribute vec3 a_position;
attribute vec3 a_normal;
attribute vec3 a_color;
uniform mat4 u_projView;
uniform mat4 u_world;
varying vec3 v_normal;
varying vec3 v_color;
void main() { v_normal = a_normal; v_color = a_color; gl_Position = u_projView * u_world * vec4(a_position, 1.0); }
