/*
 * After MIB2-Patcher's DSICarplayLoggingDecorator, Copyright (c) 2026 TfourJ, GPL-3.0-or-later. See LICENSE.
 */
package de.audi.app.terminalmode.logging;

import de.audi.atip.log.LogChannel;
import local.aacursor.Log;
import local.aacursor.SignalLog;
import local.aacursor.TouchCursor;
import org.dsi.ifc.androidauto2.DSIAndroidAuto2;
import org.dsi.ifc.androidauto2.ServiceConfiguration;
import org.dsi.ifc.androidauto2.TouchEvent;

/**
 * Replaces the firmware class of this name (P3634), which only logs each call
 * and passes it on. This one passes each call on, and also declares a
 * touchscreen, sends the cursor's touches and gives the cursor the knob.
 */
public class DSIAndroidAuto2LoggingDecorator extends DSIBaseLoggingDecorator implements DSIAndroidAuto2 {
    private static final int TOUCHSCREEN = 1;
    private static final int DOWN = 0;
    private static final int UP = 1;
    private static final int MOVE = 2;
    private static final int DPAD_CENTER = 23;
    private static final int PRESSED = 0;

    private final DSIAndroidAuto2 wrappee;
    private final TouchCursor.Sink sink;

    public DSIAndroidAuto2LoggingDecorator(final DSIAndroidAuto2 target, LogChannel log, int level) {
        super(target, log, level, "DSIAndroidAuto");
        this.wrappee = target;
        SignalLog.start();
        this.sink = new TouchCursor.Sink() {
            private boolean down = false;

            public void fingers(int count, int x0, int x1, int y, int action, int index) {
                TouchEvent[] events = new TouchEvent[count];
                events[0] = new TouchEvent(x0, y, 0);
                if (count > 1) {
                    events[1] = new TouchEvent(x1, y, 1);
                }
                target.postTouchEvent(TOUCHSCREEN, events, action, index);
            }

            public void touch(int fingers, int x, int y) {
                int action;
                if (fingers > 0) {
                    action = this.down ? MOVE : DOWN;
                } else if (this.down) {
                    action = UP;
                } else {
                    return;
                }
                this.down = fingers > 0;
                // As the firmware's own touchscreen path: one pointer, also on release
                target.postTouchEvent(TOUCHSCREEN,
                        new TouchEvent[] {new TouchEvent(x, y, 0)}, action, 0);
            }
        };
    }

    public void startService(ServiceConfiguration config) {
        try {
            TouchCursor.setSink(this.sink);
            if (TouchCursor.sessionStarting(config.windowOffsetX, config.windowOffsetY,
                    config.windowResolutionX, config.windowResolutionY)) {
                config.touchscreenAvailable = true;
            }
            Log.log(config.toString());
        } catch (Throwable t) {
            Log.log("start failed, Android Auto starts as stock", t);
        }
        this.wrappee.startService(config);
    }

    public void postButtonEvent(int button, int state) {
        if (button == DPAD_CENTER && TouchCursor.knob(state == PRESSED)) {
            return;
        }
        TouchCursor.stockButton(button);
        this.wrappee.postButtonEvent(button, state);
    }

    public void postRotaryEvent(int ticks) {
        TouchCursor.knobTurned();
        this.wrappee.postRotaryEvent(ticks);
    }

    public void postTouchEvent(int source, TouchEvent[] events, int action, int index) {
        this.wrappee.postTouchEvent(source, events, action, index);
    }

    public void audioFocusNotification(int state, boolean unsolicited) {
        this.wrappee.audioFocusNotification(state, unsolicited);
    }

    public void videoFocusNotification(int state, boolean unsolicited) {
        this.wrappee.videoFocusNotification(state, unsolicited);
    }

    public void microphoneNotification(int state, boolean flag) {
        this.wrappee.microphoneNotification(state, flag);
    }

    public void navFocusNotification(int state, boolean unsolicited) {
        this.wrappee.navFocusNotification(state, unsolicited);
    }

    public void setNightMode(boolean night) {
        this.wrappee.setNightMode(night);
    }

    public void bluetoothPairingResponse(boolean paired) {
        this.wrappee.bluetoothPairingResponse(paired);
    }

    public void bluetoothAuthenticationData(String data) {
        this.wrappee.bluetoothAuthenticationData(data);
    }
}
