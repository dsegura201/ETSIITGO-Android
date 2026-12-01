package es.ugr.npi.etsiit;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.security.SecureRandom;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * "Mi código QR": el QR personal del usuario. Contiene su nombre, los datos que ha elegido compartir en
 * el perfil (color favorito, película...) y un código de emparejamiento de un solo uso.
 *
 * Mientras esta pantalla está abierta el móvil se anuncia por Nearby (Bluetooth + Wi-Fi, sin internet):
 * cuando un amigo escanea el QR, su móvil se conecta directamente con este, le manda su tarjeta junto con
 * el código y los dos quedáis añadidos a la vez. Si Nearby no está disponible, el QR sigue sirviendo como
 * antes: añade a quien lo escanea.
 */
public class MyQrActivity extends BaseActivity {
    private static final int REQ_NEARBY = 40;
    private static final long HELLO_TIMEOUT_MS = 15000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SecureRandom random = new SecureRandom();
    private final Set<String> authed = new HashSet<>();
    private NearbyLink link;
    private String pin;
    private boolean askedPermission;
    private TextView status;
    private Friends friends;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_my_qr);
        enableUp();
        setTitle(R.string.my_qr_title);
        friends = new Friends(this);
        status = findViewById(R.id.my_qr_status);
        pin = newPin();

        findViewById(R.id.my_qr_scan).setOnClickListener(
                v -> startActivity(new Intent(this, ScanActivity.class)));
        findViewById(R.id.my_qr_friends).setOnClickListener(
                v -> startActivity(new Intent(this, FriendsActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Brillo al máximo mientras se enseña el código: se lee mucho mejor de pantalla a pantalla.
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = 1f;
        getWindow().setAttributes(lp);
        // Se recalcula al volver del perfil, por si el usuario ha cambiado lo que comparte.
        Friends.Card me = Friends.mine(prefs);
        ((TextView) findViewById(R.id.my_qr_name)).setText(me.name);
        String shared = Friends.summary(this, me, "\n");
        ((TextView) findViewById(R.id.my_qr_shared)).setText(shared.isEmpty()
                ? getString(R.string.my_qr_only_name)
                : getString(R.string.my_qr_shared, shared));

        showQr(me);
        DemoUsers demo = DemoUsers.get(prefs.demoUser());
        if (demo != null) {
            startDemo(demo); // demo: sin conexión directa, el otro usuario «escanea» a los 5 s
        } else {
            startLink();
        }
    }

    // ------------------------------------------------------------------ Demo (María y Antonio)

    /**
     * Demo con un solo móvil: pasados unos segundos con el QR en pantalla, el otro usuario de la demo
     * «lo escanea» y aparece su solicitud de amistad, que se puede aceptar o rechazar.
     */
    private void startDemo(final DemoUsers me) {
        final DemoUsers other = me.other();
        if (friends.has(other.id)) {
            status.setText(getString(R.string.demo_already_friends, other.name));
            return;
        }
        status.setText(getString(R.string.demo_qr_waiting, other.name));
        handler.postDelayed(() -> showDemoRequest(other), DemoUsers.SCANNED_DELAY_MS);
    }

    private void showDemoRequest(final DemoUsers other) {
        if (isFinishing()) {
            return;
        }
        final Friends.Card card = other.card();
        vibrate(120);
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.demo_scanned_title, other.name))
                .setMessage(getString(R.string.demo_scanned_msg, Friends.summary(this, card, "\n")))
                .setCancelable(false)
                .setPositiveButton(R.string.demo_accept, (d, w) -> {
                    friends.put(card);
                    status.setText(getString(R.string.demo_already_friends, other.name));
                    toast(getString(R.string.friend_added, other.name));
                })
                .setNegativeButton(R.string.demo_reject, (d, w) -> {
                    status.setText(R.string.demo_rejected);
                    toast(R.string.demo_rejected);
                })
                .show();
    }

    /** Código de emparejamiento de 6 cifras, de un solo uso (se cambia cada vez que alguien lo usa). */
    private String newPin() {
        return String.format(java.util.Locale.US, "%06d", random.nextInt(1000000));
    }

    private void showQr(Friends.Card me) {
        // Usuario de la demo: el QR es fijo (sin código de un solo uso) y no cambia entre aperturas.
        me.pin = DemoUsers.get(prefs.demoUser()) != null ? "" : pin;
        ImageView image = findViewById(R.id.my_qr_image);
        Bitmap bitmap = render(Friends.encode(me), 720);
        if (bitmap == null) {
            image.setImageDrawable(null);
            showError(R.string.error_title, getString(R.string.my_qr_error));
        } else {
            image.setImageBitmap(bitmap);
            image.setContentDescription(getString(R.string.my_qr_cd, me.name));
        }
    }

    // ------------------------------------------------------------------ Conexión directa (Nearby)

    private void startLink() {
        if (link != null) {
            return;
        }
        if (!NearbyLink.hasPermissions(this)) {
            status.setText(R.string.my_qr_link_off);
            if (!askedPermission) {
                askedPermission = true;
                requestWithRationale(NearbyLink.permissions(), REQ_NEARBY, R.string.nb_rationale);
            }
            return;
        }
        link = new NearbyLink(this, prefs.userId(), new NearbyLink.Listener() {
            @Override
            public void onFound(String endpointId, String userId) {
            }

            @Override
            public void onLost(String endpointId) {
            }

            @Override
            public boolean accept(String userId) {
                return true; // se valida después con el código del QR
            }

            @Override
            public void onConnected(final String endpointId, String userId) {
                // Si no manda el código correcto enseguida, se corta.
                handler.postDelayed(() -> {
                    if (link != null && !authed.contains(endpointId)) {
                        link.disconnect(endpointId);
                    }
                }, HELLO_TIMEOUT_MS);
            }

            @Override
            public void onDisconnected(String endpointId, String userId) {
                authed.remove(endpointId);
            }

            @Override
            public void onMessage(String endpointId, String userId, String text) {
                onHello(endpointId, text);
            }

            @Override
            public void onUnavailable(String reason) {
                status.setText(R.string.my_qr_link_off);
            }
        });
        link.startAdvertising();
        status.setText(R.string.my_qr_link_on);
    }

    /** HELLO|<código>|<tarjeta del que escaneó>: si el código es el del QR, queda añadido. */
    private void onHello(String endpointId, String text) {
        if (!text.startsWith(NearbyLink.MSG_HELLO) || text.length() < NearbyLink.MSG_HELLO.length() + 8) {
            return;
        }
        String rest = text.substring(NearbyLink.MSG_HELLO.length());
        String code = rest.substring(0, 6);
        Friends.Card card = Friends.decode(rest.substring(7));
        if (!code.equals(pin) || card == null || card.id.equals(prefs.userId())) {
            link.disconnect(endpointId);
            return;
        }
        authed.add(endpointId);
        card.pin = "";
        friends.put(card);
        link.send(endpointId, NearbyLink.MSG_OK);
        vibrate(120);
        toast(getString(R.string.my_qr_link_done, card.name));
        // El código es de un solo uso: se cambia y se dibuja el QR nuevo.
        pin = newPin();
        showQr(Friends.mine(prefs));
    }

    private void stopLink() {
        handler.removeCallbacksAndMessages(null);
        if (link != null) {
            link.stop();
            link = null;
        }
        authed.clear();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NEARBY) {
            if (allGranted(grantResults)) {
                startLink();
            } else {
                status.setText(R.string.my_qr_link_off);
            }
        }
    }

    @Override
    protected void onPause() {
        stopLink();
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(lp);
        super.onPause();
    }

    /** Dibuja el texto como código QR (negro sobre blanco, con margen). Null si no se puede. */
    static Bitmap render(String text, int size) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.MARGIN, 2);
            BitMatrix m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints);
            int[] pixels = new int[m.getWidth() * m.getHeight()];
            for (int y = 0; y < m.getHeight(); y++) {
                for (int x = 0; x < m.getWidth(); x++) {
                    pixels[y * m.getWidth() + x] = m.get(x, y) ? Color.BLACK : Color.WHITE;
                }
            }
            return Bitmap.createBitmap(pixels, m.getWidth(), m.getHeight(), Bitmap.Config.ARGB_8888);
        } catch (WriterException | IllegalArgumentException e) {
            return null;
        }
    }
}
