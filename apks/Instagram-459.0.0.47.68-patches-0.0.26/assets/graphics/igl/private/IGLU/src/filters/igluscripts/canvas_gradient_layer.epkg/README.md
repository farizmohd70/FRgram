# canvas_gradient_layer

`canvas_gradient_layer` draws a canvas background gradient on the GPU, in one pass and without sampling the media: a linear gradient or an elliptical radial gradient with 2 to 10 color stops. It follows the custom-gradient model and geometry of Edits iOS:

- Model: `BSLCanvasBackground.swift`.
- Drawing: `BSLCanvasBackgroundRenderer.swift`, which draws with Core Graphics.
- Both live in `fbobjc/Apps/Instagram/AppLibraries/Shared/Basel/BSLCanvasBackground/BSLCanvasBackground/`, as of D131011086.

It draws one gradient of the kinds the Edits gradient builder makes: linear, and radial (iOS's `.ellipse`). iOS's layering of several gradients and its rectangle-clipped radial (`.radial`) are not drawn. The filter is not in the effects tray: its manifest has no `legacyId` and no customization.

## Using it

- **Name:** resolve it by its stem, `canvas_gradient_layer`, like any IGLUScript filter (`IGLUScriptFilterFactory` loads `canvas_gradient_layer.epkg/canvas_gradient_layer.iglu`).
- **Parameters:** set them by name, as floats and float vectors (below). In C++ that is `getParameters().setFloat1(name, value)`, `setFloat2()` and `setFloat4()`; on Android, an IGLU media effect's float and float-array parameters (an array of 2 or 4 floats is a vector).
- **Drawing area:** draw the untransformed full-canvas quad (identity `content_transform`). The gradient is placed in the drawn quad's own coordinates (`textureCoordinate`), sized by the pass's output size, and y runs down from the quad's top edge. A transformed quad carries the gradient with it.
- **Input:** the runtime requires one: a pass with no inputs does not build, and the filter does not render without a default input. Bind any texture; a 1x1 dummy is enough. The shader never samples it, so its colors, alpha, size and `texture_transform` do not change the output.
- **Output:** the gradient alone. Where its colors are translucent the output is translucent, and where the gradient draws nothing (fewer than 2 stops, an unknown type) the output is transparent. What is drawn behind it is the host's to decide.
  - Colors leave through `toOutputFormat()`, so the host's output format decides premultiplication and HDR conversion. The shader reads the runtime's `igluWorkingAlphaPremultiplied` flag: working RGB is premultiplied on Metal, and on OpenGL/Vulkan with the `AlphaPremultOpenGL` feature, and the shader converts its straight colors to match.
  - Extended-sRGB components outside 0...1 survive only in a float target. The host picks the target format; an 8-bit target clamps them.

## Parameters

Values are clamped the way iOS's `BSLCanvasGradientLayer.validated()` clamps them, except where noted. Parameters are 32-bit floats, so iOS's `Double` values are narrowed when the host sets them.

| Parameter | Type | Default | Meaning |
|---|---|---|---|
| `gradient_type` | float | 0 | 0 linear (iOS `.linear`), 1 radial (iOS `.ellipse`, the gradient builder's radial). Floored. Any other value, or non-finite, draws nothing. |
| `stop_count` | float | 2 | Number of stops used. Floored and clamped to 0...10; NaN reads as 0. Fewer than 2 draws nothing. |
| `center` | vec2 | 0.5, 0.5 | Center as fractions of the width and of the height from the top. Clamped to 0...1; NaN reads as 0.5, infinities clamp to the bound. |
| `angle_degrees` | float | 0 | Linear direction. 0 is top to bottom, 90 left to right, 180 bottom to top, measured in pixels. Normalized mod 360; non-finite reads as 0. |
| `length` | float | 1 | Linear span as a share of the corner-to-corner span along the angle. Clamped to 0.02...2; NaN reads as 1. The end colors fill past both ends. |
| `radii` | vec2 | 0.5, 0.5 | Radial x and y radii as fractions of the shorter side, so a circle stays round on any canvas. Clamped to 0.02...3; NaN reads as 0.5. |
| `rotation_degrees` | float | 0 | Radial rotation, clockwise on the y-down canvas. Normalized mod 360; non-finite reads as 0. |
| `locations0`, `locations1` | vec4 | 0, 1, 1, 1; 1, 1, 1, 1 | Locations of stops 0 to 3 and 4 to 7. |
| `locations2` | vec2 | 1, 1 | Locations of stops 8 and 9. |
| `stop0` ... `stop9` | vec4 | stop 1 white, the others black; alpha 1 | A stop's red, green, blue and alpha. |

That is 20 parameters, 59 floats. For the stops:

- **Red, green, blue:** extended-sRGB components, not premultiplied. Any finite float is kept and not clamped; NaN and ±inf read as 0. iOS keeps them as given.
- **Alpha:** clamped to 0...1. NaN reads as 0.
- **Location:** clamped to 0...1. NaN reads as 0. Locations must not decrease; they are not sorted. Equal locations make a hard edge. Stops past the stop count are ignored.

## Geometry

Below, `p` is the pixel center in quad pixels, y down from the top edge, on a canvas `W` x `H`. `c` is the center times `(W, H)`, and `R(θ)` rotates clockwise by θ.

- **Linear:** direction `d = (sin angle, cos angle)` and `half = (|d.x|·W + |d.y|·H) / 2 · length`. The gradient parameter is `t = 0.5 + dot(p − c, d) / (2·half)`.
- **Radial:** `q = R(−rotation)·(p − c)` and `t = |q / (radii · min(W, H))|`. Past `t = 1` is the last color.
- **Color at t:** the first stop's color before the first location, and the last stop's color after the last location. In between, each segment interpolates its two stops' non-premultiplied components linearly.

## Limits

- **Core Graphics parity is not certified.** This shader interpolates non-premultiplied components. Whether Core Graphics does the same is assumed, not verified.
- **Metal is compiled but not run.** Metal is generated from the GLSL by shaderc, and the tests compile it. They render on Linux OpenGL (EGL) and Vulkan (Lavapipe) only.
- **The fragment shader uses 16 uniform rows on OpenGL,** the minimum OpenGL ES 2.0 guarantees: 15 vec4 rows (10 colors, 3 for locations and visibility, 2 for geometry and type) and one row holding the output size and the working-alpha flag. It references none of the base uniforms.

## Tests

- `filterfactory/igluscript_factory/tests/IGLUScriptCanvasGradientRenderTest.cpp` renders this script on EGL and Lavapipe and compares every pixel with a CPU model of the geometry above. It also checks that the bound input does not reach the output (and that a variant reading the input fails that check), counts the uniform rows, and compiles the shader to Metal.
- `filterfactory/igluscript_factory/tests/IGLUScriptCanvasGradientBenchmark.cpp` times it frame by frame on the same backends, optionally against a candidate script.
