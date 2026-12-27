/*
 * Copyright (c) 2026 Riccardo (mecheron). GPL-3.0-or-later, see LICENSE.
 */
package local.aacursor;

/**
 * v0.5: the four keys around the knob, one alone or two together.
 *
 * Only decides what was meant; Moves carries it out. Times are passed in.
 * The keypanel code of the HMI (ComboKeyDetector) holds back a press of the
 * lower left key for up to 500 ms, or until it is released, in case one of its own
 * pairs follows. KeyTiming shortens that on the Android Auto screen; if it can't,
 * the lower right key waits longer before it acts alone.
 */
final class Corners {
    static final int NW = 0;
    static final int NE = 1;
    static final int SW = 2;
    static final int SE = 3;

    static final int PAIR_TOP = 1;
    static final int PAIR_BOTTOM = 2;
    static final int PAIR_RIGHT = 3;

    // How long a key is down before it keeps moving
    private static final int HOLD_MS = 250;
    // The same while the HMI holds back the lower left key (KeyTiming couldn't change that)
    private static final int[] SLOW_HOLD_MS = {250, 250, 80, 560};
    private static final long SE_RELEASE_WAIT_MS = 160;
    // A release that never came
    private static final long LOST_MS = 15000;

    interface Output {
        void step(int key);

        void hold(int key);

        void pair(int pair);

        /** Every key is up again, or the action must stop. */
        void end();
    }

    private final Output output;
    private final boolean[] down = new boolean[4];
    private int single = -1;
    private long since = 0;
    private boolean holding = false;
    private boolean paired = false;
    private long waitUntil = 0;

    Corners(Output output) {
        this.output = output;
    }

    void press(int key, long now) {
        if (this.down[key]) {
            return;
        }
        boolean waiting = this.waitUntil > 0;
        this.waitUntil = 0;
        int other = waiting ? SE : only();
        this.down[key] = true;
        if (this.paired) {
            return;
        }
        if (other < 0) {
            this.single = key;
            this.since = now;
            return;
        }
        int pair = pairOf(other, key);
        if (this.holding) {
            // Already moving with the first key: the second changes nothing
            return;
        }
        if (pair == 0) {
            if (waiting) {
                this.output.step(SE);
                this.output.end();
                this.single = key;
                this.since = now;
            }
            return;
        }
        this.single = -1;
        this.paired = true;
        this.since = now;
        this.output.pair(pair);
    }

    void release(int key, long now) {
        if (!this.down[key]) {
            return;
        }
        this.down[key] = false;
        if (this.paired) {
            // The first of the two up ends it
            this.output.end();
            if (!any()) {
                this.paired = false;
            }
            return;
        }
        if (this.single == key) {
            boolean held = this.holding;
            this.single = -1;
            this.holding = false;
            if (held) {
                this.output.end();
            } else if (key == SE && !KeyTiming.isQuick()) {
                this.waitUntil = now + SE_RELEASE_WAIT_MS;
            } else {
                this.output.step(key);
                this.output.end();
            }
        }
    }

    /** Called about every 50 ms while busy(). */
    void tick(long now) {
        if (this.waitUntil > 0 && now >= this.waitUntil) {
            this.waitUntil = 0;
            this.output.step(SE);
            this.output.end();
        }
        if (this.single >= 0 && !this.holding && now - this.since >= (KeyTiming.isQuick() ? HOLD_MS : SLOW_HOLD_MS[this.single])) {
            this.holding = true;
            this.output.hold(this.single);
        }
        if (any() && now - this.since >= LOST_MS) {
            cancel();
        }
    }

    boolean busy() {
        return any() || this.waitUntil > 0;
    }

    void cancel() {
        boolean was = busy();
        for (int i = 0; i < 4; i++) {
            this.down[i] = false;
        }
        this.single = -1;
        this.holding = false;
        this.paired = false;
        this.waitUntil = 0;
        if (was) {
            this.output.end();
        }
    }

    private boolean any() {
        return this.down[0] || this.down[1] || this.down[2] || this.down[3];
    }

    /** The key that is down, or -1. */
    private int only() {
        for (int i = 0; i < 4; i++) {
            if (this.down[i]) {
                return i;
            }
        }
        return -1;
    }

    private static int pairOf(int a, int b) {
        int both = 1 << a | 1 << b;
        return both == (1 << NW | 1 << NE) ? PAIR_TOP
                : both == (1 << SW | 1 << SE) ? PAIR_BOTTOM
                : both == (1 << NE | 1 << SE) ? PAIR_RIGHT : 0;
    }
}
