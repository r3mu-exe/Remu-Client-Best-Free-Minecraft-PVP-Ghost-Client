package dev.renderbridge.feature.client;

import dev.renderbridge.engine.DynamicLightingEngine;
import dev.renderbridge.event.events.AttackListener;
import dev.renderbridge.event.events.ButtonListener;
import dev.renderbridge.event.events.HudListener;
import dev.renderbridge.config.FriendStore;
import dev.renderbridge.feature.FeatureCategory;
import dev.renderbridge.feature.Feature;
import dev.renderbridge.config.BooleanSettingEntry;
import dev.renderbridge.config.KeybindSettingEntry;
import dev.renderbridge.util.ProtectedText;
import dev.renderbridge.util.RenderUtils;
import dev.renderbridge.util.VeilHush;
import dev.renderbridge.util.TextRenderer;
import dev.renderbridge.util.WorldUtils;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.hit.EntityHitResult;
import org.lwjgl.glfw.GLFW;

import java.awt.*;

public final class AllyFeature extends Feature implements ButtonListener, AttackListener, HudListener {
    private final KeybindSettingEntry addAllyKey = new KeybindSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x65,0x65,0x60,0x6C,0x5F,0x10,0x62,0x43,0x26}), GLFW.GLFW_MOUSE_BUTTON_MIDDLE, false)
            .setDescription(ProtectedText.fromInts(new int[]{0x55,0x72,0x75,0x25,0x76,0x54,0x10,0x48,0x42,0x3B,0x7B,0x3F,0x2F,0x2E,0x17,0x07,0x0B,0x47,0xFA,0xE7,0xFB,0xEE,0xEE,0xDD,0xC5}));
    public final BooleanSettingEntry guardAttack = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5F,0x79,0x78,0x6C,0x2F,0x7A,0x44,0x5D,0x47,0x3C,0x3F}), false)
            .setDescription(ProtectedText.fromInts(new int[]{0x5A,0x78,0x69,0x76,0x6C,0x1C,0x44,0x09,0x4A,0x3A,0x20,0x6D,0x33,0x2C,0x0D,0x51,0x06,0x0E,0xE8,0xB5,0xF4,0xF9,0xE9,0xDC,0xD8,0xCB,0xD7}));
    public final BooleanSettingEntry ignoreFriends = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x5F,0x79,0x78,0x6C,0x2F,0x7A,0x59,0x44}), false)
            .setDescription(ProtectedText.fromInts(new int[]{0x5A,0x7E,0x7F,0x64,0x60,0x57,0x55,0x5A,0x06,0x3E,0x3D,0x20,0x6A,0x22,0x0B,0x02,0x07,0x14,0xE8,0xB5,0xF4,0xE4,0xF2,0x99,0xD0,0xDD,0xCD,0xB8,0xB4,0xB7,0xBB}));
    public final BooleanSettingEntry friendStatus = new BooleanSettingEntry(ProtectedText.fromInts(new int[]{0x58,0x65,0x65,0x60,0x6C,0x5F,0x10,0x7A,0x52,0x3E,0x20,0x38,0x39}), false)
            .setDescription(ProtectedText.fromInts(new int[]{0x4A,0x72,0x60,0x69,0x71,0x1B,0x49,0x46,0x53,0x7F,0x3D,0x2B,0x6A,0x3A,0x17,0x04,0x49,0x15,0xF9,0xB5,0xF3,0xE2,0xED,0xD0,0xD8,0xC8,0x84,0xBC,0xAE,0xF3,0xA9,0xE1,0x98,0x85,0x85,0x80,0x8C,0x7F,0x30,0x66,0x74,0x1F,0x5A,0x42,0x5E}));

    private FriendStore manager;

    public AllyFeature() {
        super(ProtectedText.fromInts(new int[]{0x58,0x65,0x65,0x60,0x6C,0x5F,0x43}), ProtectedText.fromInts(new int[]{0x4A,0x7F,0x65,0x76,0x22,0x56,0x5F,0x4D,0x53,0x33,0x31,0x6D,0x27,0x22,0x13,0x14,0x1D,0x47,0xF5,0xE1,0xB2,0xF8,0xEF,0x99,0xCF,0xC0,0xD1,0xFD,0xB9,0xB2,0xA6,0xE6,0x8A,0xD7,0x88,0x8A,0xC2,0x78,0x75,0x7B,0x72,0x5E,0x5D,0x43,0x0A,0x50,0x2C,0x24,0x28,0x21,0x5C,0x1C,0x14,0x4B,0x19,0xF6,0xE3,0xAF,0xEC,0xDC,0xCC,0xD6,0x88,0xC0,0xFE,0xA7,0xA0,0xA4,0xBB,0x9E,0x82,0xC9,0x80,0x6D,0x7D,0x68,0x64,0x67,0x5D,0x55,0x0F}), -1, FeatureCategory.INTERFACE);
        addSettings(addAllyKey, guardAttack, ignoreFriends, friendStatus);
        setKey(-1);
    }

    @Override
    public void onEnable() {
        manager = DynamicLightingEngine.INSTANCE.getFriendManager();

        eventBus.add(ButtonListener.class, this);
        eventBus.add(AttackListener.class, this);
        eventBus.add(HudListener.class, this);

        super.onEnable();
    }

    @Override
    public void onDisable() {
        eventBus.remove(ButtonListener.class, this);
        eventBus.remove(AttackListener.class, this);
        eventBus.remove(HudListener.class, this);

        super.onDisable();
    }

    @Override
    public void onButtonPress(ButtonEvent event) {
        if(mc.player == null)
            return;

        if(mc.currentScreen != null)
            return;

        if(mc.crosshairTarget instanceof EntityHitResult hitResult) {
            Entity entity = hitResult.getEntity();

            if(entity instanceof PlayerEntity player) {
                if (event.button == addAllyKey.getKey() && event.action == GLFW.GLFW_PRESS) {
                    if(!manager.isFriend(player))
                        manager.addFriend(player);
                    else manager.removeFriend(player);
                }
            }
        }
    }

    @Override
    public void onAttack(AttackEvent event) {
        if(!guardAttack.getValue())
            return;

        if(manager.isTrackingFriend())
            event.cancel();
    }

    @Override
    public void onRenderHud(HudEvent event) {
        // DrawContext: stays in the game's framebuffer, so it hides locally in both modes.
        if (VeilHush.mutesNativeHud()) return;
        if(!friendStatus.getValue())
            return;

        DrawContext context = event.context;
        RenderUtils.unscaledProjection(context);
        if(WorldUtils.getHitResult(100) instanceof EntityHitResult hitResult) {
            Entity entity = hitResult.getEntity();

            if(entity instanceof PlayerEntity player) {
                if(manager.isFriend(player)) {
                    TextRenderer.drawCenteredString(ProtectedText.fromInts(new int[]{0x4E,0x7B,0x6D,0x7C,0x67,0x49,0x10,0x40,0x55,0x7F,0x32,0x3F,0x23,0x26,0x16,0x15}), context, (mc.getWindow().getWidth() / 2), (mc.getWindow().getHeight() / 2) + 25, Color.GREEN.getRGB());
                }
            }
        }
        RenderUtils.scaledProjection(context);
    }
}

