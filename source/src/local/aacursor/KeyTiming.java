/*
 * Copyright (c) 2026 Riccardo (mecheron). GPL-3.0-or-later, see LICENSE.
 */
package local.aacursor;

import de.audi.atip.base.FwServices;
import de.audi.atip.timer.Timer;
import de.audi.tghu.fwkbd.KbdListener;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * v0.5: the HMI holds back the lower left key (and BACK) for 500 ms, to see if a
 * second key makes one of its hidden pairs. On the Android Auto screen that
 * wait is 20 ms, so the key answers like the others; everywhere else it is stock's.
 */
final class KeyTiming {
    private static final long QUICK_MS = 20;

    private static Timer timer = null;
    private static long stock = 0;
    private static boolean quick = false;
    private static boolean failed = false;

    private KeyTiming() {
    }

    static synchronized boolean isQuick() {
        return quick;
    }

    static synchronized void set(boolean on) {
        if (failed || on == quick) {
            return;
        }
        try {
            if (timer == null) {
                timer = find(Env.framework());
                stock = timer.getDelay();
            }
            timer.setDelay(on ? QUICK_MS : stock);
            quick = on;
            Log.gesture(on ? "attesa tasto in basso a sinistra: 20 ms" : "attesa tasto in basso a sinistra: di serie");
        } catch (Throwable t) {
            // Then the keys work with the stock wait
            failed = true;
            Log.log("key timing stays as stock", t);
        }
    }

    static Timer find(Object framework) throws Exception {
        Method m = framework.getClass().getDeclaredMethod("getFwServices", new Class[0]);
        m.setAccessible(true);
        KbdListener listener = ((FwServices) m.invoke(framework, new Object[0])).getKbdListener();
        Object detector = get(listener, "comboKeyDetector");
        return (Timer) get(detector, "keydelayTimer");
    }

    private static Object get(Object from, String name) throws Exception {
        Field f = from.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(from);
    }
}
