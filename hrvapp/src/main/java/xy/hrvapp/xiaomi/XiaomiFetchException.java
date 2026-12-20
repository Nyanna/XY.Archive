package xy.hrvapp.xiaomi;

import java.io.IOException;
import java.net.SocketTimeoutException;

public final class XiaomiFetchException extends IOException {
    public enum Phase {
        CONFIGURATION,
        BLUETOOTH_UNAVAILABLE,
        BLUETOOTH_PERMISSION,
        RFCOMM_CONNECT,
        SPP_HANDSHAKE,
        AUTHENTICATION,
        FILE_LIST,
        FILE_TRANSFER,
        FILE_INTEGRITY,
        FILE_STORAGE,
        RFCOMM_CLOSE
    }

    private final Phase phase;
    private final int filesSaved;

    XiaomiFetchException(Phase phase, int filesSaved, Throwable cause) {
        super(phase.name(), cause);
        this.phase = phase;
        this.filesSaved = filesSaved;
    }

    public Phase phase() {
        return phase;
    }

    public int filesSaved() {
        return filesSaved;
    }

    public boolean timedOut() {
        return getCause() instanceof SocketTimeoutException;
    }
}
