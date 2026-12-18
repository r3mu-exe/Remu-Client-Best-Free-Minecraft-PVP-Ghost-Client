package com.lambyvals.lumenflare;

/** Pure routing for the optional aim and automatic blast stages. */
public final class SafeFlareFlow {
    private SafeFlareFlow() {
    }

    public static Step beforeGlowstone(boolean aim) {
        return aim ? Step.AIM_GLOWSTONE : Step.PLACE_GLOWSTONE;
    }

    public static Step afterGlowstone(boolean autoBlast, boolean aim) {
        if (!autoBlast) {
            return Step.COMPLETE;
        }
        return aim ? Step.AIM_BLAST : Step.BLAST_FLARE;
    }

    public enum Step {
        AIM_GLOWSTONE,
        PLACE_GLOWSTONE,
        AIM_BLAST,
        BLAST_FLARE,
        COMPLETE
    }
}
