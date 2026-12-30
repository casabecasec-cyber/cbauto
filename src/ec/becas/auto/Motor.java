package ec.becas.auto;

import android.Manifest;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;

import org.lsposed.hiddenapibypass.HiddenApiBypass;

import java.io.InputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import io.github.muntashirakon.adb.AdbPairingRequiredException;
import io.github.muntashirakon.adb.AdbStream;
import io.github.muntashirakon.adb.android.AdbMdns;

/**
 * El motor propio (hace lo que hacia Shizuku, solo para BecasAuto): el celular se conecta consigo
 * mismo por Depuracion inalambrica (Android 11+), arranca {@link MotorMain} con los permisos del
 * usuario shell y corta la conexion. Solo habla con 127.0.0.1.
 *
 * <p>El primer arranque concede WRITE_SECURE_SETTINGS a la app; desde entonces ella enciende la
 * depuracion inalambrica el momento justo para volver a arrancar tras un reinicio ({@link Reinicio})
 * y la apaga si estaba apagada.
 */
final class Motor {
    private static final String TAG = "BecasAuto.motor";
    static final String NAME = "becasauto_motor";
    private static final String LOCAL = "127.0.0.1", WIFI_DEBUG = "adb_wifi_enabled", PAIRED = "motor_emparejado";

    private static volatile boolean starting, looking;
    private static volatile String error;
    private static volatile long lastTry;
    private static boolean exempt;

    private Motor() {
    }

    static boolean supported() {
        return Build.VERSION.SDK_INT >= 30;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("motor", Context.MODE_PRIVATE);
    }

    static boolean paired(Context c) {
        return prefs(c).getBoolean(PAIRED, false);
    }

    static boolean starting() {
        return starting;
    }

    /** Por que no arranco la ultima vez, o null. */
    static String error() {
        return error;
    }

    /** Puede encender la depuracion inalambrica sin ayuda. */
    static boolean alone(Context c) {
        return c.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED;
    }

    private static boolean wifi(Context c) {
        WifiManager w = c.getApplicationContext().getSystemService(WifiManager.class);
        return w != null && w.isWifiEnabled();
    }

    static boolean debugOn(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), WIFI_DEBUG, 0) == 1;
    }

    /** El TLS del emparejamiento usa una funcion de Conscrypt que Android marca como interna. */
    private static synchronized void exempt() {
        if (exempt) return;
        exempt = HiddenApiBypass.addHiddenApiExemptions("Lcom/android/org/conscrypt/");
    }

    /** Con el codigo de seis digitos (hilo de trabajo). */
    static void pair(Context c, int port, String code) throws Exception {
        exempt();
        new Enlace(c).pair(LOCAL, port, code);
        prefs(c).edit().putBoolean(PAIRED, true).apply();
    }

    /** Si puede hacerlo solo, arranca; a lo sumo una vez por minuto. */
    static void revive(Context c) {
        if (!supported() || !paired(c) || !alone(c) || starting) return;
        if (lastTry != 0 && SystemClock.elapsedRealtime() - lastTry < 60_000) return;
        synchronized (Motor.class) {
            if (looking) return;
            looking = true;
        }
        Context app = c.getApplicationContext();
        new Thread(() -> {
            try {
                // un motor que ya corre se presenta solo en unos dos segundos: primero se le espera
                if (!Shell.await(5)) start(app);
            } catch (InterruptedException ignore) {
                Thread.currentThread().interrupt();
            } finally {
                looking = false;
            }
        }, "becasauto-revivir").start();
    }

    static void startAsync(Context c) {
        new Thread(() -> start(c), "becasauto-motor").start();
    }

    /** Arranca el motor (hilo de trabajo); true cuando ya entrego su binder. */
    static boolean start(Context context) {
        Context c = context.getApplicationContext();
        synchronized (Motor.class) {
            if (starting) return false;
            starting = true;
        }
        lastTry = SystemClock.elapsedRealtime();
        error = null;
        Shell.poke();
        boolean weTurnedItOn = false;
        ContentResolver cr = c.getContentResolver();
        try {
            if (Shell.alive()) return true;
            if (!debugOn(c)) {
                if (!wifi(c)) throw new Failure("Conéctate a una red WiFi y vuelve a intentar.");
                if (!alone(c)) throw new Failure("Enciende Depuración inalámbrica y vuelve a intentar.");
                // la depuracion USB primero: si las dos quedan apagadas, Android cierra el motor
                Settings.Global.putInt(cr, Settings.Global.ADB_ENABLED, 1);
                Settings.Global.putInt(cr, WIFI_DEBUG, 1);
                weTurnedItOn = true;
            }
            Enlace adb = connect(c);
            try {
                if (!alone(c)) {
                    run(adb, "pm grant " + c.getPackageName() + " android.permission.WRITE_SECURE_SETTINGS");
                }
                if (alone(c)) {
                    // que el emparejamiento no caduque a los siete dias
                    Settings.Global.putLong(cr, "adb_allowed_connection_time", 0L);
                    if (!usbDebug(c)) {
                        // El motor es hijo de adbd: si al perder el WiFi no queda la depuracion USB, Android
                        // cierra adbd y al motor con el. Y encenderla reinicia adbd: va ANTES de arrancarlo.
                        adb.disconnect();
                        Settings.Global.putInt(cr, Settings.Global.ADB_ENABLED, 1);
                        Thread.sleep(3500);
                        if (!debugOn(c)) Settings.Global.putInt(cr, WIFI_DEBUG, 1);
                        adb = connect(c);
                    }
                }
                String out = run(adb, command(c.getPackageCodePath()));
                if (!out.trim().isEmpty()) Log.i(TAG, out.trim());
            } finally {
                adb.disconnect();
            }
            if (!Shell.await(15)) throw new Failure("El motor no respondió. Vuelve a intentar.");
            return true;
        } catch (Failure e) {
            error = e.getMessage();
        } catch (Throwable t) {
            Log.w(TAG, "no arranco", t);
            error = "No se pudo arrancar (" + t.getClass().getSimpleName() + ").";
        } finally {
            // sin la depuracion USB, apagar la inalambrica apagaria tambien el motor
            if (weTurnedItOn && usbDebug(c)) {
                try {
                    Settings.Global.putInt(cr, WIFI_DEBUG, 0);
                } catch (RuntimeException e) {
                    Log.w(TAG, "la depuracion inalambrica quedo encendida", e);
                }
            }
            starting = false;
            Shell.poke();
        }
        return false;
    }

    /**
     * La orden que deja el motor corriendo por su cuenta: setsid lo separa de la conexion, que se
     * cierra enseguida. La ruta es la de esta misma app.
     */
    static String command(String apk) {
        if (!apk.startsWith("/data/app/") || apk.contains("'")) throw new IllegalArgumentException(apk);
        // al cerrarse la conexion llega un SIGHUP: se ignora, y la pausa le da tiempo a setsid
        return "trap '' HUP; CLASSPATH='" + apk + "' setsid app_process /system/bin --nice-name=" + NAME + " "
                + MotorMain.class.getName() + " </dev/null >/dev/null 2>&1 & sleep 2";
    }

    /** Lo que la persona puede hacer cuando el motor no esta. */
    static String whyOff(Context c) {
        if (starting) return "Se está encendiendo otra vez. Espera unos segundos.";
        if (!usbDebug(c) && !debugOn(c)) {
            return "El celular apagó la depuración" + ("samsung".equalsIgnoreCase(android.os.Build.MANUFACTURER)
                    ? ": suele ser el Bloqueador automático, que se vuelve a activar solo a los 30 minutos. En Ajustes → "
                    + "Seguridad y privacidad → Bloqueador automático, apaga «Activar automáticamente» y el Bloqueador. Luego "
                    : ". Para seguir, ") + (alone(c) ? "abre BecasAuto con WiFi: el motor arranca solo." : "abre BecasAuto y enciende el motor.");
        }
        return error != null ? error : "BecasAuto está intentando encenderlo de nuevo. Si tarda, ábrela en el celular.";
    }

    /** Con la depuracion USB encendida, el motor sigue vivo al salir del WiFi. */
    static boolean usbDebug(Context c) {
        return Settings.Global.getInt(c.getContentResolver(), Settings.Global.ADB_ENABLED, 0) == 1;
    }

    private static Enlace connect(Context c) throws Exception {
        int port = port(c, AdbMdns.SERVICE_TYPE_TLS_CONNECT, 15);
        if (port <= 0) throw new Failure("No se encontró la depuración inalámbrica. Revisa que esté encendida.");
        exempt();
        Enlace adb = new Enlace(c);
        adb.setTimeout(10, TimeUnit.SECONDS);
        try {
            if (!adb.connect(LOCAL, port)) throw new Failure("El celular no aceptó la conexión.");
        } catch (AdbPairingRequiredException e) {
            prefs(c).edit().putBoolean(PAIRED, false).apply();
            throw new Failure("El celular olvidó a BecasAuto. Hay que conectarla otra vez.");
        }
        return adb;
    }

    private static String run(Enlace adb, String cmd) throws Exception {
        StringBuilder out = new StringBuilder();
        try (AdbStream s = adb.openStream("shell:" + cmd); InputStream in = s.openInputStream()) {
            byte[] b = new byte[1024];
            int n;
            while (out.length() < 8192 && (n = in.read(b)) >= 0) out.append(new String(b, 0, n, "UTF-8"));
        } catch (java.io.IOException closed) {
            // el celular cierra el canal al terminar la orden
        }
        return out.toString();
    }

    /** El puerto que anuncia este mismo celular, o -1. */
    private static int port(Context c, String type, int seconds) throws InterruptedException {
        AtomicInteger port = new AtomicInteger(-1);
        CountDownLatch found = new CountDownLatch(1);
        AdbMdns mdns = new AdbMdns(c, type, (host, p) -> {
            if (p <= 0) return;
            port.set(p);
            found.countDown();
        });
        mdns.start();
        try {
            found.await(seconds, TimeUnit.SECONDS);
        } finally {
            mdns.stop();
        }
        return port.get();
    }

    /** Un problema con su arreglo, para mostrar tal cual. */
    private static final class Failure extends Exception {
        Failure(String m) {
            super(m);
        }
    }
}
