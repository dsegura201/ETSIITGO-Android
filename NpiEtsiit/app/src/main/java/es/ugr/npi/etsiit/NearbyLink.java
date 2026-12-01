package es.ugr.npi.etsiit;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import com.google.android.gms.common.api.ApiException;
import com.google.android.gms.nearby.Nearby;
import com.google.android.gms.nearby.connection.AdvertisingOptions;
import com.google.android.gms.nearby.connection.ConnectionInfo;
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback;
import com.google.android.gms.nearby.connection.ConnectionResolution;
import com.google.android.gms.nearby.connection.ConnectionsClient;
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo;
import com.google.android.gms.nearby.connection.DiscoveryOptions;
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback;
import com.google.android.gms.nearby.connection.Payload;
import com.google.android.gms.nearby.connection.PayloadCallback;
import com.google.android.gms.nearby.connection.PayloadTransferUpdate;
import com.google.android.gms.nearby.connection.Strategy;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Conexión directa entre móviles (P2P) con Nearby Connections de Google Play Services:
 * Bluetooth + Wi-Fi, SIN internet y sin servidor. Se usa para:
 *  - emparejar al escanear el QR de un amigo (los dos os añadís a la vez), y
 *  - ver qué amigos están cerca, dónde están y mandarse mensajes rápidos.
 *
 * Cada móvil se anuncia con su identificador anónimo de usuario (8 hex) como nombre, así los demás saben
 * quién es sin enviar nada más. Los mensajes son textos cortos (ver las constantes de {@link #MSG_*}).
 * Todo funciona solo mientras la pantalla que lo usa está abierta.
 */
final class NearbyLink {
    static final String SERVICE_ID = "es.ugr.npi.etsiit.friends";

    /** Mensajes entre móviles: HELLO|<pin>|<tarjeta> (emparejar), OK (emparejado), LOC|<lugar>, MSG|<n>. */
    static final String MSG_HELLO = "HELLO|";
    static final String MSG_OK = "OK";
    static final String MSG_LOC = "LOC|";
    static final String MSG_QUICK = "MSG|";

    interface Listener {
        /** Ha aparecido cerca un móvil con la app (userId = su identificador). */
        void onFound(String endpointId, String userId);

        void onLost(String endpointId);

        /** ¿Se acepta una conexión entrante de este usuario? */
        boolean accept(String userId);

        void onConnected(String endpointId, String userId);

        void onDisconnected(String endpointId, String userId);

        void onMessage(String endpointId, String userId, String text);

        /** Nearby no se puede usar: sin Google Play Services, Bluetooth apagado, permisos... */
        void onUnavailable(String reason);
    }

    private final ConnectionsClient client;
    private final String myId;
    private final Listener listener;
    /** endpointId -> id de usuario (de los encontrados y de los conectados). */
    private final Map<String, String> names = new HashMap<>();
    private final Set<String> connected = new HashSet<>();
    private boolean advertising;
    private boolean discovering;
    private boolean stopped;

    NearbyLink(Context context, String myId, Listener listener) {
        this.client = Nearby.getConnectionsClient(context.getApplicationContext());
        this.myId = myId;
        this.listener = listener;
    }

    // ------------------------------------------------------------------ Permisos

    /** Permisos de «dispositivos cercanos» que pide cada versión de Android. */
    static String[] permissions() {
        List<String> p = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) {
            p.add(Manifest.permission.BLUETOOTH_ADVERTISE);
            p.add(Manifest.permission.BLUETOOTH_CONNECT);
            p.add(Manifest.permission.BLUETOOTH_SCAN);
        }
        if (Build.VERSION.SDK_INT >= 33) {
            p.add(Manifest.permission.NEARBY_WIFI_DEVICES);
        } else {
            p.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        return p.toArray(new String[0]);
    }

    static boolean hasPermissions(Context context) {
        for (String p : permissions()) {
            if (context.checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) {
                return false;
            }
        }
        return true;
    }

    // ------------------------------------------------------------------ Anunciarse y buscar

    /** Se deja ver para que otros móviles puedan conectarse (el nombre es mi id de usuario). */
    void startAdvertising() {
        if (advertising || stopped) {
            return;
        }
        advertising = true;
        try {
            client.startAdvertising(myId, SERVICE_ID, lifecycle,
                    new AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build())
                    .addOnFailureListener(e -> fail(e, "advertising"));
        } catch (RuntimeException e) {
            advertising = false;
            listener.onUnavailable(String.valueOf(e.getMessage()));
        }
    }

    /** Busca móviles cercanos con la app. */
    void startDiscovery() {
        if (discovering || stopped) {
            return;
        }
        discovering = true;
        try {
            client.startDiscovery(SERVICE_ID, discovery,
                    new DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build())
                    .addOnFailureListener(e -> fail(e, "discovery"));
        } catch (RuntimeException e) {
            discovering = false;
            listener.onUnavailable(String.valueOf(e.getMessage()));
        }
    }

    /** Pide conexión a un móvil encontrado. */
    void connect(String endpointId) {
        if (stopped || connected.contains(endpointId)) {
            return;
        }
        try {
            client.requestConnection(myId, endpointId, lifecycle)
                    .addOnFailureListener(e -> fail(e, "request"));
        } catch (RuntimeException e) {
            listener.onUnavailable(String.valueOf(e.getMessage()));
        }
    }

    boolean isConnected(String endpointId) {
        return connected.contains(endpointId);
    }

    /** Envía un texto corto a un móvil conectado. */
    void send(String endpointId, String text) {
        if (stopped || !connected.contains(endpointId)) {
            return;
        }
        try {
            client.sendPayload(endpointId, Payload.fromBytes(text.getBytes(StandardCharsets.UTF_8)))
                    .addOnFailureListener(e -> fail(e, "send"));
        } catch (RuntimeException e) {
            listener.onUnavailable(String.valueOf(e.getMessage()));
        }
    }

    void disconnect(String endpointId) {
        try {
            client.disconnectFromEndpoint(endpointId);
        } catch (RuntimeException ignored) {
            // ya estaba desconectado
        }
        connected.remove(endpointId);
    }

    /** Deja de anunciarse, de buscar y cierra todas las conexiones. */
    void stop() {
        stopped = true;
        advertising = false;
        discovering = false;
        try {
            client.stopAdvertising();
            client.stopDiscovery();
            client.stopAllEndpoints();
        } catch (RuntimeException ignored) {
            // nada que cerrar
        }
        connected.clear();
        names.clear();
    }

    /** Errores de Nearby: «ya está anunciando/buscando/conectado» no son fallos. */
    private void fail(Exception e, String what) {
        if (stopped) {
            return;
        }
        int code = e instanceof ApiException ? ((ApiException) e).getStatusCode() : 0;
        if (code == 8001 || code == 8002 || code == 8003) {
            return;
        }
        if ("advertising".equals(what)) {
            advertising = false;
        } else if ("discovery".equals(what)) {
            discovering = false;
        }
        listener.onUnavailable(what + ": " + (code != 0 ? code + " " : "") + e.getMessage());
    }

    // ------------------------------------------------------------------ Callbacks de Nearby

    private final ConnectionLifecycleCallback lifecycle = new ConnectionLifecycleCallback() {
        @Override
        public void onConnectionInitiated(String endpointId, ConnectionInfo info) {
            String userId = info.getEndpointName();
            if (stopped || !listener.accept(userId)) {
                try {
                    client.rejectConnection(endpointId);
                } catch (RuntimeException ignored) {
                    // nada
                }
                return;
            }
            names.put(endpointId, userId);
            try {
                client.acceptConnection(endpointId, payloads);
            } catch (RuntimeException e) {
                listener.onUnavailable(String.valueOf(e.getMessage()));
            }
        }

        @Override
        public void onConnectionResult(String endpointId, ConnectionResolution result) {
            if (stopped) {
                return;
            }
            if (result.getStatus().isSuccess()) {
                connected.add(endpointId);
                listener.onConnected(endpointId, names.get(endpointId));
            } else {
                listener.onDisconnected(endpointId, names.get(endpointId));
            }
        }

        @Override
        public void onDisconnected(String endpointId) {
            connected.remove(endpointId);
            if (!stopped) {
                listener.onDisconnected(endpointId, names.get(endpointId));
            }
        }
    };

    private final EndpointDiscoveryCallback discovery = new EndpointDiscoveryCallback() {
        @Override
        public void onEndpointFound(String endpointId, DiscoveredEndpointInfo info) {
            if (stopped) {
                return;
            }
            String userId = info.getEndpointName();
            names.put(endpointId, userId);
            listener.onFound(endpointId, userId);
        }

        @Override
        public void onEndpointLost(String endpointId) {
            if (!stopped) {
                listener.onLost(endpointId);
            }
        }
    };

    private final PayloadCallback payloads = new PayloadCallback() {
        @Override
        public void onPayloadReceived(String endpointId, Payload payload) {
            byte[] bytes = payload.asBytes();
            if (stopped || bytes == null || bytes.length > 1000) {
                return;
            }
            listener.onMessage(endpointId, names.get(endpointId),
                    new String(bytes, StandardCharsets.UTF_8));
        }

        @Override
        public void onPayloadTransferUpdate(String endpointId, PayloadTransferUpdate update) {
            // los mensajes son cortos: no hace falta seguir el progreso
        }
    };
}
