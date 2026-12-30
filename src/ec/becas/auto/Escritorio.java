package ec.becas.auto;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Base64;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;

import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * BecasAuto en una computadora: el navegador abre la direccion del celular, escribe el PIN y
 * recibe la pantalla virtual en video H.264 por WebSocket; el raton y el teclado vuelven por el
 * mismo camino. No instala nada en la computadora. Una sola a la vez.
 *
 * <p>Seguridad: solo atiende la red local, el PIN cambia cada vez que se enciende (y tras cinco
 * errores), y se comprueba el origen de la pagina. El trafico va sin cifrar dentro del WiFi.
 */
public final class Escritorio extends Service {
    private static final String TAG = "BecasAuto.pc", CHANNEL = "pantalla", STOP = "parar";
    static final int PORT = 8765;
    private static final int ID = 61, MAX_QUEUE = 45, MAX_FRAME = 16 * 1024;

    private static volatile Escritorio running;
    private static volatile String pin = "";
    private static volatile boolean connected;
    private static volatile Runnable listener;

    private volatile ServerSocket server;
    private volatile Session session;
    private int misses;
    private long lockedUntil;
    private PowerManager.WakeLock cpu;
    private WifiManager.WifiLock wifi;

    static void begin(Context c) {
        c.startForegroundService(new Intent(c, Escritorio.class));
    }

    static void end(Context c) {
        c.stopService(new Intent(c, Escritorio.class));
    }

    static boolean on() {
        return running != null;
    }

    static boolean connected() {
        return connected;
    }

    static String pin() {
        return pin;
    }

    /** La computadora ofrece la web oficial del servicio, que alli si se ve. */
    static void protectedApp(String name, String pkg) {
        Escritorio e = running;
        Session s = e == null ? null : e.session;
        if (s == null) return;
        String web = pkg.contains("disney") ? "https://www.disneyplus.com" : pkg.contains("netflix") ? "https://www.netflix.com"
                : pkg.contains("avod") ? "https://www.primevideo.com" : pkg.contains("hbo") || pkg.contains("wbd") ? "https://www.hbomax.com"
                : pkg.contains("crunchyroll") ? "https://www.crunchyroll.com" : pkg.contains("paramount") ? "https://www.paramountplus.com"
                : pkg.contains("atve") ? "https://tv.apple.com" : "";
        new Thread(() -> {
            try {
                s.say(new JSONObject().put("protegida", name).put("web", web));
            } catch (IOException | org.json.JSONException x) {
                s.close();
            }
        }, "becasauto-aviso").start();
    }

    /** Avisa (en el hilo que sea) cuando algo de lo anterior cambia. */
    static void listen(Runnable r) {
        listener = r;
    }

    private static void changed() {
        Runnable r = listener;
        if (r != null) r.run();
    }

    /** http://192.168…:8765, o null sin red local. */
    static String address() {
        InetAddress best = null;
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!n.isUp() || n.isLoopback()) continue;
                String name = n.getName();
                boolean lan = name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("eth");
                for (InetAddress a : Collections.list(n.getInetAddresses())) {
                    if (a instanceof Inet4Address && a.isSiteLocalAddress() && (lan || best == null)) {
                        if (lan) best = a;
                    }
                }
            }
        } catch (IOException e) {
            return null;
        }
        return best == null ? null : "http://" + best.getHostAddress() + ":" + PORT;
    }

    @Override
    public void onCreate() {
        NotificationManager m = getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel(CHANNEL, "Pantalla en la computadora", NotificationManager.IMPORTANCE_LOW));
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, Pantallas.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 2, new Intent(this, Escritorio.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_car).setColor(0xFF7C3AED)
                .setContentTitle("BecasAuto en la computadora").setContentText("Tu computadora puede conectarse. Toca para ver el PIN.")
                .setContentIntent(open).setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Apagar", stop).build()).build();
        if (Build.VERSION.SDK_INT >= 34) startForeground(ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);
        else startForeground(ID, n);
        Shell.init(this);
        Shell.connect();
        cpu = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "BecasAuto:pc");
        wifi = getApplicationContext().getSystemService(WifiManager.class).createWifiLock(
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "BecasAuto:pc");
        newPin();
        running = this;
        new Thread(this::serve, "becasauto-pc").start();
        changed();
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && STOP.equals(i.getAction())) stopSelf();
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        running = null;
        ServerSocket s = server;
        try {
            if (s != null) s.close();
        } catch (IOException ignore) {
            // ya estaba cerrado
        }
        Session q = session;
        if (q != null) q.close();
        if (cpu.isHeld()) cpu.release();
        if (wifi.isHeld()) wifi.release();
        changed();
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }

    private void newPin() {
        pin = String.format(java.util.Locale.ROOT, "%06d", new SecureRandom().nextInt(1_000_000));
        misses = 0;
    }

    private synchronized String check(String given) {
        long now = SystemClock.elapsedRealtime();
        if (now < lockedUntil) return "Espera un momento y vuelve a intentar.";
        if (MessageDigest.isEqual(pin.getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8))) {
            misses = 0;
            return null;
        }
        if (++misses >= 5) {
            newPin();
            lockedUntil = now + 30_000;
            changed();
            return "Demasiados intentos. El PIN cambió: míralo en el celular.";
        }
        return "PIN incorrecto.";
    }

    // ------------------------------------------------------------------ servidor

    private void serve() {
        try (ServerSocket s = new ServerSocket(PORT)) {
            server = s;
            while (running == this) {
                Socket c = s.accept();
                InetAddress a = c.getInetAddress();
                if (!a.isSiteLocalAddress() && !a.isLoopbackAddress() && !a.isLinkLocalAddress()) {
                    c.close(); // nadie de fuera de la red local
                    continue;
                }
                new Thread(() -> handle(c), "becasauto-pc-cliente").start();
            }
        } catch (IOException e) {
            if (running == this) {
                Log.w(TAG, "el servidor se detuvo", e);
                stopSelf();
            }
        }
    }

    private void handle(Socket c) {
        try {
            c.setTcpNoDelay(true);
            c.setSendBufferSize(192 * 1024); // poco en camino: lo nuevo no espera detras de lo viejo
            c.setSoTimeout(15_000);
            InputStream in = new BufferedInputStream(c.getInputStream());
            String first = line(in);
            Map<String, String> h = new HashMap<>();
            for (String l; !(l = line(in)).isEmpty() && h.size() < 60; ) {
                int i = l.indexOf(':');
                if (i > 0) h.put(l.substring(0, i).trim().toLowerCase(java.util.Locale.ROOT), l.substring(i + 1).trim());
            }
            String[] p = first.split(" ");
            String path = p.length > 1 ? p[1].split("\\?")[0] : "", host = h.getOrDefault("host", "");
            // solo por direccion numerica: un nombre podria ser una pagina ajena apuntando aqui
            if (!p[0].equals("GET") || !host.matches("(\\d{1,3}(\\.\\d{1,3}){3}|localhost)(:\\d+)?")) {
                send(c, "403 Forbidden", "text/plain", new byte[0]);
            } else if (path.equals("/")) {
                send(c, "200 OK", "text/html; charset=utf-8", raw(R.raw.pc));
            } else if (path.equals("/jmuxer.js")) {
                send(c, "200 OK", "text/javascript", raw(R.raw.jmuxer));
            } else if (path.equals("/fondo.webp")) {
                send(c, "200 OK", "image/webp", raw(R.drawable.fondo_ciudad));
            } else if (path.equals("/auto.webp")) {
                send(c, "200 OK", "image/webp", raw(R.drawable.fondo_auto));
            } else if (path.equals("/ws") && h.containsKey("sec-websocket-key")
                    && ("http://" + host).equals(h.get("origin"))) {
                socket(c, in, h.get("sec-websocket-key"));
            } else {
                send(c, "404 Not Found", "text/plain", new byte[0]);
            }
        } catch (Exception e) {
            Log.d(TAG, "cliente: " + e);
        } finally {
            try {
                c.close();
            } catch (IOException ignore) {
                // ya estaba cerrado
            }
        }
    }

    private static String line(InputStream in) throws IOException {
        StringBuilder b = new StringBuilder();
        for (int c; (c = in.read()) != '\n'; ) {
            if (c < 0 || b.length() > 4096) throw new EOFException();
            if (c != '\r') b.append((char) c);
        }
        return b.toString();
    }

    private byte[] raw(int id) throws IOException {
        try (InputStream in = getResources().openRawResource(id)) {
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[16384];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            return o.toByteArray();
        }
    }

    private static void send(Socket c, String status, String type, byte[] body) throws IOException {
        OutputStream o = c.getOutputStream();
        o.write(("HTTP/1.1 " + status + "\r\nContent-Type: " + type + "\r\nContent-Length: " + body.length
                + "\r\nX-Frame-Options: DENY\r\nX-Content-Type-Options: nosniff\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII));
        o.write(body);
        o.flush();
    }

    private void socket(Socket c, InputStream in, String key) throws Exception {
        String accept = Base64.encodeToString(MessageDigest.getInstance("SHA-1").digest(
                (key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII)), Base64.NO_WRAP);
        OutputStream o = new BufferedOutputStream(c.getOutputStream(), 1 << 16);
        o.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: "
                + accept + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        o.flush();
        Session s = new Session(c, new DataInputStream(in), o);
        String hello = s.read();
        if (hello == null) return;
        JSONObject j = new JSONObject(hello);
        String bad = check(j.optString("pin"));
        if (bad != null) {
            Thread.sleep(600);
            s.say(new JSONObject().put("error", bad));
            return;
        }
        Session old = session;
        if (old != null) { // la ultima computadora manda; a la anterior se le dice, para que no insista
            Thread t = new Thread(() -> old.tell("error", "Se conectó otra pantalla."), "becasauto-aviso");
            t.start();
            t.join(400);
            old.close();
        }
        session = s;
        c.setSoTimeout(0);
        try {
            s.run(j.optInt("w", 1280), j.optInt("h", 720), j.optBoolean("sonido"));
        } finally {
            s.close();
        }
    }

    // ------------------------------------------------------------------ una computadora conectada

    private final class Session implements Shell.Listener {
        private final Socket socket;
        private final DataInputStream in;
        private final OutputStream out;
        private final ArrayBlockingQueue<byte[]> queue = new ArrayBlockingQueue<>(MAX_QUEUE);
        private volatile boolean closed;
        private MediaCodec codec;
        private Surface surface;
        private Mirror mirror;
        private int w, h;

        Session(Socket s, DataInputStream in, OutputStream out) {
            socket = s;
            this.in = in;
            this.out = out;
        }

        void run(int vw, int vh, boolean sound) throws Exception {
            // la forma de la ventana, a 1080 de alto como mucho y con lados multiplos de 16
            float aspect = Math.max(1f, Math.min(2.4f, vw / (float) Math.max(1, vh)));
            h = vh >= 1000 ? 1072 : 720;
            w = Math.min(1920, Math.round(h * aspect)) / 16 * 16;
            h = h / 16 * 16;
            if (!start(w, h)) {
                w = 1280;
                h = 720;
                if (!start(w, h)) {
                    say(new JSONObject().put("error", "Este celular no pudo crear el video."));
                    return;
                }
            }
            say(new JSONObject().put("ok", true).put("w", w).put("h", h));
            cpu.acquire(6 * 60 * 60 * 1000L);
            wifi.acquire();
            connected = true;
            changed();
            new Thread(this::encode, "becasauto-video").start();
            new Thread(this::write, "becasauto-envio").start();
            mirror = new Mirror(Escritorio.this, () -> { }, false);
            mirror.asDesk(false);
            mirror.surface(surface, w, h, Math.max(120, h * 160 / 660));
            if (sound) sound(true);
            Shell.addListener(this);
            tellMotor();
            for (String m; !closed && (m = read()) != null; ) {
                try {
                    input(new JSONObject(m));
                } catch (org.json.JSONException e) {
                    break;
                }
            }
        }

        private int cuts;
        private volatile boolean motorDown;

        /** Sin motor no hay imagen nueva: la computadora lo dice en vez de quedarse congelada. */
        @Override
        public void onShellChanged() {
            new Thread(this::tellMotor, "becasauto-aviso").start();
        }

        private void tellMotor() {
            // sin retener la sesion: si la red no responde, close() tiene que poder cortarla
            boolean down = !Shell.alive();
            if (closed || !down && !motorDown) return;
            motorDown = down;
            try {
                say(new JSONObject().put("motor", !down).put("texto", down ? Motor.whyOff(Escritorio.this) : ""));
            } catch (IOException | org.json.JSONException e) {
                close();
            }
        }

        void tell(String key, String text) {
            try {
                say(new JSONObject().put(key, text));
            } catch (IOException | org.json.JSONException e) {
                close();
            }
        }

        private void sync() {
            try {
                Bundle p = new Bundle();
                p.putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0);
                codec.setParameters(p);
            } catch (IllegalStateException e) {
                // se estaba cerrando
            }
        }

        private boolean start(int w, int h) {
            MediaFormat f = MediaFormat.createVideoFormat("video/avc", w, h);
            f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            f.setInteger(MediaFormat.KEY_BIT_RATE, w * h > 1_000_000 ? 8_000_000 : 5_000_000);
            f.setInteger(MediaFormat.KEY_FRAME_RATE, 60);
            f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 10);
            f.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000);
            f.setInteger(MediaFormat.KEY_PRIORITY, 0);
            f.setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0);
            if (Build.VERSION.SDK_INT >= 30) f.setInteger(MediaFormat.KEY_LOW_LATENCY, 1);
            MediaCodec c = null;
            try {
                c = MediaCodec.createEncoderByType("video/avc");
                c.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                surface = c.createInputSurface();
                c.start();
                codec = c;
                return true;
            } catch (Exception e) {
                Log.w(TAG, "video " + w + "x" + h, e);
                if (c != null) c.release();
                return false;
            }
        }

        /** Cada cuadro: 2 bytes con su duracion en ms y el H.264 (los clave llevan delante SPS y PPS). */
        private void encode() {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_DISPLAY);
            MediaCodec.BufferInfo b = new MediaCodec.BufferInfo();
            byte[] config = new byte[0];
            long last = 0;
            boolean waitKey = true;
            try {
                while (!closed) {
                    int i = codec.dequeueOutputBuffer(b, 100_000);
                    if (i < 0) continue;
                    ByteBuffer d = codec.getOutputBuffer(i);
                    d.position(b.offset).limit(b.offset + b.size);
                    boolean isConfig = (b.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                    boolean isKey = (b.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0;
                    if (isConfig) {
                        config = new byte[b.size];
                        d.get(config);
                    } else if (b.size > 0 && (isKey || !waitKey)) {
                        int ms = last == 0 ? 16 : (int) Math.max(1, Math.min(1000, (b.presentationTimeUs - last) / 1000));
                        last = b.presentationTimeUs;
                        int n = isKey ? config.length : 0;
                        byte[] m = new byte[2 + n + b.size];
                        m[0] = (byte) (ms >> 8);
                        m[1] = (byte) ms;
                        System.arraycopy(config, 0, m, 2, n);
                        d.get(m, 2 + n, b.size);
                        waitKey = false;
                        if (!queue.offer(m)) {
                            // la red no da abasto: se tira lo atrasado y se sigue desde un cuadro completo
                            queue.clear();
                            Log.i(TAG, "la red no da abasto: se saltan cuadros");
                            waitKey = true;
                            Bundle p = new Bundle();
                            p.putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0);
                            codec.setParameters(p);
                        }
                    }
                    codec.releaseOutputBuffer(i, false);
                }
            } catch (IllegalStateException e) {
                if (!closed) Log.w(TAG, "el video se corto", e);
            }
            close();
        }

        private void write() {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO);
            try {
                while (!closed) {
                    byte[] m = queue.poll(voice.isEmpty() ? 10 : 0, TimeUnit.MILLISECONDS);
                    sendVoice();
                    if (m == null) continue;
                    // un cuadro completo puede pesar cientos de KB: en trozos, con el sonido entre medio
                    int at = 2;
                    while (m.length - at > CHUNK) {
                        byte[] part = new byte[2 + CHUNK];
                        part[0] = 64;
                        System.arraycopy(m, at, part, 2, CHUNK);
                        at += CHUNK;
                        frame(2, part);
                        sendVoice();
                    }
                    if (at > 2) {
                        byte[] end = new byte[2 + m.length - at];
                        end[0] = m[0];
                        end[1] = m[1];
                        System.arraycopy(m, at, end, 2, m.length - at);
                        m = end;
                    }
                    frame(2, m);
                }
            } catch (IOException | InterruptedException e) {
                close();
            }
        }

        private static final int CHUNK = 16 * 1024;
        private final ArrayBlockingQueue<byte[]> voice = new ArrayBlockingQueue<>(25); // medio segundo

        private void sendVoice() throws IOException {
            for (byte[] v; (v = voice.poll()) != null; ) frame(2, v);
        }

        private volatile boolean soundOn;

        /** El sonido pasa a la computadora (y el celular calla) o vuelve al celular. */
        private void sound(boolean on) {
            if (on == soundOn) return;
            String r = "ok";
            IDisplayService s = Shell.service();
            try {
                if (s == null) {
                    r = "el motor está apagado";
                } else if (!on) {
                    s.audio(null);
                } else {
                    ParcelFileDescriptor[] p = ParcelFileDescriptor.createPipe();
                    r = s.audio(p[1]);
                    p[1].close();
                    if ("ok".equals(r)) new Thread(() -> listen(p[0]), "becasauto-sonido").start();
                    else p[0].close();
                }
            } catch (IOException | android.os.RemoteException e) {
                r = String.valueOf(e.getMessage());
            }
            soundOn = on && "ok".equals(r);
            try {
                JSONObject j = new JSONObject().put("sonido", soundOn);
                if (!"ok".equals(r)) j.put("aviso", "El sonido sigue en el celular: " + r);
                say(j);
            } catch (IOException | org.json.JSONException e) {
                close();
            }
        }

        /** Cada 20 ms de sonido: 0xFF, 0 y el PCM (el video nunca empieza por 0xFF). */
        private void listen(ParcelFileDescriptor p) {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO);
            try (DataInputStream d = new DataInputStream(new ParcelFileDescriptor.AutoCloseInputStream(p))) {
                while (!closed) {
                    byte[] m = new byte[2 + 3840];
                    m[0] = (byte) 0xFF;
                    d.readFully(m, 2, 3840);
                    while (!voice.offer(m)) voice.poll(); // la red se quedo atras: se tira lo mas viejo
                }
            } catch (IOException e) {
                // se apago el sonido o se fue la computadora
            }
        }

        private void input(JSONObject j) {
            Mirror m = mirror;
            float x = (float) j.optDouble("x", 0) * w, y = (float) j.optDouble("y", 0) * h;
            switch (j.optString("t")) {
                case "d":
                    m.deskTouch(MotionEvent.ACTION_DOWN, x, y);
                    break;
                case "m":
                    m.deskTouch(MotionEvent.ACTION_MOVE, x, y);
                    break;
                case "u":
                    m.deskTouch(MotionEvent.ACTION_UP, x, y);
                    break;
                case "r":
                    m.deskWheel(x, y, clampf(j.optDouble("v", 0)), clampf(j.optDouble("h", 0)));
                    break;
                case "c":
                    m.deskText(j.optString("s"));
                    break;
                case "k": {
                    int k = key(j.optString("s"));
                    if (k != 0) m.deskKey(k);
                    break;
                }
                case "sonido":
                    sound(j.optBoolean("on"));
                    break;
                case "p":
                    if (j.optInt("u") != cuts) {
                        cuts = j.optInt("u");
                        Log.i(TAG, "cortes de sonido en la computadora: " + cuts);
                    }
                    try {
                        say(new JSONObject().put("p", 1));
                    } catch (IOException | org.json.JSONException e) {
                        close();
                    }
                    break;
                case "clave":
                    sync();
                    m.redraw(); // con la pantalla quieta no saldria ningun cuadro
                    break;
                case "inicio":
                    m.openHome();
                    break;
                default:
            }
        }

        private float clampf(double v) {
            return (float) Math.max(-6, Math.min(6, v));
        }

        private int key(String s) {
            switch (s) {
                case "Enter":
                    return KeyEvent.KEYCODE_ENTER;
                case "Backspace":
                    return KeyEvent.KEYCODE_DEL;
                case "Delete":
                    return KeyEvent.KEYCODE_FORWARD_DEL;
                case "Tab":
                    return KeyEvent.KEYCODE_TAB;
                case "Escape":
                    return KeyEvent.KEYCODE_BACK;
                case "ArrowUp":
                    return KeyEvent.KEYCODE_DPAD_UP;
                case "ArrowDown":
                    return KeyEvent.KEYCODE_DPAD_DOWN;
                case "ArrowLeft":
                    return KeyEvent.KEYCODE_DPAD_LEFT;
                case "ArrowRight":
                    return KeyEvent.KEYCODE_DPAD_RIGHT;
                case "Home":
                    return KeyEvent.KEYCODE_MOVE_HOME;
                case "End":
                    return KeyEvent.KEYCODE_MOVE_END;
                case "PageUp":
                    return KeyEvent.KEYCODE_PAGE_UP;
                case "PageDown":
                    return KeyEvent.KEYCODE_PAGE_DOWN;
                default:
                    return 0;
            }
        }

        // -------------------------------------------------------------- WebSocket (RFC 6455)

        void say(JSONObject j) throws IOException {
            frame(1, j.toString().getBytes(StandardCharsets.UTF_8));
        }

        private void frame(int op, byte[] d) throws IOException {
            synchronized (out) {
                out.write(0x80 | op);
                if (d.length < 126) {
                    out.write(d.length);
                } else if (d.length < 65536) {
                    out.write(126);
                    out.write(d.length >> 8);
                    out.write(d.length);
                } else {
                    out.write(127);
                    for (int s = 56; s >= 0; s -= 8) out.write((int) ((long) d.length >> s));
                }
                out.write(d);
                out.flush();
            }
        }

        /** El siguiente mensaje de texto, o null cuando se cierra. */
        String read() throws IOException {
            while (true) {
                int a, b;
                try {
                    a = in.readUnsignedByte();
                    b = in.readUnsignedByte();
                } catch (EOFException e) {
                    return null;
                }
                long n = b & 0x7F;
                if (n == 126) n = in.readUnsignedShort();
                else if (n == 127) n = in.readLong();
                if ((b & 0x80) == 0 || n < 0 || n > MAX_FRAME || (a & 0x80) == 0) return null;
                byte[] mask = new byte[4], d = new byte[(int) n];
                in.readFully(mask);
                in.readFully(d);
                for (int i = 0; i < d.length; i++) d[i] ^= mask[i & 3];
                int op = a & 0xF;
                if (op == 1) return new String(d, StandardCharsets.UTF_8);
                if (op == 8) return null;
                if (op == 9) frame(10, d);
            }
        }

        synchronized void close() {
            Shell.removeListener(this);
            if (closed) return;
            closed = true;
            try {
                socket.close();
            } catch (IOException ignore) {
                // ya estaba cerrado
            }
            if (session == this) session = null;
            if (soundOn) {
                soundOn = false;
                IDisplayService s = Shell.service();
                try {
                    if (s != null) s.audio(null);
                } catch (android.os.RemoteException ignore) {
                    // sin motor, el sonido ya volvio al celular
                }
            }
            Mirror m = mirror;
            if (m != null) {
                m.surfaceGone();
                m.release();
            }
            if (codec != null) {
                try {
                    codec.stop();
                } catch (IllegalStateException ignore) {
                    // ya se habia detenido
                }
                codec.release();
                if (surface != null) surface.release();
                if (session == null) {
                    connected = false;
                    if (cpu.isHeld()) cpu.release();
                    if (wifi.isHeld()) wifi.release();
                }
            }
            changed();
        }
    }
}
