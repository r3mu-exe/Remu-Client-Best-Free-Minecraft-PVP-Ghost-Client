package dev.renderbridge.feature.attack.quell.event;
public class Event {
    public boolean cancelled;
    public Event() {} public Event(EventPhase phase) {}
    public void post() { EventBus.post(this); }
    public static int getEventCounter() { return 0; }
    public void cancel() { cancelled = true; }
    public boolean isCancelled() { return cancelled; }
}
