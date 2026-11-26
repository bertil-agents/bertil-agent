package bertil.agent.status;

import bertil.agent.log.LogService;

import java.util.concurrent.atomic.AtomicReference;

// Holds the server's current ServerStatus, safe to read and change from any thread.
// There is one instance, created in Main and passed to whoever needs it.
public class CurrentGlobalStatus {

    private final LogService logService;
    private final AtomicReference<ServerStatus> status;

    public CurrentGlobalStatus(LogService logService, ServerStatus initialStatus) {
        this.logService = logService;
        this.status = new AtomicReference<>(initialStatus);
    }

    public ServerStatus get() {
        return this.status.get();
    }

    // Changes the status only if it currently is the expected one, as one atomic step; returns whether it changed.
    // Used to claim Claude Code, so two requests can never both start a prompt.
    public boolean compareAndSet(ServerStatus expectedStatus, ServerStatus newStatus) {
        boolean changed = this.status.compareAndSet(expectedStatus, newStatus);
        if (changed) {
            this.logService.log(CurrentGlobalStatus.class, "Status changed from " + expectedStatus + " to " + newStatus + ".");
        }
        return changed;
    }

    // Changes the status and logs the change.
    public void set(ServerStatus newStatus) {
        ServerStatus oldStatus = this.status.getAndSet(newStatus);
        if (oldStatus != newStatus) {
            this.logService.log(CurrentGlobalStatus.class, "Status changed from " + oldStatus + " to " + newStatus + ".");
        }
    }

}
