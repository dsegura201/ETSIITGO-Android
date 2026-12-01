package es.ugr.npi.etsiit;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lista de amigos añadidos con el QR personal. Al tocar uno se ven los datos que compartió.
 *
 * Mientras esta pantalla está abierta, el móvil se anuncia y busca por Nearby (Bluetooth + Wi-Fi, sin internet):
 *  - los amigos que están cerca aparecen con «● Cerca»,
 *  - al conectar se intercambia dónde está cada uno («Estoy en…», el origen de las rutas),
 *  - desde la ficha de un amigo conectado se puede «Llevarme con él» (ruta hasta su sitio) o mandarle un
 *    mensaje rápido.
 * Al salir de la pantalla se corta todo.
 */
public class FriendsActivity extends BaseActivity {
    /** Id de un amigo cuyos datos se abren al entrar (tras escanearlo). */
    public static final String EXTRA_OPEN = "open_friend";
    private static final int REQ_NEARBY = 42;

    private Friends friends;
    private ListView list;
    private View empty;
    private TextView nearbyStatus;
    private BaseAdapter adapter;
    private final List<Friends.Card> all = new ArrayList<>();

    private NearbyLink link;
    /** amigo -> endpoint al que se ve cerca / al que se está conectado. */
    private final Map<String, String> near = new HashMap<>();
    private final Map<String, String> connected = new HashMap<>();
    /** amigo -> id del lugar donde dice estar. */
    private final Map<String, String> places = new HashMap<>();
    private boolean askedPermission;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_friends);
        enableUp();
        setTitle(R.string.friends_title);
        friends = new Friends(this);
        list = findViewById(R.id.friends_list);
        empty = findViewById(R.id.friends_empty);
        nearbyStatus = findViewById(R.id.friends_nearby_status);
        findViewById(R.id.friends_scan).setOnClickListener(
                v -> startActivity(new Intent(this, ScanActivity.class)));
        findViewById(R.id.friends_mine).setOnClickListener(
                v -> startActivity(new Intent(this, MyQrActivity.class)));
        nearbyStatus.setOnClickListener(v -> {
            if (!NearbyLink.hasPermissions(this)) {
                requestWithRationale(NearbyLink.permissions(), REQ_NEARBY, R.string.nb_rationale);
            } else {
                stopLink();
                startLink();
            }
        });

        adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return all.size();
            }

            @Override
            public Object getItem(int position) {
                return all.get(position);
            }

            @Override
            public long getItemId(int position) {
                return position;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = convertView != null ? convertView
                        : getLayoutInflater().inflate(R.layout.item_friend, parent, false);
                Friends.Card c = all.get(position);
                String details = Friends.summary(FriendsActivity.this, c, " · ");
                ((TextView) v.findViewById(R.id.friend_name)).setText(c.name);
                ((TextView) v.findViewById(R.id.friend_details)).setText(
                        details.isEmpty() ? getString(R.string.friend_only_name) : details);
                TextView state = v.findViewById(R.id.friend_state);
                String text = stateText(c.id);
                state.setText(text);
                state.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
                return v;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> show(all.get(position)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
        startLink();

        String open = getIntent().getStringExtra(EXTRA_OPEN);
        if (open != null) {
            getIntent().removeExtra(EXTRA_OPEN); // solo una vez
            for (Friends.Card c : all) {
                if (c.id.equals(open)) {
                    show(c);
                }
            }
        }
    }

    @Override
    protected void onPause() {
        stopLink();
        super.onPause();
    }

    /** Vuelve a leer los amigos guardados y repinta la lista. */
    private void refresh() {
        all.clear();
        all.addAll(friends.list());
        empty.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
        list.setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
        adapter.notifyDataSetChanged();
    }

    /** «● Cerca» / «● Cerca · en Aula 2.3» (vacío si no se ve cerca). */
    private String stateText(String friendId) {
        if (!near.containsKey(friendId) && !connected.containsKey(friendId)) {
            return "";
        }
        Content content = Content.get(this);
        String place = places.get(friendId);
        String name = content == null || place == null || place.isEmpty() ? "" : placeName(content, place);
        return name.isEmpty() ? getString(R.string.nb_near) : getString(R.string.nb_near_at, name);
    }

    // ------------------------------------------------------------------ Amigos cerca (Nearby)

    private void startLink() {
        if (link != null || all.isEmpty()) {
            nearbyStatus.setVisibility(all.isEmpty() ? View.GONE : nearbyStatus.getVisibility());
            return;
        }
        nearbyStatus.setVisibility(View.VISIBLE);
        if (!NearbyLink.hasPermissions(this)) {
            nearbyStatus.setText(R.string.nb_status_off);
            if (!askedPermission) {
                askedPermission = true;
                requestWithRationale(NearbyLink.permissions(), REQ_NEARBY, R.string.nb_rationale);
            }
            return;
        }
        nearbyStatus.setText(R.string.nb_status_searching);
        link = new NearbyLink(this, prefs.userId(), new NearbyLink.Listener() {
            @Override
            public void onFound(String endpointId, String userId) {
                if (userId == null || !friends.has(userId)) {
                    return;
                }
                near.put(userId, endpointId);
                adapter.notifyDataSetChanged();
                // Solo uno de los dos pide la conexión (el de id menor), para que no se crucen.
                if (prefs.userId().compareTo(userId) < 0) {
                    link.connect(endpointId);
                }
            }

            @Override
            public void onLost(String endpointId) {
                for (String id : new ArrayList<>(near.keySet())) {
                    if (endpointId.equals(near.get(id)) && !connected.containsKey(id)) {
                        near.remove(id);
                    }
                }
                adapter.notifyDataSetChanged();
            }

            @Override
            public boolean accept(String userId) {
                return userId != null && friends.has(userId);
            }

            @Override
            public void onConnected(String endpointId, String userId) {
                if (userId == null) {
                    return;
                }
                connected.put(userId, endpointId);
                near.put(userId, endpointId);
                // Se cuenta dónde se está: «Estoy en…» (vacío si no se sabe).
                link.send(endpointId, NearbyLink.MSG_LOC + prefs.origin());
                adapter.notifyDataSetChanged();
            }

            @Override
            public void onDisconnected(String endpointId, String userId) {
                if (userId != null) {
                    connected.remove(userId);
                    places.remove(userId);
                    // Sigue «cerca» solo si todavía se le ve; si no, desaparece al perderse el anuncio.
                }
                adapter.notifyDataSetChanged();
            }

            @Override
            public void onMessage(String endpointId, String userId, String text) {
                onPeerMessage(userId, text);
            }

            @Override
            public void onUnavailable(String reason) {
                nearbyStatus.setText(R.string.nb_status_unavailable);
            }
        });
        link.startAdvertising();
        link.startDiscovery();
    }

    private void stopLink() {
        if (link != null) {
            link.stop();
            link = null;
        }
        near.clear();
        connected.clear();
        places.clear();
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    /** LOC|<lugar> (dónde está) o MSG|<n> (mensaje rápido) de un amigo conectado. */
    private void onPeerMessage(String userId, String text) {
        if (userId == null || !friends.has(userId)) {
            return;
        }
        if (text.startsWith(NearbyLink.MSG_LOC)) {
            places.put(userId, text.substring(NearbyLink.MSG_LOC.length()).trim());
            adapter.notifyDataSetChanged();
        } else if (text.startsWith(NearbyLink.MSG_QUICK)) {
            String[] messages = getResources().getStringArray(R.array.nb_quick_messages);
            try {
                int n = Integer.parseInt(text.substring(NearbyLink.MSG_QUICK.length()).trim());
                if (n >= 0 && n < messages.length) {
                    String name = userId;
                    for (Friends.Card c : all) {
                        if (c.id.equals(userId)) {
                            name = c.name;
                        }
                    }
                    vibrate(300);
                    new AlertDialog.Builder(this)
                            .setTitle(name)
                            .setMessage(messages[n])
                            .setPositiveButton(R.string.ok, null)
                            .show();
                }
            } catch (NumberFormatException ignored) {
                // mensaje mal formado: se ignora
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NEARBY) {
            if (allGranted(grantResults)) {
                startLink();
            } else {
                nearbyStatus.setText(R.string.nb_status_off);
            }
        }
    }

    // ------------------------------------------------------------------ Ficha del amigo

    private void show(final Friends.Card c) {
        final String endpoint = connected.get(c.id);
        String message = detailsOrEmpty(c, "\n");
        String state = stateText(c.id);
        if (!state.isEmpty()) {
            message = state + "\n\n" + message;
        }
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(c.name)
                .setMessage(message)
                .setPositiveButton(R.string.close, null)
                .setNegativeButton(R.string.friend_remove, (d, w) -> confirmRemove(c));
        if (endpoint != null) {
            b.setNeutralButton(R.string.nb_actions, (d, w) -> actions(c, endpoint));
        }
        b.show();
    }

    /** Acciones con un amigo conectado: ir hasta donde está o mandarle un mensaje rápido. */
    private void actions(final Friends.Card c, final String endpoint) {
        final Content content = Content.get(this);
        final String place = places.get(c.id);
        final boolean canGo = content != null && place != null && !place.isEmpty()
                && content.place(place) != null;
        List<String> items = new ArrayList<>();
        if (canGo) {
            items.add(getString(R.string.nb_take_me, c.name, placeName(content, place)));
        }
        items.add(getString(R.string.nb_send_message));
        new AlertDialog.Builder(this)
                .setTitle(c.name)
                .setItems(items.toArray(new String[0]), (d, which) -> {
                    if (canGo && which == 0) {
                        openPlace(place);
                    } else {
                        chooseMessage(c, endpoint);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void chooseMessage(final Friends.Card c, final String endpoint) {
        final String[] messages = getResources().getStringArray(R.array.nb_quick_messages);
        new AlertDialog.Builder(this)
                .setTitle(R.string.nb_send_message)
                .setItems(messages, (d, which) -> {
                    if (link != null) {
                        link.send(endpoint, NearbyLink.MSG_QUICK + which);
                        toast(getString(R.string.nb_message_sent, c.name));
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private String detailsOrEmpty(Friends.Card c, String separator) {
        String details = Friends.summary(this, c, separator);
        return details.isEmpty() ? getString(R.string.friend_only_name) : details;
    }

    private void confirmRemove(final Friends.Card c) {
        new AlertDialog.Builder(this)
                .setMessage(getString(R.string.friend_remove_confirm, c.name))
                .setPositiveButton(R.string.friend_remove, (d, w) -> {
                    friends.remove(c.id);
                    refresh();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }
}
