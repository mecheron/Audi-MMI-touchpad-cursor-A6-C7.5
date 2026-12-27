package local.aacursor;

import java.io.FileOutputStream;
import java.io.PrintStream;

/** Small logs in RAM: start-up and errors (at most 200 lines), and the latest gestures. Never throws. */
public final class Log {
    private static final String FILE = System.getProperty("aacursor.log", "/tmp/clustermap-aacursor.log");
    private static int lines = 0;

    // v0.4: what each touch became, in two files that take turns, so the newest are always there
    private static final int TURN = 250;
    private static int gestures = 0;

    private Log() { }

    public static synchronized void gesture(String text) {
        PrintStream out = null;
        try {
            int turn = (gestures / TURN) % 2 + 1;
            boolean append = gestures % TURN != 0;
            gestures++;
            out = new PrintStream(new FileOutputStream(FILE.concat(turn == 1 ? ".gesti1" : ".gesti2"), append));
            StringBuffer b = new StringBuffer();
            b.append(System.currentTimeMillis()).append(' ').append(text);
            out.println(b.toString());
        } catch (Throwable ignored) {
        } finally {
            if (out != null) out.close();
        }
    }

    public static void log(String text) { log(text, null); }

    public static synchronized void log(String text, Throwable t) {
        if (lines >= 200) return;
        lines++;
        PrintStream out = null;
        try {
            out = new PrintStream(new FileOutputStream(FILE, lines > 1));
            StringBuffer b = new StringBuffer();
            b.append(System.currentTimeMillis()).append(' ').append(text);
            out.println(b.toString());
            if (t != null) t.printStackTrace(out);
        } catch (Throwable ignored) {
        } finally {
            if (out != null) out.close();
        }
    }
}
