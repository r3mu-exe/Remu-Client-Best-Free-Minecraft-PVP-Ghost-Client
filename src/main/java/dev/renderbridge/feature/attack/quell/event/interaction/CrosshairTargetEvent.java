package dev.renderbridge.feature.attack.quell.event.interaction;
import dev.renderbridge.feature.attack.quell.event.Event;
import net.minecraft.util.hit.HitResult;
public final class CrosshairTargetEvent extends Event {
    public HitResult target;
    public CrosshairTargetEvent(HitResult target) { this.target = target; }
}
