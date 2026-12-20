package xy.hrvapp;

import android.content.Context;
import android.os.CancellationSignal;
import android.util.Log;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import xy.hrvapp.xiaomi.XiaomiBand9Connector;
import xy.hrvapp.xiaomi.XiaomiFetchException;

final class CollectionWork {
    static final CollectionWork SHARED = new CollectionWork();
    private CompletableFuture<String> active;

    Attempt startManual(Supplier<String> transfer) {
        return start(transfer, false);
    }

    Attempt startScheduled(Supplier<String> transfer) {
        return start(transfer, true);
    }

    private synchronized Attempt start(Supplier<String> transfer, boolean joinRunning) {
        if (active != null) {
            return joinRunning ? new Attempt(active, null) : null;
        }
        var result = new CompletableFuture<String>();
        var worker = new Thread(() -> {
            String message = null;
            try {
                message = transfer.get();
            } finally {
                synchronized (this) {
                    active = null;
                }
                result.complete(message);
            }
        }, "Xiaomi collection");
        worker.start();
        active = result;
        return new Attempt(result, worker);
    }

    record Attempt(CompletableFuture<String> result, Thread owner) {}

    static String fetch(Context context, XiaomiBand9Connector connector, CancellationSignal signal) {
        try {
            var archive = connector.fetchConfigured(signal);
            return context.getString(R.string.collection_finished, archive.saved(), archive.skipped());
        } catch (XiaomiFetchException e) {
            logFailure(e, signal);
            return failureMessage(context, e);
        } catch (RuntimeException e) {
            logFailure(e, signal);
            return context.getString(R.string.collection_failed);
        }
    }

    private static void logFailure(Throwable failure, CancellationSignal signal) {
        if ((signal == null || !signal.isCanceled()) && Log.isLoggable("HrvCollector", Log.DEBUG)) {
            Log.d("HrvCollector", "Xiaomi collection failed", failure);
        }
    }

    private static String failureMessage(Context context, XiaomiFetchException failure) {
        int resource = switch (failure.phase()) {
            case CONFIGURATION -> R.string.collection_configuration_failed;
            case BLUETOOTH_UNAVAILABLE -> R.string.collection_bluetooth_unavailable;
            case BLUETOOTH_PERMISSION -> R.string.bluetooth_permission_required;
            case RFCOMM_CONNECT -> R.string.collection_rfcomm_failed;
            case SPP_HANDSHAKE -> R.string.collection_spp_failed;
            case AUTHENTICATION -> R.string.collection_auth_failed;
            case FILE_LIST -> R.string.collection_list_failed;
            case FILE_TRANSFER -> R.string.collection_transfer_failed;
            case FILE_INTEGRITY -> R.string.collection_integrity_failed;
            case FILE_STORAGE -> R.string.collection_storage_failed;
            case RFCOMM_CLOSE -> R.string.collection_close_failed;
        };
        String message = context.getString(resource);
        if (failure.timedOut()) {
            message = context.getString(R.string.collection_timeout, message);
        }
        if (failure.filesSaved() > 0) {
            message = context.getString(R.string.collection_partial, message, failure.filesSaved());
        }
        return message;
    }
}
