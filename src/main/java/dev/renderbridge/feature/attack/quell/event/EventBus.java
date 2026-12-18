package dev.renderbridge.feature.attack.quell.event;
import java.lang.reflect.Method;
import java.lang.reflect.InvocationTargetException;
import java.util.*;
/** Compatibility dispatch preserves the source's per-method priority and registration order. */
public final class EventBus {
    private record Binding(Object owner, Method method, Class<?> type, EventPriority priority) {}
    private static final List<Binding> bindings = new ArrayList<>();
    public static synchronized void subscribe(Object owner) {
        unsubscribe(owner);
        for (Method m : owner.getClass().getDeclaredMethods()) {
            Subscribe tag = m.getAnnotation(Subscribe.class);
            if (tag == null || m.getParameterCount() != 1) continue;
            m.setAccessible(true);
            bindings.add(new Binding(owner,m,m.getParameterTypes()[0],tag.priority()));
        }
        bindings.sort(Comparator.comparing(Binding::priority));
    }
    public static synchronized void unsubscribe(Object owner) { bindings.removeIf(b -> b.owner == owner); }
    public static void post(Event event) {
        List<Binding> snapshot;
        synchronized(EventBus.class) { snapshot = List.copyOf(bindings); }
        for (Binding b : snapshot) {
            if (!b.type.isInstance(event)) continue;
            try { b.method.invoke(b.owner,event); }
            catch (InvocationTargetException failure) { throw new IllegalStateException("Input dispatch failed",failure.getCause()); }
            catch (ReflectiveOperationException failure) { throw new IllegalStateException("Input dispatch failed",failure); }
        }
    }
}
