#version 120

// Batched rounded rectangle vertex shader.
// gl_MultiTexCoord0 carries (localX, localY, width, height) in its four components.

void main() {
    gl_Position = gl_ModelViewProjectionMatrix * gl_Vertex;
    gl_TexCoord[0] = gl_MultiTexCoord0;
}