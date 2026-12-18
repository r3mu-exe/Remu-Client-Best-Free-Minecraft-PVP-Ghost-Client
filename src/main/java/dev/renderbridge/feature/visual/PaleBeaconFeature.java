package dev.renderbridge.feature.visual;

import dev.renderbridge.gui.zxzx.client.ui.theme.basic.CrimsonTheme;

import dev.renderbridge.config.ColorSettingEntry;
import dev.renderbridge.config.FriendStore;
import dev.renderbridge.config.NumberSettingEntry;
import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.HudListener;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.gui.GuiText;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.VeilHush;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Arrows — the 1:1 port of Releon's module of the same name: a ring of ghost-triangle markers around
 * the middle of the screen, one per other player, each one pointing at the player it belongs to.
 *
 * <p><b>What came over 1:1 is the geometry, the motion and the two colours.</b> Every number in the
 * draw is the source's own: the ring sits {@value #RING_BASE} plus the {@code Distance} row from the
 * screen centre, pushed {@value #INVENTORY_PUSH} further out while the vanilla inventory is open,
 * pulled {@value #SNEAK_PULL} in while the player sneaks and pushed {@value #MOVING_PUSH} while they
 * are moving ({@code Distance} itself is 1-20 in steps of 0.5, default 20, and {@code Size} 10-25,
 * default 15); the sprite is turned by the player's bearing plus {@value #TURN_DEGREES}; a marker
 * fades in and out over {@value #FADE_SECONDS} of a cubic ease, the ring's radius eases over
 * {@value #DISTANCE_SECONDS} and the three sway animations over {@value #SWAY_SECONDS} of an
 * exponential ease — the source's {@code SmoothAnimation} down to its own "safe" rule (a running
 * tween whose target has not changed is left alone instead of restarted) and its
 * {@code 1 - 2^(-10t)} tail, which never quite lands on its target. The default colours are the
 * source's two ({@code white} for everyone, {@code #00FF00} for a friend), and the sprite itself is
 * its own {@code ghost-triangle.png}, copied byte for byte.
 *
 * <p><b>The bearing is the source's own maths.</b> A player's offset from the camera is rotated into
 * the camera's yaw frame (by a cos/sin pair taken from the <i>animated</i> yaw, not the live one) and
 * the marker is placed at that angle on the ring, so the ring reads as a compass: straight up is
 * straight ahead. See {@link #placement} — it is pure, which is how the direction can be pinned
 * without a game window.
 *
 * <p><b>Where this client's own plumbing shows through.</b> Releon draws from its own 2D layer that
 * runs just under the vanilla HUD; this client has exactly one screen-space hook,
 * {@link HudListener}, which fires at the end of the HUD's own pass — so the markers are drawn over
 * the HUD furniture instead of under it, and they are skipped entirely while one of this client's own
 * screens is open (the mixin's rule, not the module's). Releon's two colours are four channels each
 * here, because this client has no colour picker and an alpha nobody could tune is not a setting. Its
 * {@code Render2D.image} becomes a rotated {@code DrawContext} quad, and the friend check is this
 * client's own {@link FriendStore} — the same list the friend key adds to.
 */
public final class PaleBeaconFeature extends Feature implements HudListener {

    /** The ring's own radius before the {@code Distance} row is added. */
    private static final float RING_BASE = 45.0F;
    /** The vanilla inventory needs the ring out of its panel, and sneaking pulls it in. */
    private static final float INVENTORY_PUSH = 80.0F;
    private static final float SNEAK_PULL = 20.0F;
    /** Moving pushes the ring out by a hair, so a running player reads it in their peripheral. */
    private static final float MOVING_PUSH = 10.0F;
    /** The sway the movement input adds to the whole ring, in GUI units. */
    private static final float SWAY_PER_INPUT = 5.0F;
    /** The sprite is drawn at the player's bearing plus this, the source's own quarter turn. */
    private static final float TURN_DEGREES = 90.0F;
    /** The four eases: the sway and the camera follow, the ring's radius, and the fade. */
    private static final double SWAY_SECONDS = 0.75D;
    private static final double DISTANCE_SECONDS = 1.0D;
    private static final double FADE_SECONDS = 0.20D;
    /** A marker below this alpha is not drawn, and one that has faded out is dropped. */
    private static final float MIN_ALPHA = 0.01F;
    private static final float TURN_FULL = 360.0F;
    private static final double DEGREES = 180.0D / Math.PI;

    /** The sprite, and the size `drawTexture` has to be told it is. */
    private static final Identifier ARROW_TEXTURE = Identifier.of("rich", "textures/hud/ghost-triangle.png");
    private static final float SPRITE_SIZE = 1034.0F;

    private static final ProtectedText ARROW_HELP = ProtectedText.fromInts(
        new int[]{0x5F, 0x65, 0x7E, 0x6A, 0x75, 0x1B, 0x53, 0x46, 0x4A, 0x30, 0x26, 0x63});
    private static final ProtectedText FRIEND_HELP = ProtectedText.fromInts(
        new int[]{0x58, 0x65, 0x65, 0x60, 0x6C, 0x5F, 0x10, 0x48, 0x54, 0x2D, 0x3B, 0x3A, 0x6A, 0x20, 0x17, 0x1D, 0x01, 0x15, 0xB2});

    private final NumberSettingEntry distance = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x5A, 0x7E, 0x7F, 0x71, 0x63, 0x55, 0x53, 0x4C}), 1.0, 20.0, 20.0, 0.5)
        .setDescription(ProtectedText.fromInts(new int[]{0x5A, 0x7E, 0x7F, 0x71, 0x63, 0x55, 0x53, 0x4C, 0x06,
            0x39, 0x26, 0x22, 0x27, 0x63, 0x1B, 0x03, 0x01, 0x14, 0xEF, 0xFD, 0xF3, 0xE2, 0xF2, 0x97}));
    private final NumberSettingEntry size = new NumberSettingEntry(
        ProtectedText.fromInts(new int[]{0x4D, 0x7E, 0x76, 0x60}), 10.0, 25.0, 15.0, 0.5)
        .setDescription(ProtectedText.fromInts(new int[]{0x5F, 0x65, 0x7E, 0x6A, 0x75, 0x1B, 0x44, 0x4C, 0x5E, 0x2B,
            0x21, 0x3F, 0x2F, 0x63, 0x0B, 0x18, 0x14, 0x02, 0xB2}));

    private final NumberSettingEntry arrowRed = channel(
        ProtectedText.fromInts(new int[]{0x5F, 0x65, 0x7E, 0x6A, 0x75, 0x1B, 0x62, 0x4C, 0x42}), CrimsonTheme.PRIMARY.getRed(), ARROW_HELP);
    private final NumberSettingEntry arrowGreen = channel(
        ProtectedText.fromInts(new int[]{0x5F, 0x65, 0x7E, 0x6A, 0x75, 0x1B, 0x77, 0x5B, 0x43, 0x3A, 0x3A}), CrimsonTheme.PRIMARY.getGreen(), ARROW_HELP);
    private final NumberSettingEntry arrowBlue = channel(
        ProtectedText.fromInts(new int[]{0x5F, 0x65, 0x7E, 0x6A, 0x75, 0x1B, 0x72, 0x45, 0x53, 0x3A}), CrimsonTheme.PRIMARY.getBlue(), ARROW_HELP);
    private final NumberSettingEntry arrowAlpha = channel(
        ProtectedText.fromInts(new int[]{0x5F, 0x65, 0x7E, 0x6A, 0x75, 0x1B, 0x71, 0x45, 0x56, 0x37, 0x35}), 255, ARROW_HELP);
    private final NumberSettingEntry friendRed = channel(
        ProtectedText.fromInts(new int[]{0x58, 0x65, 0x65, 0x60, 0x6C, 0x5F, 0x10, 0x7B, 0x43, 0x3B}), 0, FRIEND_HELP);
    private final NumberSettingEntry friendGreen = channel(
        ProtectedText.fromInts(new int[]{0x58, 0x65, 0x65, 0x60, 0x6C, 0x5F, 0x10, 0x6E, 0x54, 0x3A, 0x31, 0x23}), 255,
        FRIEND_HELP);
    private final NumberSettingEntry friendBlue = channel(
        ProtectedText.fromInts(new int[]{0x58, 0x65, 0x65, 0x60, 0x6C, 0x5F, 0x10, 0x6B, 0x4A, 0x2A, 0x31}), 0,
        FRIEND_HELP);
    private final NumberSettingEntry friendAlpha = channel(
        ProtectedText.fromInts(new int[]{0x58, 0x65, 0x65, 0x60, 0x6C, 0x5F, 0x10, 0x68, 0x4A, 0x2F, 0x3C, 0x2C}), 255,
        FRIEND_HELP);

    /** The two colours above as picker rows: the three channels are the storage, the picker the editor. */
    private final ColorSettingEntry arrowColor = new ColorSettingEntry(
        GuiText.ARROW_COLOR, arrowRed, arrowGreen, arrowBlue);
    private final ColorSettingEntry friendColor = new ColorSettingEntry(
        GuiText.FRIEND_COLOR, friendRed, friendGreen, friendBlue);

    private final Sway ringSway = new Sway();
    private final Sway strafeSway = new Sway();
    private final Sway forwardSway = new Sway();
    private final Sway yawSway = new Sway();
    private final List<Marker> markers = new ArrayList<>();
    private FriendStore friends;

    public PaleBeaconFeature() {
        super(
            ProtectedText.fromInts(new int[]{0x5F, 0x65, 0x7E, 0x6A, 0x75, 0x48}),
            ProtectedText.fromInts(new int[]{0x5A, 0x65, 0x6D, 0x72, 0x71, 0x1B, 0x51, 0x5B, 0x54, 0x30, 0x23, 0x3E,
                0x6A, 0x25, 0x17, 0x03, 0x4E, 0x17, 0xF0, 0xF4, 0xEB, 0xEE, 0xF2, 0xCA, 0x96, 0xC0, 0xD1, 0xA9, 0xA9,
                0xBA, 0xAC, 0xA4, 0xDE, 0x83, 0x84, 0x80, 0xC2, 0x68, 0x73, 0x7B, 0x63, 0x5A, 0x5A, 0x0D, 0x49, 0x46,
                0x36, 0x25, 0x2B, 0x35, 0x52}),
            -1,
            FeatureCategory.VISUAL
        );

        // The six channels are the colours' storage: hidden while the picker edits them, and the rows
        // the panels layout keeps (it has no picker - see ColorSettingEntry). The two alphas stay
        // sliders in both layouts, because a picker does not carry an alpha.
        arrowRed.setVisible(ColorSettingEntry.channelsVisible());
        arrowGreen.setVisible(ColorSettingEntry.channelsVisible());
        arrowBlue.setVisible(ColorSettingEntry.channelsVisible());
        friendRed.setVisible(ColorSettingEntry.channelsVisible());
        friendGreen.setVisible(ColorSettingEntry.channelsVisible());
        friendBlue.setVisible(ColorSettingEntry.channelsVisible());

        arrowColor.setDescription("Choose the color of arrows for other players.");
        friendColor.setDescription(ProtectedText.fromInts(new int[]{0x5D,0x7F,0x63,0x6A,0x71,0x5E,0x10,0x5D,0x4E,0x3A,0x74,0x2E,0x25,0x2F,0x17,0x03,0x4E,0x08,0xFA,0xB5,0xF3,0xF9,0xF2,0xD6,0xC1,0xDC,0x84,0xBB,0xB5,0xA1,0xE8,0xA7,0x8C,0x9E,0x89,0x8B,0x86,0x68,0x3E}));
        arrowAlpha.setDescription("Set the opacity of arrows for other players.");
        friendAlpha.setDescription(ProtectedText.fromInts(new int[]{0x4D,0x72,0x78,0x25,0x76,0x53,0x55,0x09,0x49,0x2F,0x35,0x2E,0x23,0x37,0x01,0x51,0x01,0x01,0xBC,0xF4,0xE0,0xF9,0xEF,0xCE,0xC5,0x8F,0xC2,0xB2,0xA8,0xF3,0xAE,0xB3,0x97,0x92,0x82,0x81,0x91,0x35}));
        addSettings(
            distance, size,
            arrowRed, arrowGreen, arrowBlue, arrowAlpha,
            friendRed, friendGreen, friendBlue, friendAlpha,
            arrowColor, friendColor
        );
    }

    private static NumberSettingEntry channel(ProtectedText name, int value, ProtectedText help) {
        return new NumberSettingEntry(name, 0.0, 255.0, value, 1.0).setDescription(help);
    }

    @Override
    public void onEnable() {
        friends = DynamicLightingEngine.INSTANCE.getFriendManager();
        eventBus.add(HudListener.class, this);
        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(HudListener.class, this);
        markers.clear();
        super.onDisable();
    }

    @Override
    public void onRenderHud(HudEvent event) {
        // DrawContext: stays in the game's framebuffer, so it hides locally in both modes.
        if (VeilHush.mutesNativeHud()) return;
        if (mc.player == null || mc.world == null || mc.options.getPerspective() != Perspective.FIRST_PERSON) {
            return;
        }

        long now = System.currentTimeMillis();
        ringSway.update(now);
        strafeSway.update(now);
        forwardSway.update(now);
        yawSway.update(now);

        float radius = ringRadius(distance.getValue(),
            mc.currentScreen instanceof InventoryScreen,
            mc.player.isSneaking(),
            isMoving());

        float strafeInput = mc.player.input.getMovementInput().x;
        float forwardInput = mc.player.input.getMovementInput().y;
        strafeSway.run(strafeInput * SWAY_PER_INPUT, SWAY_SECONDS, Curve.EXPO_OUT, true, now);
        forwardSway.run(forwardInput * SWAY_PER_INPUT, SWAY_SECONDS, Curve.EXPO_OUT, true, now);
        yawSway.run(mc.gameRenderer.getCamera().getYaw(), SWAY_SECONDS, Curve.EXPO_OUT, true, now);
        ringSway.run(radius, DISTANCE_SECONDS, Curve.EXPO_OUT, true, now);

        for (Marker marker : markers) {
            marker.active = false;
        }
        for (AbstractClientPlayerEntity player : mc.world.getPlayers()) {
            if (!isOtherPlayer(player)) {
                continue;
            }
            Marker marker = markerFor(player);
            if (marker == null) {
                marker = new Marker(player, now);
                markers.add(marker);
            }
            marker.active = true;
            marker.fade.run(1.0D, FADE_SECONDS, Curve.CUBIC_OUT, true, now);
        }
        for (int i = markers.size() - 1; i >= 0; i--) {
            Marker marker = markers.get(i);
            if (!marker.active) {
                marker.fade.run(0.0D, FADE_SECONDS, Curve.CUBIC_OUT, true, now);
                if (marker.fade.get() <= MIN_ALPHA && !marker.fade.isAlive(now)) {
                    markers.remove(i);
                }
            }
        }

        float centreX = mc.getWindow().getScaledWidth() / 2.0F;
        float centreY = mc.getWindow().getScaledHeight() / 2.0F;
        double cameraYaw = yawSway.value();

        for (Marker marker : markers) {
            marker.fade.update(now);
            float alpha = marker.fade.get();
            if (alpha <= MIN_ALPHA) {
                continue;
            }

            var position = marker.player.getLerpedPos(event.delta);
            var cameraPos = mc.gameRenderer.getCamera().getCameraPos();
            Placement placement = placement(
                position.x - cameraPos.x,
                position.z - cameraPos.z,
                cameraYaw,
                ringSway.value(),
                alpha,
                centreX,
                centreY,
                strafeSway.value(),
                forwardSway.value()
            );

            int colour = friends != null && friends.isFriend(marker.player) ? friendColour() : arrowColour();
            drawArrow(event.context, placement.x(), placement.y(), placement.angle(),
                size.getValueFloat(), tint(colour, placement.alpha()));
        }
    }

    /**
     * The whole of a marker's screen geometry, in one pure function: its bearing, its place on the
     * ring and its opacity.
     *
     * <p>The bearing is the source's own: the player's offset from the camera is rotated into the
     * camera's yaw frame and read back as an angle, so a player straight ahead is drawn straight up.
     * The ring is walked along that angle at {@code radius * alpha}, which is why a marker on its way
     * in or out also slides toward the centre - the source's own arrival, not this client's choice.
     */
    static Placement placement(double playerX, double playerZ, double cameraYaw, double radius, float alpha,
                               float centreX, float centreY, double swayX, double swayY) {
        double radians = cameraYaw * (Math.PI * 2.0 / TURN_FULL);
        double cos = MathHelper.cos((float) radians);
        double sin = MathHelper.sin((float) radians);
        double rotY = -(playerZ * cos - playerX * sin);
        double rotX = -(playerX * cos + playerZ * sin);
        float angle = (float) (Math.atan2(rotY, rotX) * DEGREES);

        float x = (float) (radius * alpha * MathHelper.cos((float) Math.toRadians(angle)) + centreX + swayX);
        float y = (float) (radius * alpha * MathHelper.sin((float) Math.toRadians(angle)) + centreY + swayY);
        return new Placement(x, y, angle, alpha);
    }

    /**
     * The ring's radius: the source's own build-up, in its own order - the base plus the
     * {@code Distance} row, out for an open inventory, in while sneaking, out while moving.
     */
    static float ringRadius(double distance, boolean inventoryOpen, boolean sneaking, boolean moving) {
        float radius = RING_BASE + (float) distance;
        if (inventoryOpen) {
            radius += INVENTORY_PUSH;
        }
        if (sneaking) {
            radius -= SNEAK_PULL;
        }
        if (moving) {
            radius += MOVING_PUSH;
        }
        return radius;
    }

    /**
     * One quad, centred on the marker and turned by its bearing, the source's own quarter turn.
     *
     * <p><b>The region and the destination are two different arguments, and the sprite's own size is
     * the region's.</b> {@code DrawContext}'s `u`/`v` are <i>texture pixels</i>, not a normalized
     * pair, and the drawing method it forwards to samples a `regionWidth x regionHeight` patch at that
     * pixel offset before it scales it into the `width x height` rectangle: passing the sprite's drawn
     * size as the region (the shorter overload) samples the <b>top-left `size x size` pixels of the
     * file</b> - which on this 1034-unit, mostly transparent canvas is the empty corner, so every
     * marker drew as nothing at all. The whole sprite is the region here, the drawn size is the
     * destination, and {@code SPRITE_SIZE} is what the sampler is told the file is.
     */
    private void drawArrow(DrawContext context, float x, float y, float angle, float size, int colour) {
        Quad quad = markerQuad(size);
        // `drawTexture` takes integer corners, so an odd size leaves the quad's own centre half a unit
        // off the marker's middle; the shift puts it back on the origin the source rotates about.
        float shift = -quad.x() - quad.width() * 0.5F;

        Matrix3x2fStack matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x + shift, y + shift);
        matrices.rotate((float) Math.toRadians(angle + TURN_DEGREES));
        context.drawTexture(RenderPipelines.GUI_TEXTURED, ARROW_TEXTURE,
            quad.x(), quad.y(), quad.u(), quad.v(),
            quad.width(), quad.height(),
            quad.regionWidth(), quad.regionHeight(),
            quad.textureWidth(), quad.textureHeight(), colour);
        matrices.popMatrix();
    }

    /**
     * One draw's arguments, in the order {@code DrawContext.drawTexture} takes them - the destination
     * `width x height`, the `regionWidth x regionHeight` patch of the file it samples and the file's
     * own size, which the sampler needs to normalize with.
     *
     * <p>Pure, and separate from the draw for one reason: <b>the region is not the drawn size.</b> The
     * shorter overload of that method makes them the same, which samples the top-left `size x size`
     * pixels of a 1034-unit file - the empty corner of this sprite - and drew nothing at all. Pinning
     * the two apart is the only way a test can see the difference.
     */
    static Quad markerQuad(float size) {
        int extent = Math.round(size);
        int half = Math.round(size * 0.5F);
        int sprite = (int) SPRITE_SIZE;
        return new Quad(-half, -half, 0.0F, 0.0F, extent, extent, sprite, sprite, sprite, sprite);
    }

    private Marker markerFor(PlayerEntity player) {
        for (Marker marker : markers) {
            if (marker.player == player) {
                return marker;
            }
        }
        return null;
    }

    private boolean isOtherPlayer(PlayerEntity player) {
        return player != mc.player && !player.isRemoved();
    }

    private boolean isMoving() {
        return mc.player.input.getMovementInput().y != 0.0F || mc.player.input.getMovementInput().x != 0.0F;
    }

    private int arrowColour() {
        return rgba(arrowRed.getValueInt(), arrowGreen.getValueInt(), arrowBlue.getValueInt(), arrowAlpha.getValueInt());
    }

    private int friendColour() {
        return rgba(friendRed.getValueInt(), friendGreen.getValueInt(), friendBlue.getValueInt(), friendAlpha.getValueInt());
    }

    static int rgba(int red, int green, int blue, int alpha) {
        return ((alpha & 0xFF) << 24) | ((red & 0xFF) << 16) | ((green & 0xFF) << 8) | (blue & 0xFF);
    }

    /** The colour with its alpha scaled - the source's own {@code ColorUtil.multAlpha}. */
    static int tint(int colour, float multiplier) {
        int alpha = Math.round(((colour >>> 24) & 0xFF) * MathHelper.clamp(multiplier, 0.0F, 1.0F));
        return ((alpha & 0xFF) << 24) | (colour & 0x00FFFFFF);
    }

    /** Where a marker is drawn and how far it is turned. */
    record Placement(float x, float y, float angle, float alpha) {
    }

    /**
     * Where one sprite quad is drawn, and which pixels of the file it samples.
     *
     * <p>The field names are the drawing call's own parameters: `x`/`y`/`width`/`height` are the
     * destination rectangle and rotation anchor, `u`/`v` are a pixel offset into the file,
     * `regionWidth`/`regionHeight` the patch taken from it, and `textureWidth`/`textureHeight` the
     * file's own size, which those pixel offsets are divided by.
     */
    record Quad(int x, int y, float u, float v, int width, int height,
                int regionWidth, int regionHeight, int textureWidth, int textureHeight) {
    }

    /** One other player's indicator: it fades in when they appear and out when they leave. */
    private static final class Marker {
        private final PlayerEntity player;
        private final Sway fade = new Sway();
        private boolean active;

        private Marker(PlayerEntity player, long now) {
            this.player = player;
            this.fade.set(0.0D, now);
        }
    }

    /**
     * The source's own {@code SmoothAnimation}, with the clock handed in.
     *
     * <p>The semantics are its own, and every one of them is visible: {@code run} starts a tween from
     * the value the tween currently holds; {@code safe} refuses to restart one whose target has not
     * changed (which is what lets a fade finish instead of being restarted every frame); {@code update}
     * eases with the curve while the tween is alive and snaps to the target once it is not; and a
     * curve's own tail is kept, so the exponential ease approaches its target without landing on it.
     * The clock is a parameter rather than a {@code currentTimeMillis()} read so the easing can be
     * computed in a test; the caller passes the frame's own timestamp.
     */
    static final class Sway {
        private long start;
        private double duration;
        private double from;
        private double to;
        private double value;
        private Curve curve = Curve.EXPO_OUT;

        void run(double target, double seconds, Curve curve, boolean safe, long now) {
            if (safe && isAlive(now) && (target == from || target == to || target == value)) {
                return;
            }
            this.curve = curve;
            this.start = now;
            this.duration = seconds * 1000.0D;
            this.from = this.value;
            this.to = target;
        }

        void update(long now) {
            if (isAlive(now)) {
                double part = Math.min(1.0D, Math.max(0.0D, part(now)));
                this.value = from + (to - from) * curve.at(part);
            } else {
                this.start = 0L;
                this.value = to;
            }
        }

        boolean isAlive(long now) {
            return part(now) < 1.0D;
        }

        double part(long now) {
            return duration <= 0.0D ? 1.0D : (double) (now - start) / duration;
        }

        /** The source's own instantaneous set: a tween that is already over by the time it is read. */
        void set(double value, long now) {
            run(value, 0.0001D, Curve.EXPO_OUT, false, now);
            update(now);
            this.value = value;
        }

        double value() {
            return value;
        }

        float get() {
            return (float) value;
        }
    }

    /** The two curves the module asks a tween for, out of the source's own {@code Easings}. */
    enum Curve {
        EXPO_OUT {
            @Override
            double at(double part) {
                return part == 1.0D ? 1.0D : 1.0D - Math.pow(2.0D, -10.0D * part);
            }
        },
        CUBIC_OUT {
            @Override
            double at(double part) {
                return 1.0D - Math.pow(1.0D - part, 3.0D);
            }
        };

        abstract double at(double part);
    }
}
