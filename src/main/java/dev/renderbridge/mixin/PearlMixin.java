package dev.renderbridge.mixin;

import dev.renderbridge.compat.CompatFacade;
import net.minecraft.text.TextVisitFactory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Name Protect's hook: the string a piece of chat, a name tag or any other rendered text is
 * <i>about to be visited as</i> is offered to the loaded module first.
 *
 * <p>Every rendered run of characters reaches the screen through this factory — it is what turns a
 * {@code String} plus its formatting codes into the character stream a renderer walks — so masking
 * here catches chat, tab list, name tags, the HUD, screens and the arraylist alike, without a single
 * call site. The four-argument overload is the entry point every caller uses, and it delegates to
 * the five-argument one with the same style on both sides; that single inner call is what the
 * argument is taken from, which is why one injection covers the whole delegate chain.
 *
 * <p>Nothing is decided here: the loaded module publishes the mask (what to replace, and with what)
 * on {@link CompatFacade}, and with no module on {@link CompatFacade#remapNames(String)} is one
 * boolean read that returns the string unchanged, byte for byte. The handler is private and
 * annotated, as a mixin class requires.
 */
@Mixin(TextVisitFactory.class)
public class PearlMixin {
	@ModifyArg(
			method = "visitFormatted(Ljava/lang/String;ILnet/minecraft/text/Style;Lnet/minecraft/text/CharacterVisitor;)Z",
			at = @At(
					value = "INVOKE",
					target = "Lnet/minecraft/text/TextVisitFactory;visitFormatted(Ljava/lang/String;ILnet/minecraft/text/Style;Lnet/minecraft/text/Style;Lnet/minecraft/text/CharacterVisitor;)Z",
					ordinal = 0),
			index = 0)
	private static String renderbridge$maskNames(String text) {
		return CompatFacade.remapNames(text);
	}
}
