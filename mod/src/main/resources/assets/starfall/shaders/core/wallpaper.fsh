#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <starfall:panorama_art.glsl>

in vec2 uv;
out vec4 fragColor;

void main() {
    float flags=ColorModulator.w;
    vec2 resolution=vec2(182.*ColorModulator.z,182.);
    vec2 screen=flags>=4. ? (floor(uv*resolution)+.5)/resolution : uv;
    vec3 color=paintStarfall(screen,ColorModulator.z,ColorModulator.x,int(ColorModulator.y+.5));
    if(mod(flags,2.)>.5) {
        float light=dot(color,vec3(.299,.587,.114));
        color=mix(color,ModelOffset*(light*1.5+.04),.25);
    }
    fragColor=vec4(color,1.);
}
