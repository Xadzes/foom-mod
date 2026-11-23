package com.foom.entity;

public enum CaterpillarMood {
    NEUTRAL, CONTENT, DROWSY, FRIGHTENED, DEFENSIVE;

    private static final CaterpillarMood[] MOODS = values();
    static CaterpillarMood byIndex(int value) {
        return value >= 0 && value < MOODS.length ? MOODS[value] : NEUTRAL;
    }

    static final class State {
        private long contentUntil;
        private long startledUntil;
        private long lastBusy = Long.MIN_VALUE;

        void feed(long now) { contentUntil = now + 70; }
        void startle(long now) { startledUntil = now + 45; }

        CaterpillarMood update(Caterpillar mount, long now, boolean defending) {
            boolean active = defending || mount.isVehicle() || mount.isInLiquid()
                    || mount.getDeltaMovement().horizontalDistanceSqr() > 0.0004
                    || now < startledUntil || now < contentUntil;
            if (lastBusy == Long.MIN_VALUE || active) lastBusy = now;
            if (now < startledUntil) return FRIGHTENED;
            if (defending || mount.hasBombardierOrgan()) return DEFENSIVE;
            if (now < contentUntil) return CONTENT;
            return now - lastBusy >= 400 ? DROWSY : NEUTRAL;
        }
    }
}
