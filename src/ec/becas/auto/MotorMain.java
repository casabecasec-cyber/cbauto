package ec.becas.auto;

import android.app.ActivityManager;
import android.content.AttributionSource;
import android.net.LocalServerSocket;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.List;

/**
 * El proceso del motor, con los permisos del usuario shell (uid 2000): crea el
 * {@link DisplayService} y se lo entrega a BecasAuto por {@link MotorProvider}. Si la app se
 * cierra, suelta la pantalla y espera a que vuelva a abrirse para entregarselo de nuevo; asi
 * sigue vivo hasta que se reinicia el celular.
 */
public final class MotorMain {
    private static final String TAG = "BecasAuto.motor";
    private static final String APP = "ec.becas.auto", SHELL = "com.android.shell";
    private static final long LOOK_MS = 2000;

    private static Handler main;
    private static DisplayService service;
    private static LocalServerSocket lock; // vivo mientras viva el proceso: solo hay un motor
    private static volatile boolean delivered;

    private MotorMain() {
    }

    public static void main(String[] args) {
        try {
            if (!only()) {
                Log.i(TAG, "ya hay un motor");
                System.exit(0);
            }
            Looper.prepareMainLooper();
            main = new Handler(Looper.getMainLooper());
            service = new DisplayService();
            service.onClientGone(() -> {
                delivered = false;
                main.postDelayed(MotorMain::look, LOOK_MS);
            });
            Log.i(TAG, "en marcha, uid " + Process.myUid());
            main.post(MotorMain::look);
            Looper.loop();
        } catch (Throwable t) {
            Log.e(TAG, "el motor se detuvo", t);
        }
        System.exit(1);
    }

    /** Al actualizarse, el motor viejo arranca al nuevo y sale: se le espera un momento. */
    private static boolean only() {
        for (int i = 0; i < 25; i++) {
            try {
                lock = new LocalServerSocket(Motor.NAME);
                return true;
            } catch (IOException taken) {
                SystemClock.sleep(200);
            }
        }
        return false;
    }

    /** Entrega el binder si la app esta abierta; si no, vuelve a mirar en un rato. */
    private static void look() {
        if (delivered) return;
        try {
            if (appRunning() && deliver()) {
                delivered = true;
                return;
            }
        } catch (Throwable t) {
            Log.w(TAG, "sin entregar todavia: " + t);
        }
        main.postDelayed(MotorMain::look, LOOK_MS);
    }

    private static Object am() throws Exception {
        return ActivityManager.class.getMethod("getService").invoke(null);
    }

    private static boolean appRunning() throws Exception {
        Object am = am();
        List<?> l = (List<?>) am.getClass().getMethod("getRunningAppProcesses").invoke(am);
        if (l == null) return false;
        for (Object o : l) {
            if (APP.equals(((ActivityManager.RunningAppProcessInfo) o).processName)) return true;
        }
        return false;
    }

    /** ContentProvider.call desde el shell, como lo hace scrcpy: la firma cambia segun la version. */
    private static boolean deliver() throws Exception {
        Object am = am();
        IBinder token = new Binder();
        Object holder = am.getClass().getMethod("getContentProviderExternal", String.class, int.class, IBinder.class,
                String.class).invoke(am, MotorProvider.AUTHORITY, 0, token, null);
        if (holder == null) return false;
        try {
            Object provider = holder.getClass().getField("provider").get(holder);
            if (provider == null) return false;
            Bundle extras = new Bundle();
            extras.putBinder(MotorProvider.BINDER, service);
            Bundle r = null;
            for (Method m : provider.getClass().getMethods()) {
                if (!m.getName().equals("call")) continue;
                Class<?>[] p = m.getParameterTypes();
                Object[] a;
                if (Build.VERSION.SDK_INT >= 31 && p.length == 5 && p[0] == AttributionSource.class) {
                    a = new Object[]{new AttributionSource.Builder(Process.myUid()).setPackageName(SHELL).build(),
                            MotorProvider.AUTHORITY, MotorProvider.DELIVER, null, extras};
                } else if (p.length == 6 && p[0] == String.class) {
                    a = new Object[]{SHELL, null, MotorProvider.AUTHORITY, MotorProvider.DELIVER, null, extras};
                } else if (p.length == 5 && p[0] == String.class) {
                    a = new Object[]{SHELL, MotorProvider.AUTHORITY, MotorProvider.DELIVER, null, extras};
                } else {
                    continue;
                }
                m.setAccessible(true);
                r = (Bundle) m.invoke(provider, a);
                break;
            }
            return r != null && r.getBoolean(MotorProvider.OK);
        } finally {
            try {
                am.getClass().getMethod("removeContentProviderExternal", String.class, IBinder.class)
                        .invoke(am, MotorProvider.AUTHORITY, token);
            } catch (Throwable ignore) {
                // se libera al morir el token
            }
        }
    }
}
