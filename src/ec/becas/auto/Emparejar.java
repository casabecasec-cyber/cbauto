package ec.becas.auto;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Log;

import io.github.muntashirakon.adb.android.AdbMdns;

/**
 * La conexion de la primera vez. El codigo de seis digitos sale en Ajustes y ese cuadro se cierra
 * al salir de ahi, asi que se escribe en una notificacion: por eso esto es un servicio.
 */
public final class Emparejar extends Service {
    private static final String TAG = "BecasAuto.motor", CHANNEL = "conexion", CODE = "codigo", PORT = "puerto";
    private static final String START = "buscar", REPLY = "codigo", STOP = "parar";
    private static final int ID = 31;
    private AdbMdns mdns;

    static void begin(Context c) {
        c.startForegroundService(new Intent(c, Emparejar.class).setAction(START));
    }

    @Override
    public void onCreate() {
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Conexión de BecasAuto",
                NotificationManager.IMPORTANCE_HIGH);
        ch.setSound(null, null);
        manager().createNotificationChannel(ch);
    }

    private NotificationManager manager() {
        return getSystemService(NotificationManager.class);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int startId) {
        String a = i == null ? STOP : i.getAction();
        if (REPLY.equals(a)) {
            foreground(note("Conectando…", "Espera un momento.").setProgress(0, 0, true).build());
            Bundle in = RemoteInput.getResultsFromIntent(i);
            CharSequence code = in == null ? null : in.getCharSequence(CODE);
            pair(i.getIntExtra(PORT, -1), code == null ? "" : code.toString().replaceAll("\\D", ""));
        } else if (START.equals(a)) {
            foreground(searching());
            search();
        } else {
            // startForegroundService exige pasar por aqui antes de salir
            foreground(searching());
            end();
        }
        return START_NOT_STICKY;
    }

    private void foreground(Notification n) {
        try {
            if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE);
            else startForeground(ID, n);
        } catch (RuntimeException e) {
            Log.w(TAG, "sin primer plano", e);
            manager().notify(ID, n);
        }
    }

    /** Android 14+: un servicio corto dura unos tres minutos. */
    @Override
    public void onTimeout(int startId) {
        end();
        manager().notify(ID, note("Se acabó el tiempo", "Abre BecasAuto y toca Conectar otra vez.").build());
    }

    private Notification searching() {
        return note("Buscando el código…", "En Depuración inalámbrica toca «Vincular dispositivo con código».")
                .addAction(new Notification.Action.Builder(null, "Cancelar", PendingIntent.getService(this, 1,
                        new Intent(this, Emparejar.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE)).build())
                .build();
    }

    private Notification.Builder note(String title, String text) {
        return new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_car).setColor(0xFF7C3AED)
                .setContentTitle(title).setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text)).setOnlyAlertOnce(false);
    }

    private void search() {
        if (mdns != null) return;
        mdns = new AdbMdns(this, AdbMdns.SERVICE_TYPE_TLS_PAIRING, (host, port) -> {
            if (port > 0) ask(port, null);
        });
        mdns.start();
    }

    /** El cuadro del codigo esta abierto: la notificacion pide los seis digitos. */
    private void ask(int port, String again) {
        PendingIntent send = PendingIntent.getForegroundService(this, 2,
                new Intent(this, Emparejar.class).setAction(REPLY).putExtra(PORT, port),
                PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0));
        manager().notify(ID, note(again != null ? again : "Escribe el código aquí",
                "Despliega esta notificación y toca «Escribir código». Son los seis números de Ajustes: no cierres ese cuadro.")
                .addAction(new Notification.Action.Builder(null, "Escribir código", send)
                        .addRemoteInput(new RemoteInput.Builder(CODE).setLabel("Seis números").build()).build())
                .build());
    }

    private void pair(int port, String code) {
        if (port <= 0 || code.length() != 6) {
            search();
            if (port > 0) ask(port, "Deben ser seis números");
            return;
        }
        new Thread(() -> {
            try {
                Motor.pair(this, port, code);
            } catch (Throwable t) {
                Log.w(TAG, "no se emparejo", t);
                manager().notify(ID, note("No se pudo conectar", "Revisa el código: cambia cada vez que abres el cuadro. "
                        + "Vuelve a BecasAuto y toca Conectar.").build());
                finish(false);
                return;
            }
            boolean ok = Motor.start(this);
            manager().notify(ID, note(ok ? "¡BecasAuto conectada!" : "Vinculada, falta iniciar",
                    ok ? "Vuelve a BecasAuto para terminar." : String.valueOf(Motor.error())).build());
            finish(true);
        }, "becasauto-codigo").start();
    }

    private void finish(boolean ok) {
        stopSearch();
        stopForeground(STOP_FOREGROUND_DETACH);
        stopSelf();
    }

    private void end() {
        stopSearch();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    private void stopSearch() {
        AdbMdns m = mdns;
        mdns = null;
        if (m != null) m.stop();
    }

    @Override
    public void onDestroy() {
        stopSearch();
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}
