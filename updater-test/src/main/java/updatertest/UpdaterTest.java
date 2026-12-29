package updatertest;

import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Gives the updaters time to download, then closes the game normally. No window is needed. */
public final class UpdaterTest implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("updatertest");

    @Override
    public void onInitializeClient() {
        for (String id : List.of("chargetracker", "miningxphud", "progresshud", "elderminetimer", "echowaypoint", "mineboundsmap")) {
            var mod = FabricLoader.getInstance().getModContainer(id).orElseThrow();
            LOG.info("[test] RUNNING {} {} from {}", id, mod.getMetadata().getVersion(), mod.getOrigin().getPaths());
        }
        try {
            Thread.sleep(30_000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        LOG.info("[test] CLOSING");
        System.exit(0);
    }
}
