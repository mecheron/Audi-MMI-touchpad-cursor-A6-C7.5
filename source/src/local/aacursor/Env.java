package local.aacursor;

import de.audi.atip.base.IFrameworkAccess;
import de.audi.tghu.navi.app.Navigation;

/** The HMI framework and the add-on's few settings (system properties, for the PC tests). */
final class Env {
    private Env() { }

    static IFrameworkAccess framework() {
        return Navigation.getFramework();
    }
}
