/*
 * Copyright (c) 2026 Riccardo (mecheron). GPL-3.0-or-later, see LICENSE.
 */
package local.aacursor;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.Hashtable;
import java.util.Vector;

/**
 * v0.6: records the car's own data that the HMI receives, to find out what this
 * car really sends. Only listens: nothing goes to the car, nothing on screen
 * changes. Off until the green menu starts it (a file in /tmp, so a restart ends it).
 *
 * - A table of the drive (speed, engine, pedal, accelerations and the torque at
 *   each wheel): 5 rows a second, up to 20 while the torque split changes.
 * - A log of everything else that changes, and a summary with the rates.
 *
 * The listener is a java.lang.reflect.Proxy for each service's own listener
 * interface, next to the stock ones. Never recorded: VIN, keys, position.
 */
public final class SignalLog implements Runnable, InvocationHandler {
    private static final String DIR = System.getProperty("aacursor.tmp", "/tmp");
    private static final String FLAG = cat(DIR, "/aacursor-registra");
    private static final String LOG = cat(DIR, "/aacursor-dati.log");
    private static final String SUMMARY = cat(DIR, "/aacursor-dati-riassunto.txt");
    private static final String TABLE = cat(DIR, "/aacursor-guida.csv");
    private static final int TABLE_MAX = 2097152;
    private static final long ROW_MS = 200L;
    private static final long SPLIT_MS = 50L;
    private static final int LOG_MAX = 524288;
    private static final long MIN_GAP = 250L;
    private static final String[] SERVICES = {
        "org.dsi.ifc.carvehiclestates.DSICarVehicleStates",
        "org.dsi.ifc.carkombi.DSICarKombi",
        "org.dsi.ifc.generalvehiclestates.DSIGeneralVehicleStates",
        "org.dsi.ifc.cardrivingcharacteristics.DSICarDrivingCharacteristics"
    };
    private static final String[] NEVER = {"VIN", "KEY", "POSITION", "POS", "GPS", "COORD"};
    private static final Object LOCK = new Object();
    private static Thread worker;

    /* Per service: the object we subscribed on, to see when it is a new one. */
    private final Object[] subscribed = new Object[SERVICES.length];
    private final int[] tries = new int[SERVICES.length];
    private boolean listedServices;
    private final Object[] listeners = new Object[SERVICES.length];

    /* Per update kind ("Service.method"): count, first time, last time, last text. */
    private static final Hashtable KINDS = new Hashtable();
    private static final StringBuffer PENDING = new StringBuffer();
    private static long started;
    private static boolean full;
    private static volatile boolean enabled;

    private final String serviceShort;

    private SignalLog(String serviceShort) {
        this.serviceShort = serviceShort;
    }

    /** From the Android Auto DSI wrapper; only the first call counts. */
    public static void start() {
        try {
            synchronized (LOCK) {
                if (worker != null) {
                    return;
                }
                worker = new Thread(new SignalLog(null), "AACursorRecorder");
                worker.setDaemon(true);
                worker.setPriority(Thread.MIN_PRIORITY);
                worker.start();
            }
        } catch (Throwable t) {
            note(cat("start failed: ", t));
        }
    }

    public void run() {
        try {
            Thread.sleep(Long.parseLong(System.getProperty("aacursor.recorder.delay", "20000")));
        } catch (Throwable ignored) {
        }
        started = System.currentTimeMillis();
        long lastSummary = 0L;
        boolean told = false;
        while (true) {
            try {
                boolean on = new File(FLAG).exists();
                if (enabled && !on) {
                    stop();
                    told = false;
                }
                enabled = on;
                if (on && !told) {
                    told = true;
                    full = false;
                    started = System.currentTimeMillis();
                    synchronized (KINDS) {
                        KINDS.clear();
                    }
                    note("recorder on");
                }
                if (on) {
                    for (int i = 0; i < SERVICES.length; i++) {
                        subscribeOne(i);
                    }
                }
                flush();
                long now = System.currentTimeMillis();
                if (on && now - lastSummary >= 10000L) {
                    lastSummary = now;
                    summary();
                }
                Thread.sleep(on ? 1000L : 3000L);
            } catch (Throwable t) {
                note(cat("round failed: ", t));
                try {
                    Thread.sleep(10000L);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /* Stopped from the menu: writes what is left and lets go of every service. */
    private void stop() throws Exception {
        note("recorder off");
        flush();
        summary();
        Class base = Class.forName("org.dsi.ifc.base.DSIBase");
        Class[] sig = new Class[] {Integer.TYPE, Class.forName("org.dsi.ifc.base.DSIListener")};
        for (int i = 0; i < SERVICES.length; i++) {
            if (subscribed[i] == null) {
                continue;
            }
            Field[] fields = Class.forName(SERVICES[i]).getFields();
            for (int f = 0; f < fields.length; f++) {
                if (usable(fields[f])) {
                    try {
                        base.getMethod("clearNotification", sig).invoke(subscribed[i],
                                new Object[] {new Integer(fields[f].getInt(null)), listeners[i]});
                    } catch (Throwable ignored) {
                    }
                }
            }
            subscribed[i] = null;
            listeners[i] = null;
        }
    }

    private static boolean usable(Field f) {
        return f.getName().startsWith("ATTR_") && f.getType() == Integer.TYPE
                && Modifier.isStatic(f.getModifiers()) && !never(f.getName());
    }

    /* A stock OSGi service by interface name, through the framework's own BundleContext. */
    private static Object bundleContext() throws Exception {
        Object fw = Class.forName("de.audi.tghu.navi.app.Navigation")
                .getMethod("getFramework", new Class[0]).invoke(null, new Object[0]);
        return fw == null ? null : Class.forName("de.audi.atip.base.IFrameworkAccess")
                .getMethod("getBundleCxt", new Class[0]).invoke(fw, new Object[0]);
    }

    private static Object service(String name) throws Exception {
        Object bc = bundleContext();
        Class bcc = Class.forName("org.osgi.framework.BundleContext");
        Object ref = bc == null ? null : bcc.getMethod("getServiceReference",
                new Class[] {Class.forName("java.lang.String")}).invoke(bc, new Object[] {name});
        return ref == null ? null : bcc.getMethod("getService",
                new Class[] {Class.forName("org.osgi.framework.ServiceReference")}).invoke(bc, new Object[] {ref});
    }

    /* Once, when a service is missing: the org.dsi.ifc names the registry does have. */
    private void listServices() {
        if (listedServices) {
            return;
        }
        listedServices = true;
        try {
            Object bc = bundleContext();
            if (bc == null) {
                note("registry: no BundleContext yet");
                listedServices = false;
                return;
            }
            Class bcc = Class.forName("org.osgi.framework.BundleContext");
            Class sr = Class.forName("org.osgi.framework.ServiceReference");
            Object[] refs = (Object[]) bcc.getMethod("getServiceReferences", new Class[] {
                Class.forName("java.lang.String"), Class.forName("java.lang.String")})
                .invoke(bc, new Object[] {null, null});
            StringBuffer b = new StringBuffer("registry names with org.dsi.ifc:");
            for (int i = 0; refs != null && i < refs.length; i++) {
                Object names = sr.getMethod("getProperty", new Class[] {Class.forName("java.lang.String")})
                        .invoke(refs[i], new Object[] {"objectClass"});
                if (names instanceof Object[]) {
                    Object[] n = (Object[]) names;
                    for (int j = 0; j < n.length; j++) {
                        String s = String.valueOf(n[j]);
                        if (s.startsWith("org.dsi.ifc.")) {
                            b.append(' ').append(s.substring("org.dsi.ifc.".length()));
                        }
                    }
                }
            }
            note(b.toString());
        } catch (Throwable t) {
            note(cat("registry list failed: ", t));
        }
    }

    private void subscribeOne(int i) throws Exception {
        String name = SERVICES[i];
        Object dsi = service(name);
        if (dsi == null) {
            if (++tries[i] == 3) {
                note(cat("no service yet: ", name));
                listServices();
            }
            return;
        }
        if (dsi == subscribed[i]) {
            return;
        }
        String shortName = name.substring(name.lastIndexOf('.') + 1);
        Class iface = Class.forName(name);
        Class listenerType = Class.forName(cat(name, "Listener"));
        Class base = Class.forName("org.dsi.ifc.base.DSIBase");
        Class dsiListener = Class.forName("org.dsi.ifc.base.DSIListener");
        Class[] sig = new Class[] {Integer.TYPE, dsiListener};
        Object proxy = Proxy.newProxyInstance(listenerType.getClassLoader(),
                new Class[] {listenerType}, new SignalLog(shortName));
        Field[] fields = iface.getFields();
        int ok = 0, skipped = 0, failed = 0;
        for (int f = 0; f < fields.length; f++) {
            String fn = fields[f].getName();
            if (!usable(fields[f])) {
                skipped++;
                continue;
            }
            Object[] args = new Object[] {new Integer(fields[f].getInt(null)), proxy};
            try {
                base.getMethod("setNotification", sig).invoke(dsi, args);
                ok++;
            } catch (Throwable t) {
                failed++;
                if (failed <= 3) {
                    note(cat(cat(cat(shortName, " "), fn), cat(" failed: ", t)));
                }
            }
        }
        subscribed[i] = dsi;
        listeners[i] = proxy;
        note(new StringBuffer(96).append("subscribed ").append(shortName).append(" on ")
                .append(dsi.getClass().getName()).append(": ").append(ok).append(" attributes, ")
                .append(skipped).append(" left out, ").append(failed).append(" failed").toString());
    }

    private static boolean never(String attr) {
        for (int i = 0; i < NEVER.length; i++) {
            if (attr.indexOf(NEVER[i]) >= 0) {
                return true;
            }
        }
        return false;
    }

    /* ---- the proxy's one method ---------------------------------------- */

    public Object invoke(Object proxy, Method m, Object[] args) {
        try {
            String name = m.getName();
            if (m.getDeclaringClass().getName().equals("java.lang.Object")) {
                if (name.equals("hashCode")) {
                    return new Integer(System.identityHashCode(proxy));
                }
                if (name.equals("equals")) {
                    return args != null && args.length == 1 && args[0] == proxy ? Boolean.TRUE : Boolean.FALSE;
                }
                return cat("SignalLog proxy for ", serviceShort);
            }
            String kind = cat(cat(serviceShort, "."), name);
            if (!enabled) {
                return null;
            }
            boolean fast = name.equals("updateDynamicVehicleInfoHighFrequent");
            if (args != null && args.length > 0 && args[0] != null) {
                if (fast) {
                    row(args[0]);
                } else if (name.equals("updateDynamicVehicleInfoMidFrequent")) {
                    mid = args[0];
                }
            }
            update(kind, format(args), fast);
        } catch (Throwable t) {
            // never let a callback fail the provider
        }
        return null;
    }

    private static void update(String kind, String text, boolean inTable) {
        long now = System.currentTimeMillis();
        boolean write = false;
        synchronized (KINDS) {
            long[] k = (long[]) KINDS.get(kind);
            String[] last = (String[]) KINDS.get(cat(kind, "#"));
            if (k == null) {
                k = new long[] {0L, now, 0L, 0L};
                KINDS.put(kind, k);
                last = new String[] {null};
                KINDS.put(cat(kind, "#"), last);
            }
            k[0]++;
            boolean changed = !text.equals(last[0]);
            last[0] = text;
            if (changed && !inTable && now - k[2] >= MIN_GAP) {
                k[2] = now;
                write = true;
            }
            k[3] = now;
        }
        if (write) {
            synchronized (PENDING) {
                if (PENDING.length() < 65536) {
                    PENDING.append(now).append(' ').append(kind).append(' ').append(text).append('\n');
                }
            }
        }
    }

    /* The call's arguments as text: numbers, booleans, strings as they are,
     * arrays element by element, data objects by their public fields. */
    private static String format(Object[] args) {
        StringBuffer b = new StringBuffer(64);
        for (int i = 0; args != null && i < args.length; i++) {
            b.append(i == 0 ? "" : " | ");
            show(b, args[i], 0);
        }
        return b.toString();
    }

    private static void show(StringBuffer b, Object o, int depth) {
        if (o == null) {
            b.append("null");
        } else if (o instanceof Number || o instanceof Boolean || o instanceof Character) {
            b.append(o);
        } else if (o instanceof String) {
            String s = (String) o;
            b.append('"').append(s.length() > 60 ? s.substring(0, 60) : s).append('"');
        } else if (o.getClass().isArray()) {
            int n = java.lang.reflect.Array.getLength(o);
            b.append('[');
            for (int i = 0; i < n && i < 24; i++) {
                b.append(i == 0 ? "" : ", ");
                show(b, java.lang.reflect.Array.get(o, i), depth + 1);
            }
            b.append(n > 24 ? ", ...]" : "]");
        } else if (depth >= 3) {
            b.append(o.getClass().getName());
        } else {
            Field[] f = o.getClass().getFields();
            b.append('{');
            int shown = 0;
            for (int i = 0; i < f.length; i++) {
                if (Modifier.isStatic(f[i].getModifiers())) {
                    continue;
                }
                try {
                    b.append(shown++ == 0 ? "" : " ").append(f[i].getName()).append('=');
                    show(b, f[i].get(o), depth + 1);
                } catch (Throwable t) {
                    b.append('?');
                }
            }
            b.append('}');
        }
    }

    /** asyncException of the listener interface is one of the proxied methods. */

    /* ---- the table of the drive ------------------------------------------- */

    private static final String[] FAST = {"vehicleSpeed", "realVehicleSpeed", "engineSpeed", "acceleratorPosition",
        "currentTorque", "currentOutputPower", "relChargingAirPressure", "absChargingAirPressure",
        "longitudinalAcceleration", "lateralAcceleration", "yawRate", "wheelAngle", "brakePressure", "powermeter",
        "torqueDistributionFrontLeft", "torqueDistributionFrontRight", "torqueDistributionRearLeft",
        "torqueDistributionRearRight"};
    private static final int SPLIT_FROM = 14;
    private static final String[] MID = {"currentGear", "automaticGearShiftTransMode", "coastingIsActive", "clutch",
        "acceleratorKickDown", "driverIsBraking", "aCCIsActive", "edsDisplay", "gearboxOilTemperature", "batteryVoltage"};
    private static final StringBuffer ROWS = new StringBuffer();
    private static volatile Object mid;
    private static long lastRow;
    private static String lastSplit = "";
    private static String lastValues = "";

    private static void row(Object fast) {
        long now = System.currentTimeMillis();
        StringBuffer split = new StringBuffer(24);
        for (int i = SPLIT_FROM; i < FAST.length; i++) {
            split.append(',').append(value(fast, FAST[i]));
        }
        String s = split.toString();
        synchronized (ROWS) {
            long gap = now - lastRow;
            if (gap < SPLIT_MS || gap < ROW_MS && s.equals(lastSplit)) {
                return;
            }
            StringBuffer b = new StringBuffer(160);
            for (int i = 0; i < SPLIT_FROM; i++) {
                b.append(',').append(value(fast, FAST[i]));
            }
            b.append(s);
            Object m = mid;
            for (int i = 0; i < MID.length; i++) {
                b.append(',').append(m == null ? "" : value(m, MID[i]));
            }
            String v = b.toString();
            // Standing still with nothing new: one row every 5 s is enough
            if (v.equals(lastValues) && gap < 5000L) {
                return;
            }
            lastRow = now;
            lastSplit = s;
            lastValues = v;
            if (ROWS.length() < 65536) {
                ROWS.append(now).append(v).append('\n');
            }
        }
    }

    private static String value(Object from, String field) {
        try {
            Object v = from.getClass().getField(field).get(from);
            if (v == null) {
                return "";
            }
            if (v instanceof Boolean) {
                return ((Boolean) v).booleanValue() ? "1" : "0";
            }
            if (v instanceof Number) {
                return v.toString();
            }
            // CarBCSpeed: its number
            StringBuffer b = new StringBuffer();
            Field[] f = v.getClass().getFields();
            for (int i = 0; i < f.length; i++) {
                if (f[i].getType() == Float.TYPE) {
                    b.append(f[i].get(v));
                }
            }
            return b.toString();
        } catch (Throwable t) {
            return "?";
        }
    }

    private static void flushTable() {
        String out;
        synchronized (ROWS) {
            if (ROWS.length() == 0) {
                return;
            }
            out = ROWS.toString();
            ROWS.setLength(0);
        }
        FileOutputStream f = null;
        try {
            long size = new File(TABLE).length();
            if (size >= TABLE_MAX) {
                return;
            }
            f = new FileOutputStream(TABLE, true);
            if (size == 0L) {
                StringBuffer h = new StringBuffer("ms");
                for (int i = 0; i < FAST.length; i++) {
                    h.append(',').append(FAST[i]);
                }
                for (int i = 0; i < MID.length; i++) {
                    h.append(',').append(MID[i]);
                }
                f.write(h.append('\n').toString().getBytes());
            }
            f.write(out.getBytes());
        } catch (Throwable ignored) {
        } finally {
            try {
                if (f != null) f.close();
            } catch (Throwable ignored) {
            }
        }
    }

    /* ---- files ----------------------------------------------------------- */

    private static void flush() {
        flushTable();
        String out;
        synchronized (PENDING) {
            if (PENDING.length() == 0) {
                return;
            }
            out = PENDING.toString();
            PENDING.setLength(0);
        }
        if (full) {
            return;
        }
        FileOutputStream f = null;
        try {
            if (new File(LOG).length() >= LOG_MAX) {
                full = true;
                return;
            }
            f = new FileOutputStream(LOG, true);
            f.write(out.getBytes());
        } catch (Throwable ignored) {
        } finally {
            try {
                if (f != null) f.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void summary() {
        StringBuffer b = new StringBuffer(2048);
        long now = System.currentTimeMillis();
        Vector kinds = new Vector();
        synchronized (KINDS) {
            java.util.Enumeration e = KINDS.keys();
            while (e.hasMoreElements()) {
                String k = (String) e.nextElement();
                if (!k.endsWith("#")) {
                    kinds.addElement(k);
                }
            }
            sort(kinds);
            b.append("signal summary after ").append((now - started) / 1000L).append(" s, ")
                    .append(kinds.size()).append(" update kinds\n");
            for (int i = 0; i < kinds.size(); i++) {
                String k = (String) kinds.elementAt(i);
                long[] v = (long[]) KINDS.get(k);
                String[] last = (String[]) KINDS.get(cat(k, "#"));
                long span = Math.max(1L, v[3] - v[1]);
                b.append(k).append(": ").append(v[0]).append(" updates, ")
                        .append(v[0] > 1 ? (v[0] - 1) * 1000L / span : 0L).append(" per s, last ")
                        .append(last[0] == null ? "" : last[0].length() > 200 ? last[0].substring(0, 200) : last[0])
                        .append('\n');
            }
        }
        FileOutputStream f = null;
        try {
            f = new FileOutputStream(SUMMARY, false);
            f.write(b.toString().getBytes());
        } catch (Throwable ignored) {
        } finally {
            try {
                if (f != null) f.close();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void sort(Vector v) {
        for (int i = 1; i < v.size(); i++) {
            String x = (String) v.elementAt(i);
            int j = i - 1;
            while (j >= 0 && ((String) v.elementAt(j)).compareTo(x) > 0) {
                v.setElementAt(v.elementAt(j), j + 1);
                j--;
            }
            v.setElementAt(x, j + 1);
        }
    }

    private static String cat(String a, Object b) {
        return new StringBuffer(a).append(b).toString();
    }

    /** For the hook class: a short line, only while the log is on. */
    public static void note(String what, String detail) {
        note(cat(what, detail));
    }

    static void note(String what) {
        if (!enabled) {
            return;
        }
        synchronized (PENDING) {
            if (PENDING.length() < 65536) {
                PENDING.append(System.currentTimeMillis()).append(" # ").append(what).append('\n');
            }
        }
    }
}
