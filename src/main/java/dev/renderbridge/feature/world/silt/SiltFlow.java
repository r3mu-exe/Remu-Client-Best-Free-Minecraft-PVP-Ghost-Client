package dev.renderbridge.feature.world.silt;

import dev.renderbridge.compat.CompatFacade;
import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.event.events.MovementPacketListener;
import dev.renderbridge.util.KeyUtils;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

/** Installs the original start, movement and end phases once for the three modules. */
public final class SiltFlow {
    private static final Map<Integer, Boolean> KEYS = new HashMap<>();

    private SiltFlow() {
    }

    public static void install(EventDispatcher events, SiltLatticeFeature lattice,
                               SiltWeaveFeature weave, SiltWickFeature wick) {
        SiltFeature[] features = {lattice, weave, wick};
        events.add(MovementPacketListener.class, Arc::beforeMovementPacket);
        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            Arc.onStartTick();
            Contact.onTick();
            if (client.player == null || client.world == null) return;
            for (SiltFeature feature : features) {
                if (feature.isEnabled()) feature.onTick();
            }
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            try {
                if (client.player != null && client.world != null) {
                    for (SiltFeature feature : features) {
                        if (feature.isEnabled()) feature.onTickEnd();
                    }
                }
            } finally {
                Arc.onTickEnd();
            }
        });
        CompatFacade.onCellUpdate = CellTracker::onBlockUpdate;
        CompatFacade.beforeCellUse = player -> {
            CellTracker.expectOwnPlacement(player);
            CellTracker.beginOwnUse(player);
        };
        CompatFacade.afterCellUse = CellTracker::endOwnUse;
    }

    static boolean consumePress(int key) {
        if (key == GLFW.GLFW_KEY_UNKNOWN) return false;
        boolean down = KeyUtils.isActivationPhysicallyHeld(key);
        Boolean wasDown = KEYS.put(key, down);
        return down && !Boolean.TRUE.equals(wasDown);
    }
}
