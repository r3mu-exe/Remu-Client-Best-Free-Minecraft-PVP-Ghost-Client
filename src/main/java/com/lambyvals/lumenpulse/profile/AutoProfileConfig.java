package com.lambyvals.lumenpulse.profile;

/** Mutable, validated settings shared by the Smart and CPS modes. */
public final class AutoProfileConfig {
    public enum Mode {
        SMART,
        CPS
    }

    public enum HitMode {
        ALWAYS,
        TARGET_ONLY
    }

    public enum AimPosition {
        CENTER,
        RANDOM
    }

    public Mode mode = Mode.SMART;
    public Smart smart = new Smart();
    public Cps cps = new Cps();

    public static AutoProfileConfig defaults() {
        return new AutoProfileConfig();
    }

    public void validate() {
        if (mode == null) {
            mode = Mode.SMART;
        }
        if (smart == null) {
            smart = new Smart();
        }
        if (cps == null) {
            cps = new Cps();
        }
        cps.validate();
    }

    public static final class Smart {
        public boolean autoAim = true;
        public boolean stunSlam = true;
        public boolean clickSimulation = true;
        public boolean useSpearReach = false;
        public boolean workWithElytra = true;
    }

    public static final class Cps {
        public double minimumCps = 16.8;
        public double maximumCps = 21.8;
        public double doubleClickChance = 0.0;
        public HitMode hitMode = HitMode.ALWAYS;
        public boolean players = true;
        public boolean mobs = false;
        public double speed = 8.0;
        public double sensitivity = 8.0;
        public double prediction = 0.82;
        public double distance = 4.403;
        public AimPosition aimPosition = AimPosition.CENTER;
        public boolean onlyWeapon = true;
        public boolean verticalAim = true;
        public boolean clickSimulation = true;
        public boolean stunSlam = true;
        public boolean useSpearReach = false;
        public boolean workWithElytra = true;

        void validate() {
            minimumCps = finiteClamp(minimumCps, 1.0, 30.0, 16.8);
            maximumCps = finiteClamp(maximumCps, 1.0, 30.0, 21.8);
            if (minimumCps > maximumCps) {
                double lowerBound = maximumCps;
                maximumCps = minimumCps;
                minimumCps = lowerBound;
            }
            doubleClickChance = finiteClamp(doubleClickChance, 0.0, 100.0, 0.0);
            speed = finiteClamp(speed, 0.1, 20.0, 8.0);
            sensitivity = finiteClamp(sensitivity, 0.1, 20.0, 8.0);
            prediction = finiteClamp(prediction, 0.0, 2.0, 0.82);
            distance = finiteClamp(distance, 1.0, 8.0, 4.403);
            if (hitMode == null) {
                hitMode = HitMode.ALWAYS;
            }
            if (aimPosition == null) {
                aimPosition = AimPosition.CENTER;
            }
        }
    }

    private static double finiteClamp(double value, double minimum, double maximum, double fallback) {
        if (!Double.isFinite(value)) {
            return fallback;
        }
        return Math.max(minimum, Math.min(maximum, value));
    }
}

