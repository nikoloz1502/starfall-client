#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;

out vec3 viewDir;

void main() {
    vec4 clip = ProjMat * ModelViewMat * vec4(Position, 1.0);
    // Push sky cube to the exact far depth plane (z/w = 0.999999) so LEQUAL depth test
    // renders Starfall sky ONLY on sky pixels (depth == 1.0) after Iris/Photon shaders finish!
    gl_Position = vec4(clip.xy, clip.w * 0.999999, clip.w);
    viewDir = Position;
}
