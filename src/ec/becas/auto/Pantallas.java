package ec.becas.auto;

import android.app.ActionBar;
import android.app.Activity;
import android.app.Presentation;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * BecasAuto fuera del auto: en una computadora, por el navegador ({@link Escritorio}), o en un
 * monitor o televisor inalambrico (Miracast) o por cable. Con un monitor, esta pantalla se
 * convierte en el control: un panel tactil con botones.
 */
public final class Pantallas extends Activity implements DisplayManager.DisplayListener {
    private final Handler main = new Handler(Looper.getMainLooper());
    private DisplayManager dm;
    private Screen screen;
    private boolean closedByUser;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Shell.init(this);
        setTitle("Computadora y monitor");
        ActionBar ab = getActionBar();
        if (ab != null) ab.setDisplayHomeAsUpEnabled(true);
        dm = getSystemService(DisplayManager.class);
    }

    @Override
    protected void onStart() {
        super.onStart();
        dm.registerDisplayListener(this, main);
        Escritorio.listen(() -> main.post(this::show));
        Shell.connect();
        look();
        findCast();
    }

    @Override
    protected void onStop() {
        Escritorio.listen(null);
        stopCast();
        dm.unregisterDisplayListener(this);
        if (screen != null) screen.dismiss();
        super.onStop();
    }

    // ------------------------------------------------------------------ Google Cast

    private static final String HOME = "com.google.android.apps.chromecast.app";
    private final java.util.Map<String, String> casts = new java.util.TreeMap<>();
    private android.net.nsd.NsdManager nsd;
    private android.net.nsd.NsdManager.DiscoveryListener castListener;

    /** Los monitores y televisores con Google Cast se anuncian en el WiFi con su nombre. */
    private void findCast() {
        nsd = getSystemService(android.net.nsd.NsdManager.class);
        castListener = new android.net.nsd.NsdManager.DiscoveryListener() {
            @Override
            public void onServiceFound(android.net.nsd.NsdServiceInfo i) {
                nsd.resolveService(i, new android.net.nsd.NsdManager.ResolveListener() {
                    @Override
                    public void onServiceResolved(android.net.nsd.NsdServiceInfo r) {
                        byte[] n = r.getAttributes().get("fn");
                        cast(i.getServiceName(), n == null ? i.getServiceName() : new String(n, java.nio.charset.StandardCharsets.UTF_8));
                    }

                    @Override
                    public void onResolveFailed(android.net.nsd.NsdServiceInfo r, int e) {
                        cast(i.getServiceName(), i.getServiceName());
                    }
                });
            }

            @Override
            public void onServiceLost(android.net.nsd.NsdServiceInfo i) {
                cast(i.getServiceName(), null);
            }

            @Override
            public void onDiscoveryStarted(String t) {
            }

            @Override
            public void onDiscoveryStopped(String t) {
            }

            @Override
            public void onStartDiscoveryFailed(String t, int e) {
            }

            @Override
            public void onStopDiscoveryFailed(String t, int e) {
            }
        };
        try {
            nsd.discoverServices("_googlecast._tcp", android.net.nsd.NsdManager.PROTOCOL_DNS_SD, castListener);
        } catch (RuntimeException e) {
            castListener = null;
        }
    }

    private void cast(String id, String name) {
        main.post(() -> {
            if (name == null) casts.remove(id);
            else casts.put(id, name);
            if (screen == null) show();
        });
    }

    private void stopCast() {
        if (castListener == null) return;
        try {
            nsd.stopServiceDiscovery(castListener);
        } catch (RuntimeException ignore) {
            // no habia empezado
        }
        castListener = null;
    }

    private void home() {
        Intent i = getPackageManager().getLaunchIntentForPackage(HOME);
        if (i == null) i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://play.google.com/store/apps/details?id=" + HOME));
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            android.widget.Toast.makeText(this, "Instala Google Home desde Play Store.", android.widget.Toast.LENGTH_LONG).show();
        }
    }

    private void castBox(LinearLayout col) {
        String found = casts.isEmpty()
                ? "Todavía no encuentro ninguno. Conecta el monitor, desde su menú, al mismo WiFi que este celular y activa Google Cast. Las redes de invitados suelen impedirlo."
                : "Encontrado: " + String.join(", ", new java.util.TreeSet<>(casts.values())) + ".";
        LinearLayout b = box(col, "Monitor o televisor con Google Cast", found
                + "\n\n1. Toca Transmitir: en Google Home elige tu pantalla y «Transmitir pantalla».\n2. Vuelve aquí y toca Pantalla completa. En el monitor verás solo BecasAuto y lo manejas tocando el celular.",
                "1. Transmitir", v -> home());
        Button f = Ui.filled(this, "2. Pantalla completa");
        f.setEnabled(Shell.state() == Shell.State.READY && !Mirror.carShowing());
        f.setAlpha(f.isEnabled() ? 1 : .4f);
        f.setOnClickListener(v -> startActivity(new Intent(this, Completa.class)));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
        p.gravity = Gravity.END;
        p.topMargin = dp(8);
        b.addView(f, p);
    }

    // ------------------------------------------------------------------ el monitor aparece o se va

    @Override
    public void onDisplayAdded(int id) {
        closedByUser = false;
        look();
    }

    @Override
    public void onDisplayRemoved(int id) {
        look();
    }

    @Override
    public void onDisplayChanged(int id) {
    }

    /** Una pantalla externa de verdad: la virtual de BecasAuto tambien se anuncia como tal. */
    private Display external() {
        for (Display d : dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION)) {
            if (!"AnyAuto".equals(d.getName()) && d.getDisplayId() != Display.DEFAULT_DISPLAY) return d;
        }
        return null;
    }

    private void look() {
        Display d = external();
        if (screen != null && (d == null || screen.getDisplay().getDisplayId() != d.getDisplayId())) screen.dismiss();
        if (d != null && screen == null && !closedByUser && Shell.state() == Shell.State.READY && !Mirror.carShowing()) {
            Screen s = new Screen(this, d);
            try {
                s.show();
                screen = s;
                s.setOnDismissListener(x -> {
                    if (screen == s) screen = null;
                    show();
                });
            } catch (WindowManager.InvalidDisplayException e) {
                // se desconecto justo ahora
            }
        }
        show();
    }

    // ------------------------------------------------------------------ lo que se ve en el celular

    private void show() {
        if (isDestroyed()) return;
        if (screen != null) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            setContentView(control());
            return;
        }
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(8), dp(16), dp(24));
        if (Shell.state() != Shell.State.READY) {
            box(col, "Primero conecta BecasAuto", "Completa el paso 1 en la pantalla principal.", null, null);
        } else if (Mirror.carShowing()) {
            box(col, "BecasAuto está en tu auto", "Se puede usar en una pantalla a la vez.", null, null);
        }
        String at = Escritorio.address();
        if (!Escritorio.on()) {
            box(col, "Computadora", "Funciona con cualquier computadora conectada a tu mismo WiFi. No hay que instalar nada: se abre en el navegador y usas el mouse y el teclado.",
                    "Encender", v -> {
                        Escritorio.begin(this);
                        main.postDelayed(this::show, 600);
                    });
        } else if (at == null) {
            box(col, "Computadora", "Conecta el celular a un WiFi, o enciende la zona WiFi del celular y une la computadora a ella.", "Apagar", v -> off());
        } else {
            LinearLayout b = box(col, Escritorio.connected() ? "Computadora conectada" : "Computadora: lista para conectar",
                    "1. En la computadora abre el navegador y escribe esta dirección:", "Apagar", v -> off());
            big(b, at, 22, 2);
            TextView t = Ui.text(this, "2. Escribe este PIN:", 14, false, Ui.text2(this));
            t.setPadding(0, dp(8), 0, 0);
            b.addView(t, 4);
            big(b, Escritorio.pin(), 34, 5);
            TextView n = Ui.text(this, "En la computadora eliges si el sonido sale ahí o en el celular. En algunos celulares la pantalla se apaga mientras tanto: es normal. Úsalo solo en un WiFi de confianza.", 13, false, Ui.text2(this));
            n.setPadding(0, dp(8), 0, 0);
            b.addView(n, 6);
        }
        castBox(col);
        box(col, "Monitor o televisor con Miracast", "Para pantallas con Miracast (también llamado Screen Mirroring o Proyección inalámbrica). "
                        + "Toca Buscar, elige tu pantalla y vuelve aquí: el celular se convierte en el control.\n\n"
                        + "En una computadora con Windows, abre antes «Proyectar en este equipo».\n\n"
                        + "Algunos celulares, como los Pixel, no traen Miracast. También sirve un cable USB-C a HDMI si tu celular lo admite.",
                "Buscar", v -> cast());
        if (closedByUser && external() != null) {
            box(col, "Hay una pantalla conectada", external().getName(), "Usarla", v -> {
                closedByUser = false;
                look();
            });
        }
        ScrollView s = new ScrollView(this);
        s.addView(col);
        insets(s);
        setContentView(s);
    }

    private void off() {
        Escritorio.end(this);
        main.postDelayed(this::show, 300);
    }

    private void cast() {
        for (String a : new String[]{"android.settings.CAST_SETTINGS", "android.settings.WIFI_DISPLAY_SETTINGS"}) {
            try {
                startActivity(new Intent(a));
                return;
            } catch (ActivityNotFoundException | SecurityException e) {
                // el siguiente nombre
            }
        }
        android.widget.Toast.makeText(this, "Búscalo en los ajustes rápidos: Smart View, Transmitir o Proyectar pantalla.",
                android.widget.Toast.LENGTH_LONG).show();
    }

    private LinearLayout box(LinearLayout col, String title, String text, String action, View.OnClickListener l) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(18), dp(18), dp(12));
        c.setBackground(Ui.round(Ui.card(this), dp(20)));
        c.addView(Ui.text(this, title, 18, true, Ui.text(this)));
        TextView t = Ui.text(this, text, 14, false, Ui.text2(this));
        t.setPadding(0, dp(6), 0, dp(6));
        c.addView(t);
        if (action != null) {
            Button b = Ui.filled(this, action);
            b.setOnClickListener(l);
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
            bp.gravity = Gravity.END;
            bp.topMargin = dp(8);
            c.addView(b, bp);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        col.addView(c, lp);
        return c;
    }

    private void big(LinearLayout b, String s, int sp, int at) {
        TextView t = Ui.text(this, s, sp, true, Ui.accent(this));
        t.setTextIsSelectable(true);
        if (sp > 30) t.setLetterSpacing(.18f);
        b.addView(t, at);
    }

    // ------------------------------------------------------------------ el celular como control

    private View control() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(8), dp(16), dp(16));
        TextView t = Ui.text(this, "En " + screen.getDisplay().getName(), 16, true, Ui.text(this));
        t.setPadding(0, dp(8), 0, dp(8));
        col.addView(t);
        TextView pad = Ui.text(this, "Desliza para mover el puntero\nToca para hacer clic\nMantén y arrastra\nDos dedos para desplazar", 15, false, 0xFFE9D5FF);
        pad.setGravity(Gravity.CENTER);
        pad.setBackground(Ui.gradient(new int[]{0xFF2E1065, 0xFF1E1B4B, 0xFF0E3A52}, dp(28)));
        pad.setOnTouchListener(new Pad());
        col.addView(pad, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout row = new LinearLayout(this);
        button(row, "Atrás", v -> screen.mirror.back());
        button(row, "Inicio", v -> screen.mirror.openHome());
        button(row, "Teclado", v -> screen.mirror.toggleKeyboard(r -> {
            String m = Mirror.keyboardMessage(r);
            if (m != null) android.widget.Toast.makeText(this, m, android.widget.Toast.LENGTH_SHORT).show();
        }));
        button(row, "Cerrar", v -> {
            closedByUser = true;
            screen.dismiss();
        });
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        rp.topMargin = dp(12);
        col.addView(row, rp);
        insets(col);
        return col;
    }

    private void button(LinearLayout row, String s, View.OnClickListener l) {
        Button b = Ui.textButton(this, s);
        b.setPadding(0, 0, 0, 0);
        b.setOnClickListener(v -> {
            if (screen != null) l.onClick(v);
        });
        row.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1));
    }

    private final class Pad implements View.OnTouchListener {
        private static final float SPEED = 1.7f;
        private float lx, ly, moved, wheel;
        private long at;
        private boolean two, drag;
        private final Runnable hold = () -> {
            if (screen == null || two || moved > dp(8)) return;
            drag = true;
            screen.press(MotionEvent.ACTION_DOWN);
        };

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            if (screen == null) return true;
            float x = e.getX(), y = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lx = x;
                    ly = y;
                    moved = wheel = 0;
                    two = drag = false;
                    at = e.getEventTime();
                    main.postDelayed(hold, 380);
                    break;
                case MotionEvent.ACTION_POINTER_DOWN:
                    two = true;
                    main.removeCallbacks(hold);
                    break;
                case MotionEvent.ACTION_MOVE: {
                    float dx = x - lx, dy = y - ly;
                    lx = x;
                    ly = y;
                    moved += Math.abs(dx) + Math.abs(dy);
                    if (two) {
                        wheel += dy / dp(28);
                        if (Math.abs(wheel) >= .5f) {
                            screen.wheel(wheel);
                            wheel = 0;
                        }
                    } else {
                        screen.move(dx * SPEED, dy * SPEED);
                        if (drag) screen.press(MotionEvent.ACTION_MOVE);
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    main.removeCallbacks(hold);
                    if (drag) {
                        screen.press(MotionEvent.ACTION_UP);
                    } else if (!two && moved < dp(10) && e.getEventTime() - at < 380) {
                        screen.press(MotionEvent.ACTION_DOWN);
                        screen.press(MotionEvent.ACTION_UP);
                    }
                    break;
                default:
            }
            return true;
        }
    }

    // ------------------------------------------------------------------ la pantalla externa

    private static final class Screen extends Presentation implements SurfaceHolder.Callback {
        private final Mirror mirror;
        private Cursor cursor;
        private float x = -1, y;

        Screen(Context c, Display d) {
            super(c, d);
            mirror = new Mirror(c, () -> { }, false);
            mirror.asDesk(true);
        }

        @Override
        protected void onCreate(Bundle b) {
            super.onCreate(b);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            FrameLayout f = new FrameLayout(getContext());
            SurfaceView v = new SurfaceView(getContext());
            v.getHolder().addCallback(this);
            f.addView(v);
            f.addView(cursor = new Cursor(getContext()));
            setContentView(f);
        }

        @Override
        protected void onStop() {
            mirror.release();
            super.onStop();
        }

        void move(float dx, float dy) {
            if (cursor.getWidth() == 0) return;
            x = Math.max(0, Math.min(cursor.getWidth() - 1, x + dx));
            y = Math.max(0, Math.min(cursor.getHeight() - 1, y + dy));
            cursor.at(x, y, cursor.down);
        }

        void press(int action) {
            cursor.at(x, y, action != MotionEvent.ACTION_UP);
            mirror.deskTouch(action, x, y);
        }

        void wheel(float v) {
            mirror.deskWheel(x, y, v, 0);
        }

        @Override
        public void surfaceCreated(SurfaceHolder h) {
        }

        @Override
        public void surfaceChanged(SurfaceHolder h, int f, int w, int height) {
            if (x < 0) {
                x = w / 2f;
                y = height / 2f;
                cursor.at(x, y, false);
            }
            mirror.surface(h.getSurface(), w, height, Math.max(120, height * 160 / 660));
        }

        @Override
        public void surfaceDestroyed(SurfaceHolder h) {
            mirror.surfaceGone();
        }
    }

    /** La flecha del puntero. */
    private static final class Cursor extends View {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arrow = new Path();
        private float x = -100, y = -100;
        private boolean down;

        Cursor(Context c) {
            super(c);
            fill.setColor(0xFFFFFFFF);
            edge.setColor(0xFF2E1065);
            edge.setStyle(Paint.Style.STROKE);
            edge.setStrokeWidth(2);
            float[] p = {0, 0, 0, 20, 5.5f, 15.5f, 9, 23, 12.5f, 21.5f, 9.2f, 14.2f, 16, 14};
            arrow.moveTo(p[0], p[1]);
            for (int i = 2; i < p.length; i += 2) arrow.lineTo(p[i], p[i + 1]);
            arrow.close();
        }

        void at(float x, float y, boolean down) {
            this.x = x;
            this.y = y;
            this.down = down;
            fill.setColor(down ? 0xFF67E8F9 : 0xFFFFFFFF);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float k = Math.max(1, getHeight() / 560f);
            c.translate(x, y);
            c.scale(k, k);
            c.drawPath(arrow, fill);
            c.drawPath(arrow, edge);
        }
    }

    // ------------------------------------------------------------------ comun

    private void insets(View v) {
        int l = v.getPaddingLeft(), r = v.getPaddingRight(), b = v.getPaddingBottom(), t = v.getPaddingTop();
        v.setOnApplyWindowInsetsListener((x, i) -> {
            int top = Build.VERSION.SDK_INT >= 30 ? i.getInsets(WindowInsets.Type.systemBars()).top : i.getSystemWindowInsetTop();
            int bottom = Build.VERSION.SDK_INT >= 30 ? i.getInsets(WindowInsets.Type.systemBars()).bottom : i.getSystemWindowInsetBottom();
            x.setPadding(l, t + top, r, b + bottom);
            return i;
        });
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem i) {
        if (i.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(i);
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
