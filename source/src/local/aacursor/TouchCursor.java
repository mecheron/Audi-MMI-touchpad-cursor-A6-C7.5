/*
 * Cursor behaviour after CursorPad.java of mib2q-carplay-rgi
 * (https://github.com/luka-dev/mib2q-carplay-rgi), touchpad handling after
 * the v1 TOUCHCURSOR patch.
 *
 * Copyright (c) 2026 LuKa (@LuKa_dev)
 * Copyright (c) 2026 TfourJ
 * Modified 2026-12-22 and 2026-12-23 for Android Auto on MHI2_ER_AU57x_P3634.
 *
 * This program is free software: you can redistribute it and/or modify it
 * under the terms of the GNU General Public License as published by the Free
 * Software Foundation, either version 3 of the License, or (at your option)
 * any later version. See LICENSE.
 */
package local.aacursor;

import de.audi.atip.base.IFrameworkAccess;
import de.audi.atip.hmi.KbdService;
import de.audi.atip.hmi.event.ATIPEvent;
import de.audi.atip.hmi.event.JoystickEvent;
import de.audi.atip.hmi.event.KeyEvent;
import de.audi.atip.hmi.event.RunnableEvent;
import de.audi.atip.hmi.event.TimerSyncer;
import de.audi.atip.hmi.event.TouchEvent;
import de.audi.atip.timer.Timer;
import de.audi.atip.timer.TimerListener;

/**
 * The touchpad cursor on the Android Auto screen. New class, not part of lsd.jxe.
 *
 * The Android Auto DSI wrapper (DSIAndroidAuto2LoggingDecorator) tells it when a
 * session starts and gives it the touchscreen to send touches to, and
 * CarPlaySession tells it when the session ends. The menu's event filter hands
 * it every HMI event first. While the module is on, a session runs with the
 * touchscreen and the Android Auto screen shows:
 *
 * - The first touchpad press switches the keypanel to map panning, which
 *   reports finger moves (TOUCH_PAD_MOVED_REL) instead of focus keys.
 * - As in rgi, a deliberate slide wakes the hidden ring where it was (in the
 *   middle after 10 s without use), and later moves it. A tap shows it, or
 *   clicks under it with Tap to click on.
 * - Pressing the knob while the ring shows clicks under it, holding it
 *   drags. With the ring hidden, the knob works as stock. A knob press right
 *   after the ring woke, or a knob turn, hides it and goes to Android Auto as
 *   stock; finger moves in the next 250 ms don't wake it.
 * - The ring fades and hides after 8 s without use.
 * - v0.2: resting the finger for 0.4 s shows the ring pressed, and a slide
 *   then scrolls or drags what is under it, until the finger lifts.
 * - v0.3: a tap, then a second press that slides up or down, zooms the map
 *   with a simulated two finger pinch around the cursor.
 * - v0.5: the four keys around the knob move the ring while it shows, else
 *   the map. Both upper keys zoom in, both lower ones out, both right ones
 *   show or hide the ring.
 * - Touchpad keys and the joystick event of a press near the pad edge are
 *   swallowed, so Android Auto's focus doesn't move too.
 *
 * Everywhere else every event passes as stock. Events arrive on any thread:
 * whether one is swallowed is decided at once, the work runs on the HMI
 * thread as a posted event.
 */
public final class TouchCursor {

    /** Receives touches for Android Auto, set by DSIAndroidAuto2LoggingDecorator. */
    public interface Sink {
        void touch(int fingers, int x, int y);

        void fingers(int count, int x0, int x1, int y, int action, int index);
    }

    // Screen ID of the phone screen
    private static final int TERMINAL_MODE_SCREEN = 240000;
    // KbdService.RECOGNIZERMODE_MAP_PANNING, which sends finger moves
    private static final int MODE_MAP_PANNING = 6;
    private static final int TERMINAL = 0;

    // de.audi.atip.hmi.event.TouchEvent IDs
    private static final int TOUCH_PAD_PRESSED = 10904;
    private static final int TOUCH_PAD_RELEASED = 10905;
    private static final int TOUCH_PAD_TAPPED = 10906;
    private static final int TOUCH_PAD_DOUBLETAPPED = 10907;
    private static final int TOUCH_PAD_CHARS_RECOGNIZED = 10908;
    private static final int TOUCH_PAD_APPROACHED = 10909;
    private static final int TOUCH_PAD_ABANDONED = 10910;
    private static final int TOUCH_PAD_MOVED_REL = 10912;

    // KeyEvent key source of the touchpad and its encoder keys
    private static final int KBD_TOUCHPAD = 9;
    private static final int KEY_TP_ENCODER_X = 64;
    private static final int KEY_TP_ENCODER_Y = 65;
    // The joystick event of a press near the pad edge comes about 20 ms after the press
    private static final long JOYSTICK_AFTER_PRESS_MS = 150;

    // rgi: wake on a slide of about 1.85 mm, not on a touch
    private static final int WAKE_STEPS = 3;
    // The ring fades this long before it hides (Settings.hideMs); wake in the middle after 10 s without use
    private static final long FADE_MS = 700;
    private static final long RECENTER_IDLE_MS = 10000;
    // rgi: no wake right after the knob is used, no click right after a wake
    private static final long STOCK_INPUT_WAKE_GUARD_MS = 250;
    private static final long WAKE_CLICK_GUARD_MS = 200;
    private static final long TICK_MS = 100;
    // v0.2: the finger rests for Settings.holdMs, nearly still, then slides: scrolls or drags
    private static final int HOLD_STEPS = 2;
    // Lets go if the release never came
    private static final long GRAB_IDLE_MS = 3000;
    // A tap event right after a hold is not a click
    private static final long HOLD_ECHO_MS = 600;

    // v0.3: a tap no longer than Settings.tapMs, then a press as soon, and a slide up or down: zooms
    private static final int ZOOM_START_STEPS = 4;

    // Set by the proxy
    private static volatile Sink sink = null;
    private static volatile boolean session = false;
    private static volatile boolean touchscreen = false;
    private static volatile int windowX = 0;
    private static volatile int windowY = 0;
    private static volatile int windowWidth = 800;
    private static volatile int windowHeight = 480;

    // Read on any thread, written on the HMI thread unless noted
    private static volatile boolean visible = false;
    private static volatile long wakeTime = 0;
    // Written where the event arrives
    private static volatile long lastPress = 0;
    private static volatile boolean knobConsumed = false;
    private static volatile boolean modeLost = false;
    private static volatile boolean onPhoneScreen = false;

    // Only used on the HMI thread
    private static final Ring RING = new Ring();
    private static Gestures gestures = null;
    private static boolean modeSet = false;
    private static int wakeTravel = 0;
    // The finger is down since pressTime, and hasn't slid yet
    private static boolean resting = false;
    private static long pressTime = 0;
    private static int pressTravel = 0;
    // Held long enough: the next slide grabs. Then grabbed, until the release.
    private static boolean holding = false;
    private static boolean grabbed = false;
    private static long holdEnd = 0;
    // A quick tap ended then, and the next press came soon enough
    private static long quickTapEnd = 0;
    // For the gesture log
    private static long releaseTime = 0;
    private static long pressGap = 0;
    private static String became = null;
    private static int zoomSteps = 0;
    private static boolean zoomArmed = false;
    private static boolean zooming = false;
    private static int zoomX = 0;
    private static int zoomY = 0;
    private static Pinch pinch = null;
    private static long lastInput = 0;
    private static long guardUntil = 0;
    private static Timer tick = null;

    // v0.9: looks for the Android Auto screen without waiting for an input, and shows the ring when it opens
    private static final long WATCH_MS = 500;
    private static final long START_DELAY_MS = 1500;
    private static final long START_AWAY_MS = 3000;
    private static Timer watch = null;
    private static volatile long leftAt = 0;
    private static volatile long startAt = 0;
    // The ring shows by itself and nobody has used it yet: the knob still belongs to Android Auto
    private static volatile boolean unused = false;
    private static boolean failureLogged = false;

    // v0.5: the keys around the knob: KeyEvent.KEY_SK_NW, SW, NE and SE
    private static final int KEY_FIRST = 9;
    private static final int[] CORNER_OF = {Corners.NW, Corners.SW, Corners.NE, Corners.SE};
    private static final long KEY_TICK_MS = 50;
    private static final int KEY_STEP = 12;
    // One press of a zoom pair: 5 x 8 pinch steps, about 1.5 times
    private static final int KEY_ZOOM_TICKS = 5;
    private static final int KEY_ZOOM_STEPS = 8;
    private static Corners corners = null;
    private static Pan pan = null;
    private static Timer keyTick = null;
    private static int ringKey = -1;
    private static int ringTicks = 0;
    private static int keyZoom = 0;
    private static int zoomTicks = 0;
    private static boolean zoomHeld = false;

    private TouchCursor() {
    }

    // ---- From DSIAndroidAuto2LoggingDecorator and CarPlaySession

    public static void setSink(Sink newSink) {
        sink = newSink;
    }

    /**
     * A Android Auto session starts in this window. Returns true if Android Auto must
     * get a touchscreen for the cursor's touches. Never throws.
     */
    public static boolean sessionStarting(int x, int y, int width, int height) {
        try {
            windowX = x;
            windowY = y;
            if (width > 0 && height > 0) {
                windowWidth = width;
                windowHeight = height;
            }
            touchscreen = EventFilter.install();
            session = true;
            Settings.reload();
            post(new Runnable() {
                public void run() {
                    // A new session starts in the terminal mode app's keypanel mode, and maybe another window
                    modeSet = false;
                    gestures = null;
                    pinch = null;
                    pan = null;
                    restartWatch();
                }
            });
            return touchscreen;
        } catch (Throwable t) {
            failed(t);
            return false;
        }
    }

    /** The Android Auto DSI service went away. Never throws. */
    public static void sessionEnded() {
        session = false;
        startAt = 0;
        post(new Runnable() {
            public void run() {
                stopKeys();
                hide();
                KeyTiming.set(false);
            }
        });
    }

    /**
     * The knob was pressed or released in Android Auto. Returns true if the cursor
     * took it and Android Auto must not get it as a select. Never throws.
     */
    public static boolean knob(boolean pressed) {
        try {
            if (!pressed) {
                if (!knobConsumed) {
                    return false;
                }
                knobConsumed = false;
                post(new Runnable() {
                    public void run() {
                        if (gestures != null) {
                            gestures.knobUp();
                        }
                        lastInput = now();
                        draw();
                    }
                });
                return true;
            }
            knobConsumed = false;
            startAt = 0;
            final long now = now();
            if (isActive() && visible && unused) {
                post(new Runnable() {
                    public void run() {
                        hide();
                        guard(now);
                    }
                });
                return false;
            }
            if (!isActive() || !visible) {
                post(new Runnable() {
                    public void run() {
                        stopKeys();
                        guard(now);
                    }
                });
                return false;
            }
            if (now - wakeTime < WAKE_CLICK_GUARD_MS) {
                // The ring only just woke from brushing the pad on the way to the knob
                post(new Runnable() {
                    public void run() {
                        hide();
                        guard(now);
                    }
                });
                return false;
            }
            knobConsumed = true;
            post(new Runnable() {
                public void run() {
                    if (visible && gestures != null) {
                        endZoom(now());
                        stopKeys();
                        gestures.knobDown();
                        lastInput = now();
                        draw();
                    }
                }
            });
            return true;
        } catch (Throwable t) {
            failed(t);
            return false;
        }
    }

    private static int stockButtons = 0;

    /** Notes the first buttons that still reach Android Auto as stock, to see if a key slips by. */
    public static void stockButton(int button) {
        if (stockButtons < 20) {
            stockButtons++;
            Log.gesture("pulsante di serie ".concat(String.valueOf(button)));
        }
    }

    /** The knob was turned in Android Auto: the ring hides, as in rgi. Never throws. */
    public static void knobTurned() {
        startAt = 0;
        if (!visible) {
            return;
        }
        final long now = now();
        post(new Runnable() {
            public void run() {
                hide();
                guard(now);
            }
        });
    }

    /** The Android Auto screen opened or closed: seen at an input or by the watch, whichever is first. */
    private static synchronized void screen(boolean showing) {
        if (showing == onPhoneScreen) {
            return;
        }
        onPhoneScreen = showing;
        long now = now();
        if (showing) {
            Settings.reload();
            startAt = leftAt == 0 || now - leftAt >= START_AWAY_MS ? now + START_DELAY_MS : 0;
        } else {
            leftAt = now;
            startAt = 0;
        }
        post(new Runnable() {
            public void run() {
                // Other screens set their own keypanel modes
                modeSet = false;
                stopKeys();
                hide();
                KeyTiming.set(onPhoneScreen && Settings.keys > 0);
            }
        });
    }

    // On the HMI thread, twice a second while a session runs
    private static void onWatch() {
        if (!isActive()) {
            return;
        }
        screen(currentScreen() == TERMINAL_MODE_SCREEN);
        if (startAt > 0 && now() >= startAt) {
            startAt = 0;
            if (onPhoneScreen && !visible && Settings.start == 1) {
                gestures().recenter();
                wake(now());
                unused = true;
            }
        }
        restartWatch();
    }

    private static void restartWatch() {
        if (watch == null) {
            watch = new Timer("TouchCursorWatch", WATCH_MS, true, new TimerSyncer(new TimerListener() {
                public void fireTimer(Timer timer) {
                    try {
                        onWatch();
                    } catch (Throwable t) {
                        failed(t);
                    }
                }

                public void cancelTimer(Timer timer) {
                }
            }));
        }
        watch.restart();
    }

    // ---- From the menu's event filter

    /** Returns true if the event must not be dispatched. Never throws. */
    public static boolean intercept(ATIPEvent event) {
        try {
            if (!(event instanceof TouchEvent) && !(event instanceof KeyEvent)) {
                return false;
            }
            boolean showing = isActive() && currentScreen() == TERMINAL_MODE_SCREEN;
            screen(showing);
            if (!showing) {
                return false;
            }
            if (event instanceof TouchEvent) {
                return touch((TouchEvent) event);
            }
            return key((KeyEvent) event);
        } catch (Throwable t) {
            failed(t);
            return false;
        }
    }

    private static boolean touch(TouchEvent event) {
        final int id = event.getID();
        trace(id, event.getX(), event.getY());
        if (id == TOUCH_PAD_CHARS_RECOGNIZED || id == TOUCH_PAD_APPROACHED || id == TOUCH_PAD_ABANDONED) {
            return false;
        }
        if (id == TOUCH_PAD_PRESSED) {
            lastPress = now();
        }
        final int x = event.getX();
        final int y = event.getY();
        post(new Runnable() {
            public void run() {
                onTouch(id, x, y);
            }
        });
        return true;
    }

    private static boolean key(KeyEvent event) {
        int code = event.getKeyCode();
        if (code >= KEY_FIRST && code < KEY_FIRST + CORNER_OF.length && event.getKeySource() != KBD_TOUCHPAD) {
            // The setting is read from the card a moment after the screen opens
            KeyTiming.set(Settings.keys > 0);
            if (Settings.keys == 0) {
                return false;
            }
            final int corner = CORNER_OF[code - KEY_FIRST];
            final int id = event.getID();
            if (id == KeyEvent.KEY_PRESSED || id == KeyEvent.KEY_RELEASED) {
                post(new Runnable() {
                    public void run() {
                        onCorner(corner, id == KeyEvent.KEY_PRESSED);
                    }
                });
            }
            return true;
        }
        boolean encoder = code == KEY_TP_ENCODER_X || code == KEY_TP_ENCODER_Y;
        if (encoder) {
            // Only the terminal mode app's modes send these: switch again on the next press
            modeLost = true;
        }
        long sincePress = now() - lastPress;
        boolean pressJoystick = event instanceof JoystickEvent && sincePress >= 0
                && sincePress < JOYSTICK_AFTER_PRESS_MS;
        return event.getKeySource() == KBD_TOUCHPAD || encoder || pressJoystick;
    }

    // ---- On the HMI thread

    private static void onTouch(int id, int x, int y) {
        long now = now();
        unused = false;
        Gestures cursor = gestures();
        if (id == TOUCH_PAD_PRESSED) {
            applyMode();
            stopKeys();
            wakeTravel = 0;
            endHold(now);
            endZoom(now);
            zoomArmed = visible && !cursor.knobHeld() && quickTapEnd > 0 && now - quickTapEnd <= Settings.tapMs;
            quickTapEnd = 0;
            zoomX = 0;
            zoomY = 0;
            resting = visible && now >= guardUntil && !zoomArmed;
            pressTime = now;
            pressTravel = 0;
            pressGap = releaseTime > 0 ? now - releaseTime : -1;
            became = visible ? null : "anello nascosto";
            zoomSteps = 0;
            if (visible) {
                lastInput = now;
            }
        } else if (id == TOUCH_PAD_RELEASED) {
            if (visible && !holding && !zoomArmed && now - pressTime <= Settings.tapMs && pressTravel <= HOLD_STEPS) {
                quickTapEnd = now;
            }
            logTouch(now);
            releaseTime = now;
            resting = false;
            endHold(now);
            endZoom(now);
        } else if (id == TOUCH_PAD_MOVED_REL) {
            // The pad counts the other way round than the screen on both axes
            int dx = -signed(x);
            int dy = -signed(y);
            pressTravel += Math.abs(dx) + Math.abs(dy);
            if (now < guardUntil) {
                return;
            }
            if (!visible) {
                wakeTravel += Math.abs(dx) + Math.abs(dy);
                if (wakeTravel >= WAKE_STEPS) {
                    wake(now);
                }
                return;
            }
            lastInput = now;
            if (zoomArmed && !zooming && !cursor.knobHeld()) {
                zoomX += dx;
                zoomY += dy;
                if (Math.abs(zoomX) + Math.abs(zoomY) < ZOOM_START_STEPS) {
                    return;
                }
                if (Math.abs(zoomY) > Math.abs(zoomX)) {
                    zooming = true;
                    became = "zoom";
                    pinch().start(cursor.x(), cursor.y());
                    draw();
                } else {
                    // Sideways: the finger only moves the cursor on
                    zoomArmed = false;
                    became = "secondo tocco, ma di lato: sposta";
                }
            }
            if (zooming) {
                pinch().move(-dy);
                zoomSteps -= dy;
                restartTick();
                return;
            }
            if (holding && !grabbed && !cursor.knobHeld()) {
                grabbed = true;
                became = "scorrimento";
                cursor.grab();
            } else if (resting && pressTravel > HOLD_STEPS) {
                resting = false;
            }
            cursor.setSpeed(Settings.speed / 100.0);
            cursor.setAcross(Settings.across / 100.0);
            if (cursor.move(dx, dy)) {
                draw();
            }
            restartTick();
        } else if (id == TOUCH_PAD_TAPPED || id == TOUCH_PAD_DOUBLETAPPED) {
            if (holdEnd > 0 && now - holdEnd < HOLD_ECHO_MS) {
                Log.gesture("tocco ignorato, subito dopo zoom o scorrimento");
                return;
            }
            if (!visible) {
                wake(now);
            } else if (now - wakeTime >= WAKE_CLICK_GUARD_MS) {
                lastInput = now;
                cursor.click();
                Log.gesture(new StringBuffer("clic ").append(cursor.x()).append(',').append(cursor.y()).toString());
                restartTick();
            }
        }
    }

    /** One line per touch: how long, how far, how soon after the last, and what it became. */
    private static void logTouch(long now) {
        String what = became;
        if (what == null) {
            what = zoomArmed ? "secondo tocco, fermo" : holding ? "tenuto, poi fermo"
                    : quickTapEnd == now ? "tocco rapido"
                    : pressTravel <= HOLD_STEPS ? "tocco lento" : "sposta";
        }
        StringBuffer b = new StringBuffer("dito durata=");
        b.append(now - pressTime).append(" passi=").append(pressTravel).append(" pausa=").append(pressGap);
        b.append(" -> ").append(what);
        if (zoomSteps != 0) {
            b.append(' ').append(zoomSteps);
        }
        Log.gesture(b.toString());
    }

    /** Called every tick while the ring shows: has the finger rested long enough? */
    private static void checkHold(long now) {
        if (resting && !holding && !gestures().knobHeld() && now - pressTime >= Settings.holdMs) {
            resting = false;
            holding = true;
            lastInput = now;
            draw();
        } else if (grabbed && now - lastInput >= GRAB_IDLE_MS) {
            endHold(now);
        } else if (zooming && now - lastInput >= GRAB_IDLE_MS) {
            endZoom(now);
        }
    }

    private static void endZoom(long now) {
        zoomArmed = false;
        if (!zooming) {
            return;
        }
        zooming = false;
        holdEnd = now;
        pinch().lift();
        lastInput = now;
        draw();
    }

    private static Pinch pinch() {
        if (pinch == null) {
            pinch = new Pinch(windowWidth, new Pinch.Output() {
                public void fingers(int count, int x0, int x1, int y, int action, int index) {
                    Sink target = sink;
                    if (target != null) {
                        target.fingers(count, windowX + x0, windowX + x1, windowY + y, action, index);
                    }
                }
            });
        }
        return pinch;
    }

    private static void endHold(long now) {
        if (!holding) {
            return;
        }
        holding = false;
        holdEnd = now;
        if (grabbed) {
            grabbed = false;
            gestures().letGo();
        }
        lastInput = now;
        draw();
    }

    private static void wake(long now) {
        stopMap();
        if (lastInput > 0 && now - lastInput >= RECENTER_IDLE_MS) {
            gestures().recenter();
        }
        visible = true;
        unused = false;
        wakeTime = now;
        lastInput = now;
        draw();
        restartTick();
    }

    private static void hide() {
        visible = false;
        unused = false;
        stopMap();
        resting = false;
        holding = false;
        grabbed = false;
        quickTapEnd = 0;
        zoomArmed = false;
        zooming = false;
        if (pinch != null) {
            pinch.lift();
        }
        if (gestures != null) {
            // Lets go of a held knob drag
            gestures.cancel();
        }
        RING.hide();
    }

    // No wake from finger moves for a moment after the knob was used
    private static void guard(long now) {
        guardUntil = now + STOCK_INPUT_WAKE_GUARD_MS;
        wakeTravel = 0;
    }

    private static void draw() {
        if (!visible) {
            return;
        }
        Gestures cursor = gestures();
        long idle = now() - lastInput;
        int alpha = 255;
        if (!cursor.knobHeld() && idle > Settings.hideMs - FADE_MS) {
            alpha = (int) (255 * Math.max(0, Settings.hideMs - idle) / FADE_MS);
        }
        RING.show(windowX + cursor.x(), windowY + cursor.y(), cursor.knobHeld() || holding || zooming || keyZoom != 0, alpha);
    }

    // Fades and hides the ring while the touchpad isn't used
    private static void onTick() {
        if (!visible) {
            return;
        }
        checkHold(now());
        if (gestures().knobHeld()) {
            restartTick();
            return;
        }
        long idle = now() - lastInput;
        if (idle >= Settings.hideMs) {
            hide();
            return;
        }
        if (idle > Settings.hideMs - FADE_MS) {
            draw();
        }
        restartTick();
    }

    private static void restartTick() {
        if (tick == null) {
            tick = new Timer("TouchCursorTick", TICK_MS, true, new TimerSyncer(new TimerListener() {
                public void fireTimer(Timer timer) {
                    try {
                        onTick();
                    } catch (Throwable t) {
                        failed(t);
                    }
                }

                public void cancelTimer(Timer timer) {
                }
            }));
        }
        tick.restart();
    }

    /** Switches the keypanel to map panning, once per visit or after the terminal mode app reset it. */
    private static void applyMode() {
        if (modeSet && !modeLost) {
            return;
        }
        modeSet = true;
        modeLost = false;
        IFrameworkAccess framework = Env.framework();
        if (framework == null) {
            return;
        }
        KbdService kbd = framework.getHMITerminalRegistry().getTerminal(TERMINAL).getKbdService();
        // Null settings: KbdHandler uses the defaults of the mode, as for the map screen
        if (!kbd.setRecognizerMode(MODE_MAP_PANNING, null)) {
            Log.log("touchpad: keypanel did not take map panning mode");
        }
    }

    private static Gestures gestures() {
        if (gestures == null) {
            gestures = new Gestures(windowWidth, windowHeight, new Gestures.Output() {
                public void touch(int fingers, int x, int y) {
                    Sink target = sink;
                    if (target != null) {
                        target.touch(fingers, windowX + x, windowY + y);
                    }
                }
            });
        }
        return gestures;
    }

    // ---- v0.5: the keys around the knob

    /** A key was pressed or released on the Android Auto screen. */
    private static void onCorner(int key, boolean pressed) {
        long now = now();
        unused = false;
        if (pressed && (zooming || grabbed || gestures().knobHeld())) {
            // The finger or the knob is at work
            return;
        }
        if (pressed) {
            corners().press(key, now);
        } else {
            corners().release(key, now);
        }
        restartKeyTick();
    }

    private static Corners corners() {
        if (corners == null) {
            corners = new Corners(new Corners.Output() {
                public void step(int key) {
                    move(key, false);
                }

                public void hold(int key) {
                    move(key, true);
                }

                public void pair(int pair) {
                    onPair(pair);
                }

                public void end() {
                    ringKey = -1;
                    zoomHeld = false;
                    if (pan != null) {
                        pan.stop();
                    }
                }
            });
        }
        return corners;
    }

    /** One step, or on until the key is up: the ring if it shows, else the map. */
    private static void move(int key, boolean on) {
        int dx = keyX(key);
        int dy = keyY(key);
        if (keyZoom != 0) {
            return;
        }
        logKey(visible ? "anello" : "mappa", key, on);
        if (visible) {
            if (on) {
                ringKey = key;
                ringTicks = 0;
            }
            nudge(dx * KEY_STEP, dy * KEY_STEP);
            return;
        }
        if (pan == null) {
            pan = new Pan(windowWidth, windowHeight, new Pan.Output() {
                public void touch(int fingers, int x, int y) {
                    Sink target = sink;
                    if (target != null) {
                        target.touch(fingers, windowX + x, windowY + y);
                    }
                }
            });
        }
        pan.start(gestures().x(), gestures().y(), dx, dy, on);
    }

    private static void nudge(int px, int py) {
        lastInput = now();
        gestures().nudge(px, py);
        draw();
        restartTick();
    }

    private static void onPair(int pair) {
        logKey(pair == Corners.PAIR_TOP ? "zoom +" : pair == Corners.PAIR_BOTTOM ? "zoom -" : "mostra o nascondi anello", -1, false);
        if (pair == Corners.PAIR_RIGHT) {
            if (visible) {
                hide();
            } else {
                wake(now());
            }
            return;
        }
        if (pan != null) {
            pan.cancel();
        }
        int way = pair == Corners.PAIR_TOP ? 1 : -1;
        if (keyZoom != way) {
            pinch().lift();
            pinch().start(gestures().x(), gestures().y());
            keyZoom = way;
            zoomTicks = 0;
        }
        zoomTicks = Math.min(zoomTicks + KEY_ZOOM_TICKS, 3 * KEY_ZOOM_TICKS);
        zoomHeld = true;
        if (visible) {
            lastInput = now();
            restartTick();
        }
    }

    /** About every 50 ms while a key is down or its move isn't finished. */
    private static void onKeyTick() {
        corners().tick(now());
        if (ringKey >= 0) {
            if (visible) {
                ringTicks++;
                int px = Math.max(2, (ringTicks > 12 ? 16 : 8) * Settings.speed / 115);
                nudge(keyX(ringKey) * px, keyY(ringKey) * px);
            } else {
                ringKey = -1;
            }
        }
        if (keyZoom != 0) {
            if (zoomTicks > 0 || zoomHeld) {
                pinch().move(keyZoom * KEY_ZOOM_STEPS);
                if (zoomTicks > 0) {
                    zoomTicks--;
                }
                if (visible) {
                    lastInput = now();
                }
            } else {
                pinch().lift();
                keyZoom = 0;
            }
        } else if (pan != null && pan.busy()) {
            pan.tick();
        }
        restartKeyTick();
    }

    /** Lifts every simulated finger of the keys and forgets what is down. */
    private static void stopKeys() {
        if (corners != null) {
            corners.cancel();
        }
        stopMap();
    }

    /** Lifts the keys' fingers, but keeps what is down: a pair may show or hide the ring. */
    private static void stopMap() {
        ringKey = -1;
        zoomHeld = false;
        zoomTicks = 0;
        if (keyZoom != 0) {
            keyZoom = 0;
            pinch().lift();
        }
        if (pan != null) {
            pan.cancel();
        }
    }

    private static void restartKeyTick() {
        boolean busy = corners != null && corners.busy() || ringKey >= 0 || keyZoom != 0 || pan != null && pan.busy();
        if (!busy) {
            return;
        }
        if (keyTick == null) {
            keyTick = new Timer("TouchCursorKeys", KEY_TICK_MS, true, new TimerSyncer(new TimerListener() {
                public void fireTimer(Timer timer) {
                    try {
                        onKeyTick();
                    } catch (Throwable t) {
                        failed(t);
                    }
                }

                public void cancelTimer(Timer timer) {
                }
            }));
        }
        keyTick.restart();
    }

    // Directions by key (NW, NE, SW, SE). Stock's: left, right, up, down.
    private static int keyX(int key) {
        return key == Corners.NE ? 1 : key == (Settings.keys == 2 ? Corners.SE : Corners.NW) ? -1 : 0;
    }

    private static int keyY(int key) {
        if (Settings.keys == 2) {
            return key == Corners.NW ? -1 : key == Corners.SW ? 1 : 0;
        }
        return key == Corners.SW ? -1 : key == Corners.SE ? 1 : 0;
    }

    private static void logKey(String what, int key, boolean on) {
        StringBuffer b = new StringBuffer("tasti ");
        b.append(what);
        if (key >= 0) {
            b.append(keyX(key) < 0 ? " sinistra" : keyX(key) > 0 ? " destra" : keyY(key) < 0 ? " su" : " giu");
        }
        Log.gesture(b.append(on ? ", tenuto" : "").toString());
    }

    // ---- Helpers

    private static final int[] TRACED = new int[16];

    /** Logs the first 6 events of each touchpad kind, to see what this pad sends. */
    private static void trace(int id, int x, int y) {
        int k = id - 10900;
        if (k < 0 || k >= TRACED.length || TRACED[k] >= 6) {
            return;
        }
        TRACED[k]++;
        StringBuffer b = new StringBuffer("pad ");
        b.append(id).append(" x=").append(x).append(" y=").append(y);
        Log.log(b.toString());
    }

    private static boolean isActive() {
        return session && touchscreen;
    }

    private static int currentScreen() {
        IFrameworkAccess framework = Env.framework();
        return framework == null ? -1 : framework.getHMIService().getCurrentScreenID();
    }

    /** A MOVED_REL value is a signed byte (255 is -1). */
    private static int signed(int value) {
        return value > 127 ? value - 256 : value;
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    /** Runs work on the HMI thread, after the events already queued. */
    private static void post(final Runnable work) {
        IFrameworkAccess framework = Env.framework();
        if (framework == null) {
            return;
        }
        framework.getHMIService().getEventDispatcher().postEvent(new RunnableEvent(new Runnable() {
            public void run() {
                try {
                    work.run();
                } catch (Throwable t) {
                    failed(t);
                }
            }
        }));
    }

    static void failed(Throwable t) {
        if (!failureLogged) {
            failureLogged = true;
            Log.log("touchpad cursor failed", t);
        }
    }
}
