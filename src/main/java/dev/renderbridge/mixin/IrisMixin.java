package dev.renderbridge.mixin;

import dev.renderbridge.event.EventDispatcher;
import dev.renderbridge.event.events.PlayerInputListener;
import dev.renderbridge.compat.Access;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import net.minecraft.util.PlayerInput;
import net.minecraft.util.math.Vec2f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Offers the movement input this tick to the client before the player uses it.
 *
 * <p>The record is built and consumed inside one tick, so this is the only place a module can both
 * read it and replace it - which is what lets a detached camera take the WASD and leave the body
 * standing still. The handler is private and annotated, as a mixin class requires: a second,
 * non-private member in a mixin class makes the transformer refuse the whole class.
 */
@Mixin(KeyboardInput.class)
public class IrisMixin {
	@Inject(method = "tick", at = @At("TAIL"))
	private void renderbridge$playerInput(CallbackInfo ci) {
		Input self = (Input) (Object) this;
		PlayerInput original = self.playerInput;
		PlayerInputListener.PlayerInputEvent event = new PlayerInputListener.PlayerInputEvent(self.playerInput);
		EventDispatcher.fire(event);
		self.playerInput = event.getInput() == null ? PlayerInput.DEFAULT : event.getInput();
		if (!self.playerInput.equals(original)) {
			PlayerInput changed = self.playerInput;
			float forward = (changed.forward() ? 1.0F : 0.0F) - (changed.backward() ? 1.0F : 0.0F);
			float sideways = (changed.left() ? 1.0F : 0.0F) - (changed.right() ? 1.0F : 0.0F);
			Access.inputVector(self, new Vec2f(sideways, forward).normalize());
		}
	}
}
