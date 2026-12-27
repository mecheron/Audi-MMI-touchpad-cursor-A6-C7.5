/*
 * Copyright (c) 2026 Riccardo (mecheron). GPL-3.0-or-later, see LICENSE.
 */
package local.aacursor;

/**
 * v0.3: two simulated fingers left and right of the cursor, for the map's
 * zoom. A slide up spreads them (zoom in), a slide down closes them. At the end of
 * their travel they lift and start again, so one long slide keeps zooming.
 *
 * They never get closer than 180 pixels: Android ignores a pinch narrower
 * than about 27 mm.
 */
final class Pinch {
    private static final int MIN = 90;
    private static final int MAX = 190;
    // At zoom 100 in the green menu
    private static final double PER_STEP = 0.01;

    private static final int DOWN = 0;
    private static final int UP = 1;
    private static final int MOVE = 2;
    private static final int POINTER_DOWN = 5;
    private static final int POINTER_UP = 6;

    /** action and index as in Android's MotionEvent; count 1 sends only the first finger. */
    interface Output {
        void fingers(int count, int x0, int x1, int y, int action, int index);
    }

    private final Output output;
    private final int width;
    private int cx;
    private int cy;
    private double half;
    private boolean down = false;

    Pinch(int width, Output output) {
        this.width = width;
        this.output = output;
    }

    boolean isDown() {
        return this.down;
    }

    void start(int x, int y) {
        this.cx = Math.max(MAX, Math.min(this.width - 1 - MAX, x));
        this.cy = y;
    }

    /** Positive steps zoom in. */
    void move(int steps) {
        if (steps == 0) {
            return;
        }
        if (!this.down) {
            press(steps > 0 ? MIN : MAX);
        }
        double next = this.half * Math.exp(Math.max(-40, Math.min(40, steps)) * PER_STEP * Settings.zoom / 100.0);
        this.half = Math.max(MIN, Math.min(MAX, next));
        send(2, MOVE, 0);
        if (next >= MAX || next <= MIN) {
            lift();
        }
    }

    void lift() {
        if (!this.down) {
            return;
        }
        this.down = false;
        send(2, POINTER_UP, 1);
        send(1, UP, 0);
    }

    private void press(int start) {
        this.half = start;
        this.down = true;
        send(1, DOWN, 0);
        send(2, POINTER_DOWN, 1);
    }

    private void send(int count, int action, int index) {
        int h = (int) Math.round(this.half);
        this.output.fingers(count, this.cx - h, this.cx + h, this.cy, action, index);
    }
}
