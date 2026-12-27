/*
 * Copyright (c) 2026 Riccardo (mecheron). GPL-3.0-or-later, see LICENSE.
 */
package local.aacursor;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Properties;

/**
 * v0.4: the values the green menu changes. They live on the card, in
 * AACursor/impostazioni.txt, and are read again each time the Android Auto
 * screen opens. A missing file or a value out of range means the default.
 */
final class Settings {
    private static final String FILE =
            System.getProperty("aacursor.settings", "/mnt/persist/aacursor/impostazioni.txt");

    static volatile int speed = 115;
    // v0.5: sideways, in percent of the vertical speed
    static volatile int across = 150;
    static volatile int holdMs = 400;
    static volatile int tapMs = 250;
    static volatile int zoom = 100;
    static volatile int hideMs = 8000;
    // v0.5: the keys around the knob: 0 as stock, 1 stock's directions, 2 up and down on the left
    static volatile int keys = 1;
    // v0.9: 1 shows the ring when Android Auto opens
    static volatile int start = 1;
    private static String last = "";

    private Settings() {
    }

    /** Reads the file on its own thread, so slow memory never holds up the interface. */
    static void reload() {
        Thread t = new Thread("AACursorSettings") {
            public void run() {
                read();
                confirm();
            }
        };
        t.setDaemon(true);
        t.start();
    }

    /**
     * v0.7: Android Auto is on screen, so this start went well: takes away the
     * boot guard's marks (see avvio.sh), also if its own check could not.
     */
    private static void confirm() {
        try {
            File dir = new File(FILE).getParentFile();
            for (int i = 1; i <= 3; i++) {
                File mark = new File(dir, i == 1 ? "prova1" : i == 2 ? "prova2" : "prova3");
                if (mark.exists()) {
                    mark.delete();
                }
            }
        } catch (Throwable t) {
            // The start-up script does the same
        }
    }

    private static synchronized void read() {
        Properties p = new Properties();
        InputStream in = null;
        try {
            in = new FileInputStream(FILE);
            p.load(in);
        } catch (Throwable t) {
            // No file yet: the defaults
            p = new Properties();
        } finally {
            try {
                if (in != null) {
                    in.close();
                }
            } catch (Throwable t) {
                // Nothing to do
            }
        }
        speed = value(p, "velocita", 115, 40, 300);
        across = value(p, "orizzontale", 150, 50, 300);
        holdMs = value(p, "attesa", 400, 200, 1000);
        tapMs = value(p, "doppiotocco", 250, 150, 700);
        zoom = value(p, "zoom", 100, 25, 400);
        hideMs = value(p, "anello", 8000, 2000, 30000);
        keys = value(p, "tasti", 1, 0, 2);
        start = value(p, "inizio", 1, 0, 1);
        StringBuffer b = new StringBuffer("impostazioni velocita=");
        b.append(speed).append(" attesa=").append(holdMs).append(" doppiotocco=").append(tapMs);
        b.append(" zoom=").append(zoom).append(" anello=").append(hideMs).append(" tasti=").append(keys).append(" orizzontale=").append(across).append(" inizio=").append(start);
        String now = b.toString();
        if (!now.equals(last)) {
            last = now;
            Log.gesture(now);
        }
    }

    private static int value(Properties p, String key, int normal, int min, int max) {
        try {
            String s = p.getProperty(key);
            if (s != null) {
                int v = Integer.parseInt(s.trim());
                if (v >= min && v <= max) {
                    return v;
                }
            }
        } catch (Throwable t) {
            // Not a number: the default
        }
        return normal;
    }
}
