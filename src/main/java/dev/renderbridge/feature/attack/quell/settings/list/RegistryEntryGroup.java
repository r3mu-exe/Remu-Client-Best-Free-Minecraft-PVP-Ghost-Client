package dev.renderbridge.feature.attack.quell.settings.list;
import java.util.function.Predicate;
public record RegistryEntryGroup<T>(CharSequence label, Predicate<T> predicate) {
    public boolean matches(T entry) { return predicate.test(entry); }
}
