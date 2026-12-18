package dev.renderbridge.mixin;

import dev.renderbridge.compat.CoreAssets;
import net.minecraft.resource.LifecycledResourceManagerImpl;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Round 30's asset split, seen from the game's side: every lookup the resource manager answers
 * also answers for whatever {@code core.bin} carries.
 *
 * <p><b>Why this class and not a registered pack.</b> A pack is scanned when the pack manager is
 * built, long before the core is injected - a pack added afterwards is never read. So the core's
 * assets are served where they are asked for instead, and the ask happens here:
 * {@code MinecraftClient.getResourceManager()} is a {@code ReloadableResourceManagerImpl} whose
 * every method delegates to the {@code LifecycledResourceManagerImpl} it rebuilt on the last
 * reload, and each reloader is handed that same object. Hooking this one class therefore covers
 * both the live lookups (a texture, a sound at play time, a shader compiled on first use) and the
 * reload-time ones (sounds.json's file checks, the shader definitions walk, a language pass).
 *
 * <p><b>What it costs when nothing has moved.</b> Nothing: before the core is injected
 * {@link CoreAssets} answers with an empty namespace set, and a lookup for a namespace the core
 * does not carry - which is every vanilla file, and there are tens of thousands of them on start -
 * is one set lookup.
 *
 * <p>Every handler answers with the core's entry <i>in front of</i> the packs' own, never instead
 * of them: the loader jar is still a pack, and the files it kept (its icon, its sounds.json, the
 * language files) have to keep answering exactly as they did.
 */
@Mixin(LifecycledResourceManagerImpl.class)
public abstract class JasperMixin {

    @Inject(method = "getResource", at = @At("HEAD"), cancellable = true)
    private void renderbridge$coreResource(Identifier id, CallbackInfoReturnable<Optional<Resource>> cir) {
        Resource resource = renderbridge$coreResource(id);
        if (resource != null) {
            cir.setReturnValue(Optional.of(resource));
        }
    }

    @Inject(method = "getAllResources", at = @At("RETURN"), cancellable = true)
    private void renderbridge$coreResources(Identifier id, CallbackInfoReturnable<List<Resource>> cir) {
        Resource resource = renderbridge$coreResource(id);
        if (resource == null) {
            return;
        }
        List<Resource> merged = new ArrayList<>(1 + cir.getReturnValue().size());
        merged.add(resource);
        merged.addAll(cir.getReturnValue());
        cir.setReturnValue(merged);
    }

    @Inject(method = "findResources", at = @At("RETURN"), cancellable = true)
    private void renderbridge$coreFindResources(String path, Predicate<Identifier> allowed,
                                        CallbackInfoReturnable<Map<Identifier, Resource>> cir) {
        Map<Identifier, Resource> merged = new LinkedHashMap<>(cir.getReturnValue());
        renderbridge$collect(path, allowed, (id, resource) -> merged.putIfAbsent(id, resource));
        cir.setReturnValue(merged);
    }

    @Inject(method = "findAllResources", at = @At("RETURN"), cancellable = true)
    private void renderbridge$coreFindAllResources(String path, Predicate<Identifier> allowed,
                                           CallbackInfoReturnable<Map<Identifier, List<Resource>>> cir) {
        Map<Identifier, List<Resource>> merged = new LinkedHashMap<>(cir.getReturnValue());
        renderbridge$collect(path, allowed, (id, resource) -> merged.merge(id, List.of(resource), (existing, added) -> {
            List<Resource> both = new ArrayList<>(existing.size() + 1);
            both.add(added.get(0));
            both.addAll(existing);
            return both;
        }));
        cir.setReturnValue(merged);
    }

    @Inject(method = "getAllNamespaces", at = @At("RETURN"), cancellable = true)
    private void renderbridge$coreNamespaces(CallbackInfoReturnable<Set<String>> cir) {
        Set<String> extra = CoreAssets.namespaces();
        if (extra.isEmpty()) {
            return;
        }
        Set<String> merged = new LinkedHashSet<>(cir.getReturnValue());
        merged.addAll(extra);
        cir.setReturnValue(merged);
    }

    /** One core entry as a {@link Resource}, or null when the core does not carry that file. */
    private static Resource renderbridge$coreResource(Identifier id) {
        if (id == null) {
            return null;
        }
        byte[] bytes = CoreAssets.bytes(id.getNamespace(), id.getPath());
        if (bytes == null) {
            return null;
        }
        return new Resource(CoreAssets.pack(), () -> new java.io.ByteArrayInputStream(bytes));
    }

    /** Walks the core's entries under one directory and offers each to the caller. */
    private static void renderbridge$collect(String path, Predicate<Identifier> allowed,
                                     java.util.function.BiConsumer<Identifier, Resource> sink) {
        String start = path == null ? "" : path;
        while (start.startsWith("/")) start = start.substring(1);
        while (start.endsWith("/")) start = start.substring(0, start.length() - 1);
        String under = start.isEmpty() ? "" : start + "/";
        for (String namespace : CoreAssets.namespaces()) {
            String root = "assets/" + namespace + "/";
            for (String name : CoreAssets.names()) {
                if (!name.startsWith(root + under)) {
                    continue;
                }
                // The id is relative to the namespace root, not to the directory walked: a
                // listing of `shaders` yields `shaders/x.vsh`, which is what the reader opens.
                String relative = name.substring(root.length());
                // A shipped name the game cannot address (a licence text with capitals beside a
                // face) is skipped, never thrown: this walk runs inside the first resource
                // reload, i.e. inside MinecraftClient's constructor, where an exception is a
                // crash report under "Initializing game" and no client at all.
                Identifier id = CoreAssets.idOrNull(namespace, relative);
                if (id == null) {
                    continue;
                }
                if (allowed != null && !allowed.test(id)) {
                    continue;
                }
                byte[] bytes = CoreAssets.bytes(namespace, relative);
                if (bytes == null) {
                    continue;
                }
                sink.accept(id, new Resource(CoreAssets.pack(), () -> new java.io.ByteArrayInputStream(bytes)));
            }
        }
    }
}
