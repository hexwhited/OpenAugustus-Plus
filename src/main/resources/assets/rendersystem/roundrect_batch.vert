#version 120

// Batched rounded rectangle vertex shader.
// gl_MultiTexCoord0 carries the local pixel position inside the rect (0..w, 0..h).
// gl_MultiTexCoord1 carries the rect size (w, h).

void main() {
    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;
    gl_TexCoord[0] = gl_MultiTexCoord0;
    gl_TexCoord[1] = gl_MultiTexCoord1;
    gl_FrontColor = gl_Color;
}