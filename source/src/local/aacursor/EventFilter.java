package local.aacursor;

import de.audi.atip.base.IFrameworkAccess;
import de.audi.atip.hmi.event.ATIPEvent;
import de.audi.atip.hmi.event.KeyEvent;
import de.audi.atip.hmi.event.TouchEvent;
import de.esolutions.fw.util.commons.job.BaseJobFilter;
import de.esolutions.fw.util.commons.job.Job;

/** Hands touchpad and key events to the cursor before the HMI sees them. */
final class EventFilter extends BaseJobFilter {
    private static boolean installed = false;

    /** Adds the filter once. False if the HMI isn't ready. */
    static synchronized boolean install() {
        if (installed) return true;
        IFrameworkAccess framework = Env.framework();
        if (framework == null) return false;
        framework.getHMIService().getEventDispatcherAdmin().addEventFilter(new EventFilter());
        installed = true;
        Log.log("event filter added");
        return true;
    }

    public void enqueue(Job job, int priority) {
        try {
            Object payload = job.getPayload();
            if ((payload instanceof TouchEvent || payload instanceof KeyEvent)
                    && TouchCursor.intercept((ATIPEvent) payload)) {
                return;
            }
        } catch (Throwable t) {
            TouchCursor.failed(t);
        }
        super.enqueue(job, priority);
    }
}
