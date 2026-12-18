package dev.renderbridge.render.overlay;

import com.sun.jna.Function;
import com.sun.jna.NativeLibrary;
import dev.renderbridge.compat.ModLogger;
import dev.renderbridge.util.ProtectedText;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.FloatBuffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import static org.lwjgl.glfw.GLFW.*;

/**
 * The second, capture-excluded window the 2D interface is presented through.
 *
 * <p>Windows can only exclude a whole window from a recording ({@code WDA_EXCLUDEFROMCAPTURE}),
 * never part of one. Excluding the game window would blacken the game itself, so the client's 2D
 * drawing is rendered into its own framebuffer and drawn into this borderless, transparent,
 * click-through window that sits exactly over the game's content area. The player sees both
 * windows composited on their own display; a capture sees only the game.
 *
 * <p>Nothing here knows what a capture is - it only owns a window and a quad. The draw paths are
 * unchanged; {@code FrameManager} decides which framebuffer they land in, and this class only
 * presents that framebuffer's texture. Every failure is reported once and degrades to drawing on
 * the game window, never to a player who cannot see the interface and never to a game that does
 * not render.
 *
 * <p>This class is loaded by the core classloader and is called only from the render thread.
 */
public final class StageSurface {
    private static final boolean CAPTURE_SURFACE_ENABLED = false;

    public static final StageSurface INSTANCE = new StageSurface();

    /** {@code WDA_EXCLUDEFROMCAPTURE}, Windows 10 2004+, and the older monitor-only fallback. */
    private static final int AFFINITY_CAPTURE = 0x11;
    private static final int AFFINITY_MONITOR = 0x01;

    /* Window styling, best effort: no taskbar entry, no Alt-Tab entry, no focus stealing. */
    private static final int GWL_EXSTYLE = -20;
    private static final int WS_EX_TOOLWINDOW = 0x00000080;
    private static final int WS_EX_NOACTIVATE = 0x08000000;
    private static final int SWP_REFRESH = 0x0037; // NOSIZE | NOMOVE | NOZORDER | NOACTIVATE | FRAMECHANGED

    private static final int POSITION = 0;

    private long handle;
    private boolean attempted;
    private boolean failed;
    private boolean shown;

    // The stage context's own function table. LWJGL keeps capabilities in a thread-local, so
    // switching contexts by hand means switching tables with them: the game's table is saved on
    // the way out and put back on the way in, and this one is built once per context.
    private GLCapabilities stageCaps;

    // The target belongs to the game context (a framebuffer object is not shared between
    // contexts); the texture it renders into is, and the stage context samples that texture.
    private int fbo;
    private int texture;
    private int depth;
    private int targetWidth;
    private int targetHeight;

    // The presenter belongs to the stage context.
    private int program;
    private int vao;
    private int vbo;
    private int sampler;

    private int lastX = Integer.MIN_VALUE;
    private int lastY = Integer.MIN_VALUE;
    private int lastWidth = -1;
    private int lastHeight = -1;

    private StageSurface() {
    }

    /**
     * True when a surface can carry the drawing right now: a window exists, capture exclusion
     * was accepted, and the game is not on an exclusive monitor where no overlay can be seen.
     *
     * <p>A false answer is never "hide the family" - it is "draw it on the game window like any
     * other frame". That is the whole fix for the fullscreen report: an exclusive-fullscreen game
     * cannot show a second window, so taking the interface away from the player would only blind
     * him while the capture keeps seeing everything anyway.
     *
     * <p>It never creates anything and never calls GL - it is asked from draw gates.
     */
    public boolean ready() {
        // The surface only ever exists over a live game. With no world there is nothing to
        // protect, and a pass redirected into a target nobody presents is exactly the blindness
        // this rework removed - so "no world" reads as "draw here".
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.player == null || mc.world == null) return false;
        return handle != 0L && !failed && !exclusiveFullscreen();
    }

    /**
     * Creates the window, the target and the presenter on first use, and reports whether they are
     * usable. A machine that refuses any of it is remembered for the session, so the feature falls
     * back to drawing on the game window instead of retrying every frame.
     */
    public boolean ensure() {
        if (!CAPTURE_SURFACE_ENABLED) return false;
        if (failed) return false;
        if (exclusiveFullscreen()) return false;
        if (handle != 0L) return ready();

        MinecraftClient mc = MinecraftClient.getInstance();
        Window window = mc == null ? null : mc.getWindow();
        if (window == null || window.getHandle() == 0L) return false;
        long game = window.getHandle();
        long share = glfwGetCurrentContext();
        if (share == 0L) return false;
        if (attempted) return false;
        attempted = true;

        try {
            glfwDefaultWindowHints();
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
            glfwWindowHint(GLFW_DECORATED, GLFW_FALSE);
            glfwWindowHint(GLFW_FLOATING, GLFW_TRUE);
            glfwWindowHint(GLFW_FOCUS_ON_SHOW, GLFW_FALSE);
            glfwWindowHint(GLFW_TRANSPARENT_FRAMEBUFFER, GLFW_TRUE);
            glfwWindowHint(GLFW_RESIZABLE, GLFW_FALSE);
            // Match the game's context so the two can share objects (the target's texture is the
            // only shared object, but a mismatched profile can refuse the share outright).
            int major = glfwGetWindowAttrib(game, GLFW_CONTEXT_VERSION_MAJOR);
            int minor = glfwGetWindowAttrib(game, GLFW_CONTEXT_VERSION_MINOR);
            if (major >= 3) {
                glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, Math.max(3, major));
                glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, minor);
                glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
            }

            int width = Math.max(1, window.getFramebufferWidth());
            int height = Math.max(1, window.getFramebufferHeight());
            handle = glfwCreateWindow(width, height, "", 0L, share);
            if (handle == 0L) {
                failOnce("2D surface unavailable");
                return false;
            }

            glfwSetWindowAttrib(handle, GLFW_MOUSE_PASSTHROUGH, GLFW_TRUE);

            // A window a capture can still see is worse than no overlay at all: it would put the
            // client's drawing on the stream. Refuse the session instead of leaking.
            if (!excludeFromCapture(handle)) {
                failOnce("2D surface unavailable");
                return false;
            }

            // Out of the taskbar and out of Alt-Tab: the surface is furniture, not an application.
            // After the affinity, so nothing that restyles the window can undo the exclusion.
            toolWindow(handle);

            GLCapabilities gameCaps = GL.getCapabilities();
            glfwMakeContextCurrent(handle);
            try {
                // The stage context must never wait on the game's vsync: a blocking swap here
                // would halve the frame rate, and presenting after the game has already swapped is free.
                glfwSwapInterval(0);
                stageCaps = GL.createCapabilities();
                buildPresenter();
            } finally {
                glfwMakeContextCurrent(share);
                if (gameCaps != null) GL.setCapabilities(gameCaps);
            }

            resizeTarget(width, height);
            syncGeometry(window);
            return ready();
        } catch (Throwable t) {
            failOnce("2D surface unavailable");
            return false;
        }
    }

    /**
     * Makes the framebuffer target match the game's frame, rebuilding it on a resize. Called from
     * {@code FrameManager.beginFrame()} with the game context current, before anything is drawn.
     */
    public boolean prepareFrame(int width, int height) {
        if (!ready() || width <= 0 || height <= 0) return false;
        if (width != targetWidth || height != targetHeight) resizeTarget(width, height);
        return ready() && width == targetWidth && height == targetHeight;
    }

    /** The target's framebuffer id, or 0 when nothing can be drawn into it. */
    public int framebuffer() {
        return fbo;
    }

    /**
     * Presents one display frame. {@code content} says whether any 2D pass drew into the target;
     * without it the surface is cleared, so a closed interface cannot leave its last frame burned
     * onto the screen.
     *
     * <p>Called at the tail of the game's frame, after the game window has swapped. The game
     * context is made current again before this returns.
     */
    public void present(boolean content) {
        if (handle == 0L || failed) return;

        MinecraftClient mc = MinecraftClient.getInstance();
        Window window = mc == null ? null : mc.getWindow();
        if (window == null || window.getHandle() == 0L) {
            hide();
            return;
        }

        long game = window.getHandle();
        boolean visible = glfwGetWindowAttrib(game, GLFW_VISIBLE) == GLFW_TRUE
                && glfwGetWindowAttrib(game, GLFW_ICONIFIED) != GLFW_TRUE
                && glfwGetWindowAttrib(game, GLFW_FOCUSED) == GLFW_TRUE;
        if (!visible) {
            // A floating window that stayed visible after an alt-tab would sit over whatever the
            // player switched to. Hide it; the target keeps receiving the 2D drawing so nothing
            // leaks into the game window while the player is away.
            hide();
            return;
        }

        syncGeometry(window);
        if (!prepareFrame(window.getFramebufferWidth(), window.getFramebufferHeight())) {
            hide();
            return;
        }

        long previous = glfwGetCurrentContext();
        GLCapabilities previousCaps = GL.getCapabilities();
        boolean broke = false;
        try {
            // Hand over the stage context and its function table together; the game's table is
            // put back in the finally below, so vanilla never calls through the wrong one.
            glfwMakeContextCurrent(handle);
            if (stageCaps != null) GL.setCapabilities(stageCaps);

            int[] framebufferWidth = new int[1];
            int[] framebufferHeight = new int[1];
            glfwGetFramebufferSize(handle, framebufferWidth, framebufferHeight);
            int width = Math.max(1, framebufferWidth[0]);
            int height = Math.max(1, framebufferHeight[0]);

            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            GL11.glViewport(0, 0, width, height);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);

            if (content) {
                GL20.glUseProgram(program);
                GL30.glBindVertexArray(vao);
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
                GL20.glUniform1i(sampler, 0);
                GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
                GL30.glBindVertexArray(0);
                GL20.glUseProgram(0);
            }

            glfwSwapBuffers(handle);
        } catch (Throwable t) {
            broke = true;
        } finally {
            if (previous != 0L) glfwMakeContextCurrent(previous);
            if (previousCaps != null) GL.setCapabilities(previousCaps);
        }

        if (broke) {
            // The context is the game's again before the window is destroyed: a window whose
            // context is current cannot be destroyed safely.
            failOnce("2D surface unavailable");
            return;
        }

        // The target is emptied in the game context, where the framebuffer object lives: the next
        // display frame starts on transparent pixels instead of the previous frame's interface.
        clearTarget();
        // Only now, with a real frame already swapped into it, is the window allowed to appear: a
        // newly created window has no defined content, and showing it first would flash garbage
        // over the game for a frame.
        show(true);
    }

    /** Hides the surface without destroying it; used when the overlay is off or the game is away. */
    public void hide() {
        show(false);
    }

    private void show(boolean visible) {
        if (handle == 0L || failed || shown == visible) return;
        shown = visible;
        if (visible) {
            glfwShowWindow(handle);
        } else {
            glfwHideWindow(handle);
        }
    }

    private void syncGeometry(Window window) {
        if (handle == 0L || window == null || window.getHandle() == 0L) return;
        long game = window.getHandle();
        int[] x = new int[1];
        int[] y = new int[1];
        int[] width = new int[1];
        int[] height = new int[1];
        glfwGetWindowPos(game, x, y);
        glfwGetWindowSize(game, width, height);
        if (width[0] <= 0 || height[0] <= 0) return;
        if (x[0] == lastX && y[0] == lastY && width[0] == lastWidth && height[0] == lastHeight) return;
        lastX = x[0];
        lastY = y[0];
        lastWidth = width[0];
        lastHeight = height[0];
        glfwSetWindowPos(handle, x[0], y[0]);
        glfwSetWindowSize(handle, width[0], height[0]);
    }

    private void buildPresenter() {
        int vertex = compile(GL20.GL_VERTEX_SHADER, """
                #version 150
                layout(location = 0) in vec2 position;
                out vec2 uv;
                void main() {
                    gl_Position = vec4(position, 0.0, 1.0);
                    uv = position * 0.5 + 0.5;
                }
                """);
        int fragment = compile(GL20.GL_FRAGMENT_SHADER, """
                #version 150
                in vec2 uv;
                out vec4 color;
                uniform sampler2D Sampler0;
                void main() {
                    color = texture(Sampler0, uv);
                }
                """);

        program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vertex);
        GL20.glAttachShader(program, fragment);
        GL20.glLinkProgram(program);
        GL20.glDeleteShader(vertex);
        GL20.glDeleteShader(fragment);
        if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) != GL11.GL_TRUE) {
            throw new IllegalStateException("presenter link failed");
        }
        sampler = GL20.glGetUniformLocation(program, "Sampler0");

        vao = GL30.glGenVertexArrays();
        GL30.glBindVertexArray(vao);
        vbo = GL15.glGenBuffers();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        FloatBuffer vertices = ByteBuffer.allocateDirect(6 * 2 * Float.BYTES)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        // Two triangles in clip space. The ring order is irrelevant: culling stays off.
        vertices.put(new float[]{
                -1.0F, -1.0F, 1.0F, -1.0F, -1.0F, 1.0F,
                -1.0F, 1.0F, 1.0F, -1.0F, 1.0F, 1.0F
        }).flip();
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, vertices, GL15.GL_STATIC_DRAW);
        GL20.glEnableVertexAttribArray(POSITION);
        GL20.glVertexAttribPointer(POSITION, 2, GL11.GL_FLOAT, false, 0, 0L);
        GL30.glBindVertexArray(0);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);

        if (program == 0 || vao == 0) throw new IllegalStateException("presenter unavailable");
    }

    private static int compile(int type, String source) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader, source);
        GL20.glCompileShader(shader);
        if (GL20.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) != GL11.GL_TRUE) {
            GL20.glDeleteShader(shader);
            throw new IllegalStateException("presenter compile failed");
        }
        return shader;
    }

    private void resizeTarget(int width, int height) {
        if (failed) return;
        if (width <= 0 || height <= 0) return;
        if (fbo != 0 && width == targetWidth && height == targetHeight) return;

        destroyTarget();
        targetWidth = width;
        targetHeight = height;

        fbo = GL30.glGenFramebuffers();
        texture = GL11.glGenTextures();
        depth = GL30.glGenRenderbuffers();

        int[] previousTexture = new int[1];
        GL11.glGetIntegerv(GL11.GL_TEXTURE_BINDING_2D, previousTexture);

        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA8, width, height, 0,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);

        GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, depth);
        GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, GL30.GL_DEPTH24_STENCIL8, width, height);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0,
                GL11.GL_TEXTURE_2D, texture, 0);
        GL30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_STENCIL_ATTACHMENT,
                GL30.GL_RENDERBUFFER, depth);

        boolean complete = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE;
        clearTransparent();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, previousTexture[0]);

        if (!complete) {
            failOnce("2D surface unavailable");
        }
    }

    private void clearTarget() {
        if (fbo == 0 || failed) return;
        int[] previous = new int[1];
        GL11.glGetIntegerv(GL30.GL_FRAMEBUFFER_BINDING, previous);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        clearTransparent();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, previous[0]);
    }

    /**
     * Clears the bound target to transparent black without leaving the clear colour changed for the
     * game.
     *
     * <p>These calls may run in the <b>game's</b> context, straight through GL rather than through
     * {@code GlStateManager}, so anything they change is a state leak the game does not know about -
     * and the clear colour is used by the frame that comes next.
     */
    private static void clearTransparent() {
        float[] previous = new float[4];
        GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, previous);
        GL11.glClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_STENCIL_BUFFER_BIT);
        GL11.glClearColor(previous[0], previous[1], previous[2], previous[3]);
    }

    private void destroyTarget() {
        if (fbo != 0) {
            GL30.glDeleteFramebuffers(fbo);
            fbo = 0;
        }
        if (texture != 0) {
            GL11.glDeleteTextures(texture);
            texture = 0;
        }
        if (depth != 0) {
            GL30.glDeleteRenderbuffers(depth);
            depth = 0;
        }
        targetWidth = 0;
        targetHeight = 0;
    }

    private void failOnce(String reason) {
        if (failed) return;
        failed = true;
        hide();
        closeWindow();
        ModLogger.log(reason);
    }

    private void closeWindow() {
        if (handle != 0L) {
            try {
                glfwDestroyWindow(handle);
            } catch (Throwable ignored) {
            }
            handle = 0L;
        }
        shown = false;
        destroyTarget();
    }

    private static boolean exclusiveFullscreen() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc == null || mc.getWindow() == null) return true;
        long game = mc.getWindow().getHandle();
        if (game == 0L) return true;
        // A monitor-backed window is the one a floating window cannot cover. The borderless
        // windowed form Minecraft uses otherwise is just a window, and the surface sits on it.
        return glfwGetWindowMonitor(game) != 0L;
    }

    private static boolean excludeFromCapture(long windowHandle) {
        try {
            long hwnd = GLFWNativeWin32.glfwGetWin32Window(windowHandle);
            if (hwnd == 0L) return false;
            NativeLibrary user32 = NativeLibrary.getInstance("user32");
            Function setAffinity = user32.getFunction(ProtectedText.plain(ProtectedText.fromInts(
                    new int[]{0x4D, 0x72, 0x78, 0x52, 0x6B, 0x55, 0x54, 0x46, 0x51, 0x1B, 0x3D, 0x3E,
                            0x3A, 0x2F, 0x19, 0x08, 0x2F, 0x01, 0xFA, 0xFC, 0xFC, 0xE2, 0xF4, 0xC0})));
            // The handle travels as a Java long: an HWND is a pointer-sized integer, and a boxed
            // Long is exactly an eight-byte argument on the x64 ABI this client runs on. (Handing
            // JNA a Pointer object would need a package-private constructor of JNA's own class,
            // which the obfuscator's access check refuses - and rightly, since the core is renamed.)
            if (setAffinity.invokeInt(new Object[]{hwnd, AFFINITY_CAPTURE}) != 0) return true;
            return setAffinity.invokeInt(new Object[]{hwnd, AFFINITY_MONITOR}) != 0;
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * Hides the surface from the taskbar and from Alt-Tab ({@code WS_EX_TOOLWINDOW}), and keeps it
     * from ever taking focus ({@code WS_EX_NOACTIVATE}).
     *
     * <p>Purely cosmetic: a second entry beside Minecraft is a thing a player notices, and this is
     * a window that must feel like part of the game. A refusal here changes nothing that is drawn.
     */
    private static void toolWindow(long windowHandle) {
        try {
            long hwnd = GLFWNativeWin32.glfwGetWin32Window(windowHandle);
            if (hwnd == 0L) return;
            NativeLibrary user32 = NativeLibrary.getInstance("user32");
            Function getLong = user32.getFunction(ProtectedText.plain(ProtectedText.fromInts(
                    new int[]{0x59, 0x72, 0x78, 0x52, 0x6B, 0x55, 0x54, 0x46, 0x51, 0x13, 0x3B, 0x23,
                            0x2D, 0x14})));
            Function setLong = user32.getFunction(ProtectedText.plain(ProtectedText.fromInts(
                    new int[]{0x4D, 0x72, 0x78, 0x52, 0x6B, 0x55, 0x54, 0x46, 0x51, 0x13, 0x3B, 0x23,
                            0x2D, 0x14})));
            Function setPos = user32.getFunction(ProtectedText.plain(ProtectedText.fromInts(
                    new int[]{0x4D, 0x72, 0x78, 0x52, 0x6B, 0x55, 0x54, 0x46, 0x51, 0x0F, 0x3B, 0x3E})));

            int style = getLong.invokeInt(new Object[]{hwnd, GWL_EXSTYLE});
            int wanted = style | WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE;
            if (wanted != style) {
                setLong.invokeInt(new Object[]{hwnd, GWL_EXSTYLE, wanted});
                // 0L, not 0: the second parameter is HWND_TOP, another pointer-sized handle.
                setPos.invokeInt(new Object[]{hwnd, 0L, 0, 0, 0, 0, SWP_REFRESH});
            }
        } catch (Throwable ignored) {
            // A taskbar entry is not a reason to fail the surface.
        }
    }
}
