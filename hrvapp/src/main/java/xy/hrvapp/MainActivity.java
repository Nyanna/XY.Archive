package xy.hrvapp;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Button;
import android.widget.TextView;
import java.io.IOException;
import java.util.concurrent.Executors;
import xy.hrvapp.xiaomi.XiaomiBand9Connector;
import xy.hrvapp.xiaomi.XiaomiFetchException;

public final class MainActivity extends Activity {
    private static final int PICK_CONFIG = 1;
    private static final int CONNECT_PERMISSION = 2;
    private Connection connection;
    private TextView status;
    private Button importButton;
    private Button connectButton;
    private boolean resumed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        status = findViewById(R.id.collection_status);
        importButton = findViewById(R.id.import_configuration);
        connectButton = findViewById(R.id.connect_band);
        connection = (Connection) getLastNonConfigurationInstance();
        if (connection == null) {
            connection = new Connection(getApplicationContext());
        }
        connection.onChange = this::refresh;
        importButton.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK_CONFIG));
        connectButton.setOnClickListener(v -> connect());
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        refresh();
    }

    @Override
    protected void onPause() {
        resumed = false;
        super.onPause();
    }

    @Override
    public Object onRetainNonConfigurationInstance() {
        return connection;
    }

    @Override
    protected void onDestroy() {
        connection.onChange = null;
        if (!isChangingConfigurations()) {
            connection.worker.shutdownNow();
        }
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_CONFIG && resultCode == RESULT_OK && data != null && data.getData() != null) {
            connection.importConfiguration(data.getData());
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == CONNECT_PERMISSION) {
            connection.requestingPermission = false;
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                connection.connectOnResume = true;
            } else {
                connection.connector.recordPermissionDenied();
                connection.message = getString(R.string.bluetooth_permission_required);
            }
            refresh();
        }
    }

    private void refresh() {
        status.setText(connection.message);
        importButton.setEnabled(!connection.busy && !connection.requestingPermission);
        connectButton.setEnabled(!connection.busy && !connection.requestingPermission);
        if (resumed && connection.connectOnResume) {
            connection.connectOnResume = false;
            connect();
        }
    }

    private void connect() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            connection.requestingPermission = true;
            connection.message = getString(R.string.bluetooth_permission_required);
            refresh();
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, CONNECT_PERMISSION);
        } else {
            connection.fetch();
        }
    }

    private static final class Connection {
        private final Context app;
        private final XiaomiBand9Connector connector;
        private final Handler main = new Handler(Looper.getMainLooper());
        private final java.util.concurrent.ExecutorService worker = Executors.newSingleThreadExecutor();
        private Runnable onChange;
        private boolean connectOnResume;
        private boolean busy;
        private boolean requestingPermission;
        private String message;

        Connection(Context app) {
            this.app = app;
            connector = new XiaomiBand9Connector(app);
            connectOnResume = connector.hasConfiguration();
            message = app.getString(R.string.ready_to_connect);
        }

        void importConfiguration(Uri uri) {
            start(R.string.importing_configuration);
            worker.execute(() -> {
                try (var input = app.getContentResolver().openInputStream(uri)) {
                    connector.importConfiguration(input);
                    main.post(() -> {
                        connectOnResume = true;
                        complete(app.getString(R.string.ready_to_connect));
                    });
                } catch (IOException | RuntimeException e) {
                    main.post(() -> complete(app.getString(R.string.configuration_import_failed)));
                }
            });
        }

        void fetch() {
            start(R.string.connecting_band);
            worker.execute(() -> {
                String result;
                try {
                    var archive = connector.fetchConfigured();
                    result = app.getString(R.string.collection_finished, archive.saved(), archive.skipped());
                } catch (XiaomiFetchException e) {
                    logFailure(e);
                    result = failureMessage(e);
                } catch (RuntimeException e) {
                    logFailure(e);
                    result = app.getString(R.string.collection_failed);
                }
                String message = result;
                main.post(() -> complete(message));
            });
        }

        private String failureMessage(XiaomiFetchException failure) {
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
            String message = app.getString(resource);
            if (failure.timedOut()) {
                message = app.getString(R.string.collection_timeout, message);
            }
            if (failure.filesSaved() > 0) {
                message = app.getString(R.string.collection_partial, message, failure.filesSaved());
            }
            return message;
        }

        private static void logFailure(Throwable failure) {
            if (Log.isLoggable("HrvCollector", Log.DEBUG)) {
                Log.d("HrvCollector", "Xiaomi collection failed", failure);
            }
        }

        private void start(int status) {
            busy = true;
            message = app.getString(status);
            notifyActivity();
        }

        private void complete(String status) {
            busy = false;
            message = status;
            notifyActivity();
        }

        private void notifyActivity() {
            if (onChange != null)
                onChange.run();
        }
    }
}
