package dev.renderbridge.feature.visual.rive;

import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.world.World;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;

/**
 * Releon's own "who did we just hit" memory, ported 1:1 from {@code FragEffectDeathMemoryTracker}.
 *
 * <p><b>Why a memory at all.</b> The effect fires when something <i>dies</i>, and a client learns
 * that from the world, not from the packet it sent: an attack is remembered when it lands, and every
 * tick the entities it remembers are checked for death. That is what lets the effect start on the
 * frame the death is visible rather than a round trip later - and it is also what keeps a kill by
 * somebody else out of it, because the only entities in the list are the ones this client hit.
 *
 * <p><b>The two windows are the source's.</b> A memory lives {@value #MEMORY_LIFETIME_MS} ms and is
 * refreshed by every later hit on the same entity, and once the entity is confirmed dead the memory
 * is kept for a further {@value #CONFIRMED_DEATH_GRACE_MS} ms so the same death cannot be reported
 * twice while the corpse is still being drawn. At most {@value #MAX_MEMORIES} of them are held; the
 * oldest goes first.
 */
public final class RiveLedger {

    /** How many attacks are remembered at once, the source's own ceiling. */
    public static final int MAX_MEMORIES = 12;
    /** How long a memory lives without being refreshed, and after it fires. */
    public static final long MEMORY_LIFETIME_MS = 950L;
    /** How long a confirmed death is kept before it is forgotten. */
    public static final long CONFIRMED_DEATH_GRACE_MS = 300L;

    private final MinecraftClient client = MinecraftClient.getInstance();
    private final List<Memory> memories = new ArrayList<>();

    /**
     * Remembers an entity that was just hit.
     *
     * <p>An entity the client has never seen ticked ({@code age < 2}) is refused, and so is the
     * player: the source's own two guards, and both matter - an entity that just appeared on the
     * client is one whose health is not known yet, so "it died" would be a guess.
     */
    public void remember(LivingEntity entity, boolean allowNonPlayer) {
        if (entity == null || entity == this.client.player || entity.age < 2 || !entity.isAlive()) {
            return;
        }
        if (!allowNonPlayer && !(entity instanceof PlayerEntity)) {
            return;
        }

        for (Memory memory : this.memories) {
            if (memory.matches(entity)) {
                memory.refresh(entity);
                return;
            }
        }

        while (this.memories.size() >= MAX_MEMORIES) {
            this.memories.removeFirst();
        }
        this.memories.add(new Memory(entity));
    }

    /** One tick: everything expired or gone is dropped, everything that died is reported once. */
    public void tick(Consumer<LivingEntity> onConfirmedDeath) {
        if (this.memories.isEmpty()) {
            return;
        }

        Iterator<Memory> iterator = this.memories.iterator();
        while (iterator.hasNext()) {
            Memory memory = iterator.next();
            if (!memory.isActive()) {
                iterator.remove();
                continue;
            }
            if (memory.shouldDiscard(this.client)) {
                iterator.remove();
                continue;
            }
            if (!memory.triggered && memory.shouldTrigger(this.client)) {
                onConfirmedDeath.accept(memory.entity);
                memory.markTriggered();
            }
            if (!memory.isActive()) {
                iterator.remove();
            }
        }
    }

    /** How many attacks are being remembered; the module's own bookkeeping and the tests'. */
    public int size() {
        return this.memories.size();
    }

    public void clear() {
        this.memories.clear();
    }

    /** Whether an entity is dead beyond argument: no health, dying, or already in its death animation. */
    public static boolean confirmedDead(LivingEntity entity) {
        return entity != null && (entity.getHealth() <= 0.0F || entity.isDead() || entity.deathTime > 0);
    }

    /**
     * Whether a memory is still worth keeping: one whose entity is gone from the world, or whose
     * client has left it, is dropped - unless it is already dead, which is the one case the memory
     * exists for.
     */
    public static boolean shouldDiscard(MinecraftClient client, LivingEntity entity, int entityId, boolean dead) {
        if (dead) {
            return false;
        }
        World world = client == null ? null : client.world;
        if (world == null || entity == null) {
            return true;
        }
        Entity live = world.getEntityById(entityId);
        return entity.isRemoved() || live == null;
    }

    /** One hit: the entity, when its memory runs out and whether it has already been reported. */
    private static final class Memory {
        private final int entityId;
        private LivingEntity entity;
        private long expiresAt;
        private boolean triggered;

        private Memory(LivingEntity entity) {
            this.entity = entity;
            this.entityId = entity.getId();
            this.expiresAt = System.currentTimeMillis() + MEMORY_LIFETIME_MS;
        }

        private boolean matches(LivingEntity other) {
            return other.getId() == this.entityId;
        }

        private void refresh(LivingEntity entity) {
            if (confirmedDead(this.entity)) {
                return;
            }
            this.entity = entity;
            this.triggered = false;
            this.expiresAt = System.currentTimeMillis() + MEMORY_LIFETIME_MS;
        }

        private boolean shouldTrigger(MinecraftClient client) {
            if (confirmedDead(this.entity)) {
                return true;
            }

            // Some multiplayer backends remove a dead player immediately without sending a
            // client-side death flag or a zero-health update. The hit memory is deliberately
            // short-lived, so a nearby target disappearing from the tracked world in that window
            // is the server's death signal. The distance guard avoids treating ordinary far-away
            // chunk unloads as kills.
            if (client == null || client.player == null || client.world == null
                    || this.entity == null) {
                return false;
            }
            boolean gone = this.entity.isRemoved()
                    || client.world.getEntityById(this.entityId) == null;
            return gone && client.player.squaredDistanceTo(this.entity) <= 48.0D * 48.0D;
        }

        private boolean shouldDiscard(MinecraftClient client) {
            if (!confirmedDead(this.entity) && isNearbyGone(client)) {
                // Give the server-removal death signal to shouldTrigger() before discarding it.
                return false;
            }
            return RiveLedger.shouldDiscard(client, this.entity, this.entityId,
                    confirmedDead(this.entity));
        }

        private boolean isNearbyGone(MinecraftClient client) {
            if (client == null || client.player == null || client.world == null || this.entity == null) {
                return false;
            }
            boolean gone = this.entity.isRemoved() || client.world.getEntityById(this.entityId) == null;
            return gone && client.player.squaredDistanceTo(this.entity) <= 48.0D * 48.0D;
        }

        private void markTriggered() {
            this.triggered = true;
            this.expiresAt = System.currentTimeMillis() + CONFIRMED_DEATH_GRACE_MS;
        }

        private boolean isActive() {
            return System.currentTimeMillis() <= this.expiresAt;
        }
    }
}
