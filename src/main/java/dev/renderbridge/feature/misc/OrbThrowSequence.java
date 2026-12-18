package dev.renderbridge.feature.misc;

final class OrbThrowSequence {
    private Action action = Action.FIND_AND_AIM;

    Action action() {
        return action;
    }

    void aimPrepared() {
        action = Action.FIRE;
    }

    void fired() {
        action = Action.RESTORE;
    }

    void restored() {
        action = Action.FIND_AND_AIM;
    }

    void reset() {
        action = Action.FIND_AND_AIM;
    }

    enum Action {
        FIND_AND_AIM,
        FIRE,
        RESTORE
    }
}
