package ec.becas.auto;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Modo conduccion: con el auto en marcha, en su pantalla solo quedan mapas y musica (y el menu de
 * inicio). La velocidad sale del GPS del celular y no se guarda ni se envia: la app no pide
 * INTERNET. Sin permiso o con la ubicacion apagada no se puede saber si el auto se mueve, asi que
 * se trata como si estuviera en marcha. Si hay permiso pero aun no hay senal (un garaje), se
 * trata como detenido.
 */
final class MotionGuard {
    private static final String TAG = "AnyAuto";
    // 8 km/h para bloquear; por debajo de 3 km/h durante 3 s para soltar (un semaforo si, un
    // salto del GPS no)
    private static final float GO = 8 / 3.6f, STOP = 3 / 3.6f;
    private static final long STOP_MS = 3000;

    private static final CopyOnWriteArrayList<Runnable> users = new CopyOnWriteArrayList<>();
    private static Context app;
    private static boolean listening;
    private static volatile boolean moving;
    private static long slowSince;
    private static Location before;

    private MotionGuard() {
    }

    // metodos escritos uno a uno: en Android 10 los de estado no tienen version por defecto
    private static final LocationListener gps = new LocationListener() {
        @Override
        public void onLocationChanged(Location l) {
            fix(l);
        }

        @Override
        public void onProviderEnabled(String provider) {
            changed();
        }

        @Override
        public void onProviderDisabled(String provider) {
            changed();
        }

        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }
    };

    /** El auto muestra BecasAuto (hilo principal). */
    static void start(Context c, Runnable onChange) {
        app = c.getApplicationContext();
        users.addIfAbsent(onChange);
        listen();
    }

    static void stop(Runnable onChange) {
        users.remove(onChange);
        if (!users.isEmpty() || !listening) return;
        LocationManager lm = app.getSystemService(LocationManager.class);
        if (lm != null) lm.removeUpdates(gps);
        listening = false;
        moving = false;
        before = null;
    }

    private static void listen() {
        if (listening || app == null || users.isEmpty() || !allowed(app)) return;
        LocationManager lm = app.getSystemService(LocationManager.class);
        if (lm == null) return;
        try {
            lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, gps, Looper.getMainLooper());
            listening = true;
        } catch (SecurityException | IllegalArgumentException e) {
            Log.w(TAG, "sin velocidad del GPS", e);
        }
    }

    private static void fix(Location l) {
        float v;
        if (l.hasSpeed()) {
            v = l.getSpeed();
        } else if (before != null && l.getElapsedRealtimeNanos() > before.getElapsedRealtimeNanos()) {
            v = before.distanceTo(l) / ((l.getElapsedRealtimeNanos() - before.getElapsedRealtimeNanos()) / 1e9f);
        } else {
            v = 0;
        }
        before = l;
        long now = SystemClock.elapsedRealtime();
        if (v >= GO) {
            slowSince = 0;
            set(true);
        } else if (v < STOP) {
            if (slowSince == 0) slowSince = now;
            if (now - slowSince >= STOP_MS) set(false);
        } else {
            slowSince = 0;
        }
    }

    private static void set(boolean m) {
        if (moving == m) return;
        moving = m;
        Log.i(TAG, m ? "auto en marcha" : "auto detenido");
        changed();
    }

    private static void changed() {
        for (Runnable r : users) r.run();
    }

    static boolean moving() {
        return moving;
    }

    /** Por que esta app no se muestra ahora en el auto, o null si se puede. */
    static String blocks(Context c, ComponentName cn) {
        if (cn == null || c.getPackageName().equals(cn.getPackageName())) return null;
        int kind = Apps.kind(c, cn.getPackageName());
        if (kind == Apps.MAPS || kind == Apps.MUSIC) return null;
        if (!allowed(c)) return "En el celular, abre BecasAuto y permite la ubicación todo el tiempo.";
        LocationManager lm = c.getSystemService(LocationManager.class);
        if (lm == null || !lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) return "Enciende la ubicación del celular.";
        return moving ? "Con el auto en marcha solo quedan mapas y música." : null;
    }

    static boolean preciseAllowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** En el auto la app no esta en la pantalla del celular: hace falta «todo el tiempo». */
    static boolean allowed(Context c) {
        return preciseAllowed(c) && c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Android pide los dos permisos por separado: primero la precisa, luego «todo el tiempo». */
    static void request(Activity a) {
        a.requestPermissions(preciseAllowed(a)
                ? new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION}
                : new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 7);
    }
}
