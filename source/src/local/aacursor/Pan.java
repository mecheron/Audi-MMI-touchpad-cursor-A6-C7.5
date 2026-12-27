/*
 * Copyright (c) 2026 Riccardo (mecheron). GPL-3.0-or-later, see LICENSE.
 */
package local.aacursor;

/**
 * v0.5: moves the map by dragging it with one simulated finger. The finger goes
 * the other way than the map view. At the end of its travel it rests, lifts
 * and starts again; it always rests before it lifts, so the map doesn't slide on.
 */
final class Pan {
    private static final int TRAVEL = 120;
    private static final int PER_TICK = 20;
    private static final int STEP_TICKS = 4;
    private static final int REST_TICKS = 2;

    interface Output {
        void touch(int fingers, int x, int y);
    }

    private final int width;
    private final int height;
    private final Output output;
    private int ax;
    private int ay;
    private int dx;
    private int dy;
    private int gone = 0;
    private int left = 0;
    private int rest = 0;
    private boolean endless = false;
    private boolean down = false;

    Pan(int width, int height, Output output) {
        this.width = width;
        this.height = height;
        this.output = output;
    }

    boolean busy() {
        return this.down || this.left > 0 || this.endless;
    }

    /** The view moves towards dx, dy (-1, 0 or 1): one step, or until stop(). */
    void start(int x, int y, int dx, int dy, boolean endless) {
        if (this.down && (dx != this.dx || dy != this.dy)) {
            lift();
        }
        this.ax = Math.max(TRAVEL + 20, Math.min(this.width - TRAVEL - 21, x));
        this.ay = Math.max(TRAVEL + 20, Math.min(this.height - TRAVEL - 21, y));
        this.dx = dx;
        this.dy = dy;
        this.endless = endless;
        this.left = endless ? STEP_TICKS : Math.min(this.left + STEP_TICKS, 3 * STEP_TICKS);
    }

    void stop() {
        this.endless = false;
    }

    void tick() {
        if (this.rest > 0) {
            this.rest--;
            send(1);
            if (this.rest == 0) {
                lift();
            }
            return;
        }
        if (this.left == 0 && !this.endless) {
            if (this.down) {
                this.rest = REST_TICKS;
            }
            return;
        }
        if (!this.down) {
            this.down = true;
            this.gone = 0;
            send(1);
            // Moves at once: a touch that lifts where it went down would be a click
        }
        this.gone += PER_TICK;
        if (this.left > 0) {
            this.left--;
        }
        send(1);
        if (this.gone >= TRAVEL) {
            this.rest = REST_TICKS;
        }
    }

    void lift() {
        this.rest = 0;
        if (this.down) {
            send(0);
            this.down = false;
        }
        this.gone = 0;
    }

    void cancel() {
        this.left = 0;
        this.endless = false;
        lift();
    }

    private void send(int fingers) {
        this.output.touch(fingers, this.ax - this.dx * this.gone, this.ay - this.dy * this.gone);
    }
}
