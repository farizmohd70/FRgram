uniform sampler2D sBrush;
uniform sampler2D sBackdrop;
uniform mediump vec2 uCanvasSize;

void main(void) {
    mediump vec2 uv = vec2(gl_FragCoord.x / uCanvasSize.x, 1.0 - gl_FragCoord.y / uCanvasSize.y);
    lowp float coverage = texture2D(sBrush, gl_PointCoord.xy).a;
    gl_FragColor = texture2D(sBackdrop, uv) * coverage;
}
