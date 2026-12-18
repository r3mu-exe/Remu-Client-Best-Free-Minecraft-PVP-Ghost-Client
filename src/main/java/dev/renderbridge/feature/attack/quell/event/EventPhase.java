package dev.renderbridge.feature.attack.quell.event;
public enum EventPhase { PRE, POST; public static boolean isDispatchStateClear() { return false; } public static boolean getDispatchState() { return true; } public static void setDispatchState(boolean ignored) {} }
