package es.ugr.npi.etsiit;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;

/** Utilidades de red: la app funciona sin conexión, solo los enlaces web la necesitan. */
public final class NetUtil {
    private NetUtil() {
    }

    public static boolean isOnline(Context context) {
        ConnectivityManager cm =
                (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) {
            return false;
        }
        Network network = cm.getActiveNetwork();
        if (network == null) {
            return false;
        }
        NetworkCapabilities caps = cm.getNetworkCapabilities(network);
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }

    /** Abre una web en el navegador; si no hay Internet o no hay navegador, avisa al usuario. */
    public static void openUrl(BaseActivity activity, String url) {
        if (!isOnline(activity)) {
            activity.showError(R.string.error_title, activity.getString(R.string.error_no_internet));
            return;
        }
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (ActivityNotFoundException e) {
            activity.showError(R.string.error_title, activity.getString(R.string.error_no_browser));
        }
    }
}
