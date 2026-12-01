package es.ugr.npi.etsiit;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;

import com.budiyev.android.codescanner.CodeScanner;
import com.budiyev.android.codescanner.CodeScannerView;
import com.budiyev.android.codescanner.DecodeCallback;
import com.budiyev.android.codescanner.ErrorCallback;
import com.google.zxing.Result;

/**
 * Lector de códigos QR (CÁMARA) con la biblioteca code-scanner. Los QR son solo de AMIGOS:
 * el QR personal de otro usuario (ETSIIT-F2|...) muestra sus datos y ofrece añadirlo.
 * Al añadirlo, si su QR trae código de emparejamiento, este móvil se conecta DIRECTAMENTE con el suyo
 * (Nearby: Bluetooth + Wi-Fi, sin internet) y le manda su tarjeta: los dos quedáis añadidos.
 * Si la conexión directa falla, el amigo queda guardado igualmente.
 * Debajo hay una linterna (para leer en sitios oscuros) y accesos a «Mi QR» y «Amigos».
 */
public class ScanActivity extends BaseActivity {
    private static final int REQ_CAMERA = 20;
    private static final int REQ_NEARBY = 41;
    private static final long LINK_TIMEOUT_MS = 15000;

    private CodeScanner scanner;
    private CodeScannerView scannerView;
    private boolean dialogOpen;
    private boolean flashOn;
    private Button flashButton;

    // Emparejamiento en directo con el amigo recién escaneado
    private final Handler handler = new Handler(Looper.getMainLooper());
    private NearbyLink link;
    private AlertDialog linkDialog;
    private AlertDialog demoDialog;
    private Friends.Card pairing;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_scan);
        enableUp();
        setTitle(R.string.scan_title);

        scannerView = findViewById(R.id.scanner_view);
        flashButton = findViewById(R.id.scan_flash);
        findViewById(R.id.scan_my_qr).setOnClickListener(v -> startActivity(new Intent(this, MyQrActivity.class)));
        findViewById(R.id.scan_friends).setOnClickListener(v -> startActivity(new Intent(this, FriendsActivity.class)));

        // El móvil puede no tener cámara (tabletas, emuladores...).
        if (!getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.error_title)
                    .setMessage(R.string.error_no_camera)
                    .setCancelable(false)
                    .setPositiveButton(R.string.ok, (d, w) -> finish())
                    .show();
            return;
        }

        scanner = new CodeScanner(this, scannerView);
        scanner.setDecodeCallback(new DecodeCallback() {
            @Override
            public void onDecoded(final Result result) {
                runOnUiThread(() -> handleCode(result.getText()));
            }
        });
        scanner.setErrorCallback(new ErrorCallback() {
            @Override
            public void onError(final Throwable error) {
                runOnUiThread(() -> showError(R.string.error_title,
                        getString(R.string.error_camera, String.valueOf(error.getMessage()))));
            }
        });
        // Tocar la vista vuelve a activar la vista previa tras un escaneo.
        scannerView.setOnClickListener((View v) -> scanner.startPreview());

        // Linterna: solo si el móvil tiene flash.
        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)) {
            flashButton.setOnClickListener(v -> setFlash(!flashOn));
        } else {
            flashButton.setVisibility(View.GONE);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (scanner == null) {
            return;
        }
        if (hasPermission(Manifest.permission.CAMERA)) {
            scanner.startPreview();
        } else {
            requestWithRationale(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA,
                    R.string.rationale_camera);
        }
    }

    private void setFlash(boolean on) {
        flashOn = on;
        if (scanner != null) {
            scanner.setFlashEnabled(on);
        }
        flashButton.setText(on ? R.string.scan_flash_off : R.string.scan_flash);
    }

    @Override
    protected void onPause() {
        if (scanner != null) {
            scanner.releaseResources();
        }
        flashOn = false; // al soltar la cámara la linterna se apaga
        flashButton.setText(R.string.scan_flash);
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NEARBY) {
            Friends.Card card = pairing;
            if (card == null) {
                return;
            }
            if (allGranted(grantResults)) {
                startPairing(card);
            } else {
                toast(R.string.nb_denied_short);
                openFriend(card);
            }
            return;
        }
        if (requestCode != REQ_CAMERA) {
            return;
        }
        if (allGranted(grantResults)) {
            scanner.startPreview();
        } else if (!shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            showPermissionDenied(R.string.permission_camera_denied);
        } else {
            toast(R.string.permission_camera_denied_short);
        }
    }

    /** Interpreta el texto del QR: si es de un amigo, sigue; si no, avisa de que no es de la app. */
    private void handleCode(String raw) {
        if (dialogOpen) {
            return;
        }
        if (Friends.isFriendCode(raw)) {
            handleFriend(raw);
            return;
        }
        dialogOpen = true;
        new AlertDialog.Builder(this)
                .setTitle(R.string.error_title)
                .setMessage(R.string.qr_unknown_any)
                .setCancelable(false)
                .setPositiveButton(R.string.scan_again, (d, w) -> resumeScanning())
                .setNegativeButton(R.string.cancel, (d, w) -> finish())
                .show();
    }

    /** QR personal de otro usuario: enseña sus datos y ofrece añadirlo como amigo. */
    private void handleFriend(String raw) {
        dialogOpen = true;
        final Friends.Card card = Friends.decode(raw);
        if (card == null || card.id.equals(prefs.userId())) {
            new AlertDialog.Builder(this)
                    .setTitle(card == null ? R.string.error_title : R.string.my_qr_title)
                    .setMessage(card == null ? R.string.qr_friend_invalid : R.string.friend_self)
                    .setCancelable(false)
                    .setPositiveButton(R.string.scan_again, (d, w) -> resumeScanning())
                    .setNegativeButton(R.string.cancel, (d, w) -> finish())
                    .show();
            return;
        }
        final Friends friends = new Friends(this);
        final boolean known = friends.has(card.id);
        vibrate(60);
        DemoUsers me = DemoUsers.get(prefs.demoUser());
        if (me != null && me.other().id.equals(card.id)) {
            demoRequest(friends, card); // demo: el otro usuario te acepta a los 3 s
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(card.name)
                .setMessage(Friends.summary(this, card, "\n").isEmpty()
                        ? getString(R.string.friend_only_name) : Friends.summary(this, card, "\n"))
                .setCancelable(false)
                .setPositiveButton(known ? R.string.friend_update : R.string.friend_add, (d, w) -> {
                    friends.put(card);
                    toast(getString(known ? R.string.friend_updated : R.string.friend_added, card.name));
                    if (card.pin.isEmpty()) {
                        openFriend(card); // QR sin código de emparejamiento: solo se guarda
                    } else if (NearbyLink.hasPermissions(this)) {
                        startPairing(card);
                    } else {
                        dialogOpen = false;
                        pairing = card;
                        requestWithRationale(NearbyLink.permissions(), REQ_NEARBY, R.string.nb_rationale);
                    }
                })
                .setNegativeButton(R.string.cancel, (d, w) -> resumeScanning())
                .show();
    }

    /**
     * Demo con un solo móvil: tras escanear el QR del otro usuario de la demo, a los 3 segundos
     * «acepta» la solicitud y los dos quedan como amigos con los datos predeterminados.
     */
    private void demoRequest(final Friends friends, final Friends.Card card) {
        demoDialog = new AlertDialog.Builder(this)
                .setTitle(card.name)
                .setMessage(getString(R.string.demo_waiting, card.name))
                .setCancelable(false)
                .show();
        handler.postDelayed(() -> {
            if (demoDialog != null) {
                demoDialog.dismiss();
            }
            friends.put(card);
            vibrate(150);
            demoDialog = new AlertDialog.Builder(this)
                    .setTitle(card.name)
                    .setMessage(getString(R.string.demo_accepted, card.name))
                    .setCancelable(false)
                    .setPositiveButton(R.string.ok, (d, w) -> openFriend(card))
                    .show();
        }, DemoUsers.ACCEPTED_DELAY_MS);
    }

    /** Lo guardado se ve enseguida: abre «Mis amigos» con sus datos. */
    private void openFriend(Friends.Card card) {
        stopPairing();
        startActivity(new Intent(this, FriendsActivity.class)
                .putExtra(FriendsActivity.EXTRA_OPEN, card.id));
        finish();
    }

    /** Conecta en directo con el móvil del amigo (que tiene su QR abierto) y se manda la tarjeta propia. */
    private void startPairing(final Friends.Card card) {
        pairing = card;
        dialogOpen = true;
        link = new NearbyLink(this, prefs.userId(), new NearbyLink.Listener() {
            @Override
            public void onFound(String endpointId, String userId) {
                if (userId != null && userId.equals(card.id)) {
                    link.connect(endpointId);
                }
            }

            @Override
            public void onLost(String endpointId) {
            }

            @Override
            public boolean accept(String userId) {
                return userId != null && userId.equals(card.id);
            }

            @Override
            public void onConnected(String endpointId, String userId) {
                Friends.Card me = Friends.mine(prefs);
                link.send(endpointId, NearbyLink.MSG_HELLO + card.pin + "|" + Friends.encode(me));
            }

            @Override
            public void onDisconnected(String endpointId, String userId) {
            }

            @Override
            public void onMessage(String endpointId, String userId, String text) {
                if (NearbyLink.MSG_OK.equals(text)) {
                    vibrate(150);
                    toast(getString(R.string.nb_pair_ok, card.name));
                    link.disconnect(endpointId);
                    openFriend(card);
                }
            }

            @Override
            public void onUnavailable(String reason) {
                failPairing(card);
            }
        });
        linkDialog = new AlertDialog.Builder(this)
                .setMessage(getString(R.string.nb_pair_connecting, card.name))
                .setCancelable(false)
                .setNegativeButton(R.string.nb_pair_skip, (d, w) -> openFriend(card))
                .show();
        link.startDiscovery();
        handler.postDelayed(() -> failPairing(card), LINK_TIMEOUT_MS);
    }

    /** No se pudo conectar en directo: el amigo ya está guardado con lo que decía su QR. */
    private void failPairing(Friends.Card card) {
        if (link == null) {
            return;
        }
        toast(getString(R.string.nb_pair_failed, card.name));
        openFriend(card);
    }

    private void stopPairing() {
        handler.removeCallbacksAndMessages(null);
        if (link != null) {
            link.stop();
            link = null;
        }
        if (linkDialog != null) {
            linkDialog.dismiss();
            linkDialog = null;
        }
        if (demoDialog != null) {
            demoDialog.dismiss();
            demoDialog = null;
        }
    }

    @Override
    protected void onDestroy() {
        stopPairing();
        super.onDestroy();
    }

    private void resumeScanning() {
        dialogOpen = false;
        scanner.startPreview();
    }
}
