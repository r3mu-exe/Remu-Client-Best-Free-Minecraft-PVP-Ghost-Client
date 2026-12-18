package dev.renderbridge.render.gl;

import dev.renderbridge.compat.ModLogger;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * The arraylist's shapes, drawn by OpenGL: rounded boxes with per-corner radii, an anti-aliased edge
 * and an optional stroke, in one pass.
 *
 * <p><b>It replaces a withdrawn pass, and the two mistakes that withdrew it are fixed here.</b> That
 * version shipped black wedges fanning out of every row and an oversized maroon block behind the
 * list. Both were structural, and both are gone:
 *
 * <ul>
 *   <li><b>No triangle strip.</b> The old pass uploaded every shape into one array and drew it with
 *       {@code GL_TRIANGLE_STRIP}. A strip does not restart at a shape's edge: its last two vertices
 *       and the next shape's first two are stitched into a fourth triangle, so N shapes draw N-1
 *       extra quads <i>between</i> them. That is a fan of wedges connecting one row's box to the
 *       next - exactly the artefact on screen. This pass packs <b>two explicit triangles</b> per
 *       shape and draws {@code GL_TRIANGLES}, so no two shapes are ever joined.</li>
 *   <li><b>No accumulate target and no composite pass.</b> The old shadows were rasterised into an
 *       offscreen alpha target with {@code GL_MAX} blending and composited back, which is where the
 *       maroon block came from. Nothing here is drawn twice: a shape is one quad, its falloff and
 *       its anti-aliasing are computed in the fragment stage, and the framebuffer is read once.</li>
 * </ul>
 *
 * <p><b>The scale is handed in, not guessed.</b> The canvas is scaled by the frame
 * ({@code FrameManager.frameScale()}) and then again by the caller
 * ({@code ArraylistOverlay.designScale()}), and the pass draws in device pixels, so the caller
 * passes the product to {@link #begin(float)}. An earlier cut derived that number itself and was
 * right only while the GUI-size setting stayed above its own floor - the kind of bug that shows up
 * as a list that is the wrong size at one setting. {@link #pack} and {@link #ortho} stay pure
 * functions of the shapes and the framebuffer, so the transform is pinned by a test instead of by a
 * screenshot.
 *
 * <p><b>The blend function is not touched, and that is deliberate.</b> This pass draws inside an
 * open NanoVG frame, and NanoVG caches the GL state it last set: leaving the blend function exactly
 * as the frame set it (and writing straight alpha out of the shader, which composites to the same
 * pixels as NanoVG's own premultiplied value) means the canvas that flushes a moment later cannot be
 * affected by anything this pass did. The one state a caller can be sure about is the state nobody
 * borrowed.
 *
 * <p>Every failure is a no-op: {@link #begin(float)} returning false (or throwing) marks the pass
 * dead for the session, logs why, and leaves the caller to draw its shapes on the canvas. The
 * arraylist is never blank because a driver said no.
 */
public final class GlSurface {

    /** Floats per vertex: position, box centre, box half-size, four radii, colour and stroke. */
    static final int STRIDE = 15;

    /**
     * A quad as two triangles, in unit coordinates: (top-left, top-right, bottom-left) and
     * (top-left, bottom-left, bottom-right).
     *
     * <p>Six vertices, not four - see the class note. Winding does not matter because the frame
     * arrives with culling off, and both triangles wind the same way in any case.
     */
    private static final float[] CORNERS = {
            0.0F, 0.0F, 1.0F, 0.0F, 0.0F, 1.0F,
            0.0F, 1.0F, 1.0F, 0.0F, 1.0F, 1.0F
    };

    private static final List<GlShape> shapes = new ArrayList<>();

    private static boolean ready;
    private static boolean failed;
    private static boolean inPass;
    private static boolean captured;

    private static int program;
    private static int vao;
    private static int vbo;
    private static int projection;

    /** Device pixels per design unit, as the frame that opened the pass scaled its canvas. */
    private static float passScale = 1.0F;

    private static int savedProgram;
    private static int savedVao;
    private static int savedArrayBuffer;
    private static int savedActiveTexture;
    private static int savedTexture;
    private static int savedViewportWidth;
    private static int savedViewportHeight;
    private static boolean savedScissor;
    private static boolean savedDepth;
    private static boolean savedCull;
    private static int savedStencilMask;
    private static int savedStencilFunc;
    private static int savedStencilRef;
    private static int savedStencilValueMask;
    private static int savedStencilFail;
    private static int savedStencilPassDepthFail;
    private static int savedStencilPassDepthPass;

    private GlSurface() {}

    /** False once a build or a draw has failed, so the caller can stop asking. */
    public static boolean available() {
        return !failed;
    }

    /**
     * True between {@link #begin(float)} and {@link #end()}, i.e. while a shape would be drawn by the
     * GPU.
     *
     * <p>It is what the caller branches on when it wants to draw the same shape two ways: with the
     * pass open the shape is submitted, and with it closed the canvas draws it. One flag, so the two
     * paths can never disagree about which is live - and one flag is what a test can pin.
     */
    public static boolean isOpen() {
        return inPass;
    }

    /**
     * Opens a pass, at {@code designToDevice} device pixels per design unit.
     *
     * <p>Shapes submitted after this land in the current framebuffer, in the order they were
     * submitted, and are drawn by {@link #end()}.
     *
     * <p>It is called from inside the NanoVG frame the arraylist already opens, which is what puts
     * the shapes <i>under</i> the type: the canvas batches its draws and flushes them all at
     * {@code nvgEndFrame}, so anything drawn here - before that flush - is painted first.
     */
    public static boolean begin(float designToDevice) {
        if (failed || inPass) return false;
        if (!(designToDevice > 0.0F)) return false;
        MinecraftClient client = MinecraftClient.getInstance();
        if (client == null || client.getWindow() == null) return false;
        int width = client.getWindow().getFramebufferWidth();
        int height = client.getWindow().getFramebufferHeight();
        if (width <= 0 || height <= 0) return false;

        try {
            if (!ready) build();
            capture();

            GL11.glViewport(0, 0, width, height);
            // The game leaves a scissor or a stencil test behind on some paths, and neither has
            // anything to say about a couple of rounded boxes on the HUD: the frame's own clear is
            // the only clip this pass obeys.
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glStencilMask(0xFFFFFFFF);
            GL11.glStencilOp(GL11.GL_KEEP, GL11.GL_KEEP, GL11.GL_KEEP);
            GL11.glStencilFunc(GL11.GL_ALWAYS, 0, 0xFFFFFFFF);
            GL20.glUseProgram(program);
            GL30.glBindVertexArray(vao);
            GL20.glUniformMatrix4fv(projection, false, ortho(width, height));

            passScale = designToDevice;
            shapes.clear();
            inPass = true;
            return true;
        } catch (Throwable error) {
            giveUp(error);
            return false;
        }
    }

    /** Queues one shape. Ignored outside a pass, so a caller cannot draw into someone else's frame. */
    public static void submit(GlShape shape) {
        if (inPass && shape != null && shape.width() > 0.0F && shape.height() > 0.0F) {
            shapes.add(shape);
        }
    }

    /** Uploads and draws everything submitted since {@link #begin(float)}, in one draw call. */
    public static void flush() {
        if (!inPass || shapes.isEmpty()) return;
        try {
            float[] data = pack(scaled());
            FloatBuffer buffer = MemoryUtil.memAllocFloat(data.length);
            try {
                buffer.put(data).flip();
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
                GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buffer, GL15.GL_DYNAMIC_DRAW);
                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, CORNERS.length / 2 * shapes.size());
            } finally {
                MemoryUtil.memFree(buffer);
            }
        } catch (Throwable error) {
            giveUp(error);
        }
    }

    /**
     * Draws the pass and hands the borrowed GL state back exactly as it was found.
     *
     * <p>It flushes rather than waiting to be asked: the caller's next move is the canvas, and a
     * shape still sitting in the list when the frame ends would simply not be drawn.
     */
    public static void end() {
        if (!inPass) return;
        flush();
        inPass = false;
        shapes.clear();
        restore();
    }

    /* ── The transform, pure and pinned ── */

    /** Every queued shape in device pixels, at the scale the pass was opened with. */
    private static List<GlShape> scaled() {
        List<GlShape> out = new ArrayList<>(shapes.size());
        for (GlShape shape : shapes) out.add(shape.scaled(passScale));
        return out;
    }

    /**
     * The interleaved vertex data for one pass: six vertices per shape, {@link #STRIDE} floats each.
     *
     * <p>Pure, so the layout is pinned without a window - and the layout is the part that cannot be
     * checked by looking at a screenshot, because a wrong stride produces geometry rather than an
     * error. The four radii ride on every vertex of a shape (the fragment stage picks one by
     * quadrant), so no two shapes can share a vertex and no shape can be stitched to its neighbour.
     */
    static float[] pack(List<GlShape> shapes) {
        float[] data = new float[shapes.size() * 6 * STRIDE];
        int at = 0;
        for (GlShape shape : shapes) {
            float cx = shape.centerX();
            float cy = shape.centerY();
            float hx = shape.halfWidth();
            float hy = shape.halfHeight();
            float red = ((shape.argb() >> 16) & 0xFF) / 255.0F;
            float green = ((shape.argb() >> 8) & 0xFF) / 255.0F;
            float blue = (shape.argb() & 0xFF) / 255.0F;
            float alpha = ((shape.argb() >>> 24) & 0xFF) / 255.0F;
            for (int corner = 0; corner < 6; corner++) {
                data[at++] = shape.x() + CORNERS[corner * 2] * shape.width();
                data[at++] = shape.y() + CORNERS[corner * 2 + 1] * shape.height();
                data[at++] = cx;
                data[at++] = cy;
                data[at++] = hx;
                data[at++] = hy;
                data[at++] = shape.topLeft();
                data[at++] = shape.topRight();
                data[at++] = shape.bottomRight();
                data[at++] = shape.bottomLeft();
                data[at++] = red;
                data[at++] = green;
                data[at++] = blue;
                data[at++] = alpha;
                data[at++] = shape.stroke();
            }
        }
        return data;
    }

    /**
     * The projection, column-major, for a pass that draws in device pixels with the origin at the
     * <b>top-left</b> and y growing downwards - the canvas' own axes.
     *
     * <p>{@code x = 2x/width - 1} and {@code y = 1 - 2y/height}; that y flip is the whole reason this
     * is a function rather than an identity matrix, and getting it wrong is an upside-down list
     * rather than an exception.
     */
    static float[] ortho(int width, int height) {
        float[] matrix = new float[16];
        matrix[0] = 2.0F / width;
        matrix[5] = -2.0F / height;
        matrix[10] = 1.0F;
        matrix[12] = -1.0F;
        matrix[13] = 1.0F;
        matrix[15] = 1.0F;
        return matrix;
    }

    /* ── The borrowed state ── */

    /**
     * Everything this pass is about to change, read back before it changes it.
     *
     * <p>The list is exactly the state a draw needs and nothing else: the program, the vertex array
     * and its attribute buffer, the viewport, the two tests a leftover scissor or stencil would
     * clip with, and the texture unit NanoVG's own flush expects to find active. The blend function
     * is deliberately absent - see the class note.
     */
    private static void capture() {
        savedProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        savedVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        savedArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        savedActiveTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        savedTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int[] viewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, viewport);
        savedViewportWidth = viewport[2];
        savedViewportHeight = viewport[3];
        savedScissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        savedDepth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        savedCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        savedStencilMask = GL11.glGetInteger(GL11.GL_STENCIL_WRITEMASK);
        savedStencilFunc = GL11.glGetInteger(GL11.GL_STENCIL_FUNC);
        savedStencilRef = GL11.glGetInteger(GL11.GL_STENCIL_REF);
        savedStencilValueMask = GL11.glGetInteger(GL11.GL_STENCIL_VALUE_MASK);
        savedStencilFail = GL11.glGetInteger(GL11.GL_STENCIL_FAIL);
        savedStencilPassDepthFail = GL11.glGetInteger(GL11.GL_STENCIL_PASS_DEPTH_FAIL);
        savedStencilPassDepthPass = GL11.glGetInteger(GL11.GL_STENCIL_PASS_DEPTH_PASS);
        captured = true;
    }

    private static void restore() {
        if (!captured) return;
        captured = false;
        try {
            GL20.glUseProgram(savedProgram);
            GL30.glBindVertexArray(savedVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, savedArrayBuffer);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, savedTexture);
            GL13.glActiveTexture(savedActiveTexture);
            GL11.glViewport(0, 0, savedViewportWidth, savedViewportHeight);
            GL11.glStencilMask(savedStencilMask);
            GL11.glStencilFunc(savedStencilFunc, savedStencilRef, savedStencilValueMask);
            GL11.glStencilOp(savedStencilFail, savedStencilPassDepthFail, savedStencilPassDepthPass);
            capability(GL11.GL_SCISSOR_TEST, savedScissor);
            capability(GL11.GL_DEPTH_TEST, savedDepth);
            capability(GL11.GL_CULL_FACE, savedCull);
        } catch (Throwable ignored) {
            // A restore that fails is worse to throw from than to swallow: the frame is already drawn.
        }
    }

    private static void capability(int cap, boolean on) {
        if (on) {
            GL11.glEnable(cap);
        } else {
            GL11.glDisable(cap);
        }
    }

    private static void giveUp(Throwable error) {
        if (!failed) {
            ModLogger.err("Shape pass unavailable: " + (error == null ? "unknown" : error.getMessage()), error);
        }
        failed = true;
        inPass = false;
        shapes.clear();
        restore();
    }

    /* ── The program ── */

    private static void build() {
        program = program(VERTEX_SHADER, FRAGMENT_SHADER);
        projection = GL20.glGetUniformLocation(program, "uProjection");

        vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vao);
        vbo = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);

        int stride = STRIDE * Float.BYTES;
        attribute(0, 2, stride, 0);
        attribute(1, 2, stride, 2 * Float.BYTES);
        attribute(2, 2, stride, 4 * Float.BYTES);
        attribute(3, 4, stride, 6 * Float.BYTES);
        attribute(4, 4, stride, 10 * Float.BYTES);
        attribute(5, 1, stride, 14 * Float.BYTES);

        GL30.glBindVertexArray(0);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        ready = true;
    }

    private static void attribute(int index, int size, int stride, long offset) {
        GL20.glEnableVertexAttribArray(index);
        GL20.glVertexAttribPointer(index, size, GL11.GL_FLOAT, false, stride, offset);
    }

    private static int program(String vertex, String fragment) {
        int vs = shader(GL20.GL_VERTEX_SHADER, vertex);
        int fs = shader(GL20.GL_FRAGMENT_SHADER, fragment);
        int program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vs);
        GL20.glAttachShader(program, fs);
        GL20.glLinkProgram(program);
        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetProgramInfoLog(program);
            GL20.glDeleteProgram(program);
            throw new IllegalStateException("shape program: " + log);
        }
        GL20.glDeleteShader(vs);
        GL20.glDeleteShader(fs);
        return program;
    }

    private static int shader(int type, String source) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(shader);
            GL20.glDeleteShader(shader);
            throw new IllegalStateException("shape shader: " + log);
        }
        return shader;
    }

    /**
     * The geometry's vertex stage: it forwards the shape's own numbers to the fragment stage and
     * puts the corner through the projection. No scaling happens here - the vertices are already
     * device pixels.
     */
    private static final String VERTEX_SHADER = """
            #version 330

            layout(location = 0) in vec2 aPos;
            layout(location = 1) in vec2 aCenter;
            layout(location = 2) in vec2 aHalf;
            layout(location = 3) in vec4 aRadii;
            layout(location = 4) in vec4 aColor;
            layout(location = 5) in float aStroke;

            uniform mat4 uProjection;

            out vec2 vPos;
            out vec2 vCenter;
            out vec2 vHalf;
            out vec4 vRadii;
            out vec4 vColor;
            out float vStroke;

            void main() {
                vPos = aPos;
                vCenter = aCenter;
                vHalf = aHalf;
                vRadii = aRadii;
                vColor = aColor;
                vStroke = aStroke;
                gl_Position = uProjection * vec4(aPos, 0.0, 1.0);
            }
            """;

    /**
     * The fragment stage: a rounded-rect distance field, one shape per quad.
     *
     * <p>The radius is picked per quadrant of the box, in the canvas' own axes (y down), so
     * {@code vRadii} reads top-left, top-right, bottom-right, bottom-left - the same order
     * {@link GlShape} stores them in. A filled shape covers where the distance is negative,
     * feathered over one device pixel; a stroked one covers a band of {@code vStroke} centred on
     * the edge, which is how NanoVG strokes a path it is handed. The output is straight alpha
     * because the frame's blend function is, and it is left alone.
     */
    private static final String FRAGMENT_SHADER = """
            #version 330

            in vec2 vPos;
            in vec2 vCenter;
            in vec2 vHalf;
            in vec4 vRadii;
            in vec4 vColor;
            in float vStroke;

            layout(location = 0) out vec4 fragColor;

            float roundedBox(vec2 point, vec2 halfSize, float radius) {
                vec2 q = abs(point) - halfSize + radius;
                return min(max(q.x, q.y), 0.0) + length(max(q, vec2(0.0))) - radius;
            }

            void main() {
                vec2 point = vPos - vCenter;
                float radius = point.x < 0.0
                    ? (point.y < 0.0 ? vRadii.x : vRadii.w)
                    : (point.y < 0.0 ? vRadii.y : vRadii.z);
                radius = max(0.0, min(radius, min(vHalf.x, vHalf.y)));

                float distance = roundedBox(point, vHalf, radius);
                float cover = vStroke > 0.0
                    ? clamp(distance + vStroke * 0.5 + 0.5, 0.0, 1.0)
                        * clamp(vStroke * 0.5 + 0.5 - distance, 0.0, 1.0)
                    : clamp(0.5 - distance, 0.0, 1.0);

                fragColor = vec4(vColor.rgb, vColor.a * cover);
            }
            """;
}
