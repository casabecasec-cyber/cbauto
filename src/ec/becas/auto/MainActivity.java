package ec.becas.auto;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Home: status cards only when something needs doing (the car
 * has the display, Shizuku isn't ready, not installed for the car), then the apps in the car with
 * Try, and one pinned button at the bottom, Choose apps. Help and the install guidance are in
 * the overflow menu.
 */
public final class MainActivity extends Activity implements Shell.Listener {
    private static final int MENU_HELP = 1, MENU_INSTALL = 2, MENU_KEYBOARD = 3, MENU_FULL = 4, MENU_PHONE_ON = 5,
            MENU_NAV_SIDE = 8, MENU_POINTER = 9, MENU_STRETCH = 10,
            MENU_RESOLUTION = 11;

    private static final int PICK = 9, MENU_REPORT = 21;
    private LinearLayout cards;
    private TextView section, sectionCount, heroLine;
    private View empty;
    private final AppAdapter adapter = new AppAdapter();
    private List<Apps.App> chosen = new ArrayList<>();
    private final Runnable carChanged = this::refresh;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Shell.init(this);
        setTitle(R.string.app_name);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.VERTICAL);
        header.addView(hero());
        header.addView(cards);
        header.addView(shortcuts());

        LinearLayout sec = new LinearLayout(this);
        sec.setOrientation(LinearLayout.HORIZONTAL);
        sec.setPadding(dp(16), dp(16), dp(16), dp(4));
        section = Ui.text(this, "En el auto", 14, true, Ui.accent(this));
        sec.addView(section, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        sectionCount = Ui.text(this, "", 14, false, Ui.text2(this));
        sec.addView(sectionCount);
        header.addView(sec);

        empty = emptyState();
        header.addView(empty);

        ListView list = new ListView(this);
        list.addHeaderView(header, null, false);
        list.setAdapter(adapter);
        list.setDivider(null);
        list.setClipToPadding(false);
        list.setOnItemClickListener((parent, view, pos, id) -> {
            Apps.App a = (Apps.App) parent.getItemAtPosition(pos);
            if (a != null) tryApp(a);
        });

        Button choose = Ui.filled(this, "Elegir apps");
        choose.setOnClickListener(v -> startActivity(new Intent(this, PickerActivity.class)));

        FrameLayout root = new FrameLayout(this);
        root.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48), Gravity.BOTTOM);
        root.addView(choose, bp);
        // the button sits 12 dp above the navigation bar; the list can scroll its last row clear of it
        // edge-to-edge (Android 15+): the top inset covers the status bar and the action bar
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = insets.getInsets(WindowInsets.Type.systemBars());
                top = i.top;
                bottom = i.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            bp.setMargins(dp(16), 0, dp(16), bottom + dp(12));
            choose.setLayoutParams(bp);
            list.setPadding(0, top, 0, bottom + dp(12 + 48 + 12));
            return insets;
        });
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Shell.addListener(this);
        Mirror.addCarListener(carChanged);
        Shell.connect();
        new Thread(() -> {
            List<Apps.App> apps = Apps.chosen(this);
            runOnUiThread(() -> {
                chosen = apps;
                refresh();
            });
        }, "anyauto-apps").start();
        refresh();
    }

    @Override
    protected void onPause() {
        Shell.removeListener(this);
        Mirror.removeCarListener(carChanged);
        super.onPause();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (code == ASK_NOTIFY && results.length > 0) {
            if (results[0] == PackageManager.PERMISSION_GRANTED) connectMotor();
            else android.widget.Toast.makeText(this, "Permite las notificaciones: ahí se escribe el código.",
                    android.widget.Toast.LENGTH_LONG).show();
        }
        refresh();
    }

    @Override
    public void onShellChanged() {
        refresh();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(0, MENU_FULL, 0, "Pantalla completa en el auto").setCheckable(true)
                .setChecked(Prefs.fullScreen(this));
        // Android 15+ only (Stretch): older Android keeps such apps upright
        if (Stretch.available()) {
            menu.add(0, MENU_STRETCH, 0, "Ensanchar apps verticales").setCheckable(true)
                    .setChecked(Prefs.stretchPortrait(this));
        }
        menu.add(0, MENU_PHONE_ON, 1, "Mantener encendido el celular").setCheckable(true)
                .setChecked(Prefs.keepPhoneOn(this));
        menu.add(0, MENU_KEYBOARD, 2, "Teclado");
        menu.add(0, MENU_NAV_SIDE, 3, "Lado de la barra de botones");
        menu.add(0, MENU_RESOLUTION, 3, "Resolución de imagen");
        menu.add(0, MENU_POINTER, 3, "Botones de puntero (perilla)").setCheckable(true)
                .setChecked(Prefs.pointerButtons(this));
        menu.add(0, MENU_REPORT, 5, "Enviar informe de falla");
        menu.add(0, MENU_HELP, 6, "Ayuda");
        menu.add(0, MENU_INSTALL, 7, "Instalación para el auto");
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == MENU_FULL) {
            boolean on = !item.isChecked();
            item.setChecked(on);
            Prefs.setFullScreen(this, on);
            Mirror.settingsChanged();
            return true;
        }
        if (item.getItemId() == MENU_STRETCH) {
            boolean on = !item.isChecked();
            item.setChecked(on);
            Prefs.setStretchPortrait(this, on);
            Mirror.settingsChanged();
            Stretch.syncLater(this);
            return true;
        }
        if (item.getItemId() == MENU_PHONE_ON) {
            boolean on = !item.isChecked();
            item.setChecked(on);
            Prefs.setKeepPhoneOn(this, on);
            Mirror.settingsChanged();
            return true;
        }
        if (item.getItemId() == MENU_POINTER) {
            boolean on = !item.isChecked();
            item.setChecked(on);
            Prefs.setPointerButtons(this, on);
            Mirror.settingsChanged();
            if (on) {
                new AlertDialog.Builder(this)
                        .setTitle("Botones de puntero")
                        .setMessage("Para autos con perilla donde Android Auto no muestra el botón ✥. "
                                + "En la pantalla del auto aparece Puntero: presiónalo, mueve el anillo con las flechas "
                                + "y usa Tocar. Listo devuelve los botones de siempre.")
                        .setPositiveButton("OK", null)
                        .show();
            }
            return true;
        }
        if (item.getItemId() == MENU_KEYBOARD) {
            String[] choices = {"En la pantalla del auto", "En el celular (su pantalla queda encendida)"};
            new AlertDialog.Builder(this)
                    .setTitle("Dónde se abre el teclado")
                    .setSingleChoiceItems(choices, Prefs.keyboardOnCar(this) ? 0 : 1, (d, which) -> {
                        Prefs.setKeyboardOnCar(this, which == 0);
                        Mirror.settingsChanged();
                        d.dismiss();
                    })
                    .setNegativeButton("Cerrar", null)
                    .show();
            return true;
        }
        if (item.getItemId() == MENU_NAV_SIDE) {
            String[] choices = {"Izquierda", "Derecha"};
            new AlertDialog.Builder(this)
                    .setTitle("Barra de botones en el auto")
                    .setSingleChoiceItems(choices, Prefs.navRight(this) ? 1 : 0, (d, which) -> {
                        Prefs.setNavRight(this, which == 1);
                        Mirror.settingsChanged();
                        d.dismiss();
                    })
                    .setNegativeButton("Cerrar", null)
                    .show();
            return true;
        }
        if (item.getItemId() == MENU_RESOLUTION) {
            int[] heights = {0, 360, 480, 720, 1080, 1440};
            String[] choices = {
                    "La del auto (la más fluida)",
                    "360p",
                    "480p",
                    "720p",
                    "1080p",
                    "1440p (2K)"
            };
            int current = Prefs.virtualHeight(this);
            int checked = 0;
            for (int i = 0; i < heights.length; i++) {
                if (heights[i] == current) {
                    checked = i;
                    break;
                }
            }
            new AlertDialog.Builder(this)
                    .setTitle("Resolución de imagen")
                    .setSingleChoiceItems(choices, checked, (d, which) -> {
                        Prefs.setVirtualHeight(this, heights[which]);
                        Mirror.settingsChanged();
                        d.dismiss();
                    })
                    .setNegativeButton("Cerrar", null)
                    .show();
            return true;
        }
        if (item.getItemId() == MENU_REPORT) {
            report();
            return true;
        }
        if (item.getItemId() == MENU_HELP) {
            startActivity(new Intent(this, HelpActivity.class));
            return true;
        }
        if (item.getItemId() == MENU_INSTALL) {
            new AlertDialog.Builder(this)
                    .setTitle(installedForCar(this) ? "Instalada para el auto" : "Falta instalarla para el auto")
                    .setMessage(installedForCar(this)
                            ? "Android Auto ya acepta BecasAuto. Después de cada actualización hay que repetir este paso."
                            : INSTALL_BODY)
                    .setPositiveButton("Instalar", (d, w) -> installForCar())
                    .setNegativeButton("Cerrar", null)
                    .show();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private static final String INSTALL_BODY = "Android Auto solo muestra apps instaladas como si vinieran de Google Play. "
            + "BecasAuto se vuelve a instalar a sí misma de esa forma: toca Instalar y confirma. No pierdes nada. Si este paso sigue aquí después, tócalo una vez más.";

    // ------------------------------------------------------------------ status cards

    private void refresh() {
        cards.removeAllViews();
        boolean onCar = Mirror.carShowing();
        if (onCar) {
            cards.addView(card(R.drawable.ic_car, "Conectada a tu auto",
                    Prefs.phoneGroup(this) == 0 || Prefs.keepPhoneOn(this)
                            ? "El auto está usando la pantalla. Probar no está disponible mientras tanto."
                            : "El auto está usando la pantalla. El celular sigue activo con la pantalla apagada."));
        }
        Shell.State st = Shell.state();
        // "Shizuku", or the fork the phone has instead ("Shevery")
        String shizuku = Shell.managerLabel();
        switch (st) {
            case NOT_PAIRED:
                cards.addView(card(R.drawable.ic_shell, "Paso 1: conecta BecasAuto",
                        "Solo la primera vez, con WiFi. Toca Conectar: se abre Ajustes. Enciende Depuración inalámbrica, "
                                + "entra ahí y toca «Vincular dispositivo con código». Escribe los seis números en la notificación de BecasAuto."
                                + (developer() ? "" : "\n\nAntes activa las Opciones de desarrollador: Ajustes → Acerca del teléfono → toca siete veces Número de compilación."),
                        Ui.filled(this, "Conectar"), v -> connectMotor()));
                break;
            case MOTOR_OFF:
                cards.addView(card(R.drawable.ic_shell, "Paso 1: inicia el motor",
                        !Motor.usbDebug(this) && !Motor.debugOn(this) && PhonePower.SOFT_DARK ? Motor.whyOff(this)
                                : Motor.error() != null ? Motor.error() : Motor.alone(this)
                                ? "Se apagó, seguramente por un reinicio. Con WiFi arranca solo."
                                : "Enciende Depuración inalámbrica en Ajustes y toca Iniciar.",
                        Ui.filled(this, "Iniciar"), v -> {
                            if (!Motor.alone(this) && !Motor.debugOn(this)) openDebugging();
                            else Motor.startAsync(this);
                        }));
                break;
            case STARTING: {
                ProgressBar w = new ProgressBar(this);
                w.setIndeterminate(true);
                cards.addView(slim(null, w, "Iniciando el motor…"));
                break;
            }
            case READY:
                if (Shell.rootOnOldAndroid()) {
                    cards.addView(card(R.drawable.ic_shell, shizuku + " está en modo root",
                            "En Android 13 o anterior hay que iniciarlo con Depuración inalámbrica. Hazlo en " + shizuku + ".",
                            Ui.filled(this, "Abrir " + shizuku), v -> openShizuku()));
                    break;
                }
                cards.addView(slim(Ui.icon(this, R.drawable.ic_check, Ui.accent(this)), null, "Motor activo"));
                if (Motor.supported() && Motor.paired(this) && !Motor.usbDebug(this)) {
                    cards.addView(card(R.drawable.ic_phone_alert, "Enciende Depuración por USB",
                            "Sin ella, el motor se apaga cuando sales del WiFi y BecasAuto no funcionaría en el auto. "
                                    + "En un Samsung lo impide el Bloqueador automático, que se vuelve a activar solo a los 30 minutos: en Ajustes → Seguridad y privacidad → Bloqueador automático, apaga «Activar automáticamente» y el Bloqueador. "
                                    + "Después de encenderla, abre BecasAuto y revisa que diga Motor activo.",
                            Ui.filled(this, "Abrir Ajustes"), v -> openDebugging()));
                }
                break;
            case CONNECTING:
                ProgressBar p = new ProgressBar(this);
                p.setIndeterminate(true);
                cards.addView(slim(null, p, "Conectando con " + shizuku + "…"));
                break;
            case NO_SHIZUKU:
                cards.addView(card(R.drawable.ic_shell, "Instala Shizuku",
                        "Es lo que permite abrir tus apps reales en la pantalla del auto, sin root.",
                        Ui.filled(this, "Instalar Shizuku"), v -> openStore()));
                break;
            case NOT_RUNNING:
                cards.addView(card(R.drawable.ic_shell, "Inicia " + shizuku,
                        "Ábrelo, entra a Depuración inalámbrica y toca Iniciar. Hay que repetirlo cada vez que reinicias el celular.",
                        Ui.filled(this, "Abrir " + shizuku), v -> openShizuku()));
                break;
            case OLD_SHIZUKU:
                cards.addView(card(R.drawable.ic_shell, "Shizuku está desactualizado",
                        "Actualízalo a la versión 11 o superior.",
                        Ui.filled(this, "Actualizar Shizuku"), v -> openStore()));
                break;
            case NO_PERMISSION:
                cards.addView(card(R.drawable.ic_shell, "Da permiso en " + shizuku,
                        shizuku + " pregunta una sola vez. Elige permitir siempre.",
                        Ui.filled(this, "Permitir"), v -> Shell.requestPermission()));
                break;
        }
        long version = versionCode();
        if (!installedForCar(this) && !Prefs.installCardHidden(this, version)) {
            View c = card(R.drawable.ic_car, "Paso 2: instálala para el auto", INSTALL_BODY,
                    Ui.filled(this, "Instalar"), v -> installForCar());
            Button hide = Ui.textButton(this, "Ocultar");
            hide.setOnClickListener(v -> {
                Prefs.hideInstallCard(this, version);
                refresh();
            });
            LinearLayout buttons = c.findViewWithTag("buttons");
            buttons.addView(hide, 0);
            cards.addView(c);
        }

        if (!getSystemService(android.os.PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())) {
            cards.addView(card(R.drawable.ic_phone_sleep, "Que la batería no la congele",
                    "Con la pantalla apagada, algunos celulares, como los Samsung, congelan las apps al rato. "
                            + "Permite que BecasAuto siga funcionando. Solo gasta batería mientras la usas en otra pantalla.",
                    Ui.filled(this, "Permitir"), v -> battery()));
        }
        // el bloqueo en movimiento necesita la velocidad del GPS
        if (!MotionGuard.allowed(this)) {
            boolean half = MotionGuard.preciseAllowed(this);
            cards.addView(card(R.drawable.ic_car, half ? "Falta: ubicación todo el tiempo" : "Paso 3: activa el modo conducción",
                    half ? "Elige «Permitir todo el tiempo»: en el auto, la pantalla del celular suele estar apagada."
                            : "Con el auto en marcha solo quedan mapas y música; el resto vuelve al detenerte. "
                            + "Usa la velocidad del GPS; BecasAuto no la guarda ni la envía. Sin este permiso, en el auto solo abren mapas y música.",
                    Ui.filled(this, "Permitir"), v -> MotionGuard.request(this)));
        }

        // before the first drives: a black phone is on purpose, not a crash
        int group = Prefs.phoneGroup(this);
        if (!onCar && group != 0 && !Prefs.keepPhoneOn(this) && !Prefs.darkNoteHidden(this)) {
            View c = card(R.drawable.ic_phone_sleep,
                    group == 1 ? "El celular se oscurece en el auto" : "El celular puede oscurecerse en el auto",
                    PhonePower.SOFT_DARK ? "Mientras BecasAuto se ve en el auto o la computadora, el celular muestra una pantalla negra para ahorrar batería. Déjalo así, sin apagarlo con el botón. Para usarlo, toca la pantalla dos veces."
                            : "Puedes apagarlo y bloquearlo: la imagen sigue en el auto o la computadora. Si necesitas usarlo mientras tanto, presiona dos veces el botón de encendido. Para dejarla encendida: ⋮ → Mantener encendido el celular.",
                    Ui.textButton(this, "Entendido"), v -> {
                        Prefs.hideDarkNote(this);
                        refresh();
                    });
            cards.addView(c);
        }

        boolean ready = st == Shell.State.READY && installedForCar(this);
        heroLine.setText(onCar ? "En la pantalla de tu auto" : ready
                ? "Lista. Ábrela desde Android Auto en tu auto."
                : "Completa los pasos de abajo para verla en tu auto.");

        boolean none = chosen.isEmpty();
        section.setVisibility(none ? View.GONE : View.VISIBLE);
        sectionCount.setVisibility(none ? View.GONE : View.VISIBLE);
        sectionCount.setText(chosen.size() == 1 ? "1 app" : chosen.size() + " apps");
        empty.setVisibility(none ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private View card(int icon, String title, String body) {
        return card(icon, title, body, null, null);
    }

    /** A card: icon + title, body, buttons right-aligned (the fixing one filled). */
    private View card(int icon, String title, String body, Button button, View.OnClickListener action) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(16), dp(16), dp(button != null ? 8 : 16));
        c.setBackground(Ui.round(Ui.card(this), dp(16)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(16), dp(12), dp(16), 0);
        c.setLayoutParams(lp);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Ui.icon(this, icon, Ui.text(this)));
        top.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView t = Ui.text(this, title, 16, true, Ui.text(this));
        t.setPadding(dp(12), 0, 0, 0);
        top.addView(t);
        c.addView(top);
        TextView bt = Ui.text(this, body, 14, false, Ui.text2(this));
        bt.setPadding(0, dp(8), 0, 0);
        c.addView(bt);
        LinearLayout buttons = new LinearLayout(this);
        buttons.setTag("buttons");
        buttons.setGravity(Gravity.END);
        if (button != null) {
            button.setOnClickListener(action);
            buttons.addView(button);
            buttons.setPadding(0, dp(8), 0, 0);
            c.addView(buttons);
        }
        return c;
    }

    /** A slim status row without a card: ready, connecting. */
    private View slim(android.graphics.drawable.Drawable icon, View leading, String text) {
        LinearLayout r = new LinearLayout(this);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(8), dp(16), 0);
        r.setMinimumHeight(dp(40));
        if (leading != null) {
            r.addView(leading, new LinearLayout.LayoutParams(dp(20), dp(20)));
        } else {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            r.addView(iv, new LinearLayout.LayoutParams(dp(20), dp(20)));
        }
        TextView t = Ui.text(this, text, 14, false, Ui.text2(this));
        t.setPadding(dp(12), 0, 0, 0);
        r.addView(t);
        return r;
    }

    /** Dos accesos: usarla en otra pantalla y cambiar el fondo. */
    private View shortcuts() {
        LinearLayout r = new LinearLayout(this);
        r.setPadding(dp(16), dp(12), dp(16), 0);
        shortcut(r, R.drawable.ic_card, "Computadora\ny monitor", new int[]{0xFF2563EB, 0xFF06B6D4}, v -> startActivity(new Intent(this, Pantallas.class)));
        View gap = new View(this);
        r.addView(gap, new LinearLayout.LayoutParams(dp(12), 1));
        shortcut(r, R.drawable.ic_car, "Fondo de\npantalla", new int[]{0xFFDB2777, 0xFF7C3AED}, v -> background());
        return r;
    }

    private void shortcut(LinearLayout r, int icon, String label, int[] colors, View.OnClickListener l) {
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(dp(16), dp(14), dp(12), dp(14));
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x55FFFFFF),
                Ui.gradient(colors, dp(20)), null));
        ImageView i = new ImageView(this);
        i.setImageDrawable(Ui.icon(this, icon, 0xFFFFFFFF));
        b.addView(i, new LinearLayout.LayoutParams(dp(28), dp(28)));
        TextView t = Ui.text(this, label, 15, true, 0xFFFFFFFF);
        t.setPadding(dp(12), 0, 0, 0);
        b.addView(t);
        b.setOnClickListener(l);
        r.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
    }

    /** Un archivo de texto en Descargas con lo que hizo el motor, para compartirlo. */
    private void report() {
        toast("Preparando el informe…");
        new Thread(() -> {
            IDisplayService s = Shell.service();
            try {
                String t = "BecasAuto " + versionCode() + "\n" + (s == null ? "Motor apagado: " + Motor.error() : s.report());
                android.content.ContentValues v = new android.content.ContentValues();
                v.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "BecasAuto-informe.txt");
                v.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                Uri u = getContentResolver().insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                try (java.io.OutputStream o = getContentResolver().openOutputStream(u)) {
                    o.write(t.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                runOnUiThread(() -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_STREAM, u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Enviar informe")));
            } catch (Exception e) {
                runOnUiThread(() -> toast("No se pudo crear el informe."));
            }
        }, "becasauto-informe").start();
    }

    private void battery() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:" + getPackageName())));
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
        }
    }

    private void background() {
        String[] choices = {"Auto futurista", "Elegir una imagen mía", Fondo.animated(this) ? "Quitar la animación" : "Animar el fondo"};
        new AlertDialog.Builder(this).setTitle("Fondo de pantalla").setItems(choices, (d, w) -> {
            if (w == 0) {
                Fondo.useDefault(this);
                toast("Fondo: auto futurista");
            } else if (w == 1) {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), PICK);
            } else {
                Fondo.setAnimated(this, !Fondo.animated(this));
                toast(Fondo.animated(this) ? "Fondo animado" : "Fondo quieto");
            }
        }).setNegativeButton("Cerrar", null).show();
    }

    private void toast(String s) {
        android.widget.Toast.makeText(this, s, android.widget.Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri u = data.getData();
        new Thread(() -> {
            String m;
            try {
                Fondo.use(this, u);
                m = "Listo: ya es tu fondo";
            } catch (Exception | OutOfMemoryError e) {
                m = "No se pudo usar esa imagen. Prueba con otra.";
            }
            String s = m;
            runOnUiThread(() -> toast(s));
        }, "becasauto-fondo").start();
    }

    /** La portada: marca y, de un vistazo, si ya esta lista para el auto. */
    private View hero() {
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.VERTICAL);
        h.setPadding(dp(20), dp(18), dp(20), dp(116));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(16), dp(12), dp(16), 0);
        FrameLayout f = new FrameLayout(this);
        f.setLayoutParams(lp);
        f.setClipToOutline(true);
        f.setBackground(Ui.round(0xFF070316, dp(26)));
        f.addView(new Fondo(this).still(), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        f.addView(h);
        h.addView(Ui.text(this, "BecasAuto", 28, true, 0xFFFFFFFF));
        heroLine = Ui.text(this, "", 15, false, 0xFFFFFFFF);
        heroLine.setPadding(0, dp(4), 0, 0);
        heroLine.setShadowLayer(dp(6), 0, 0, 0xFF000000);
        h.addView(heroLine);
        return f;
    }

    private View emptyState() {
        LinearLayout e = new LinearLayout(this);
        e.setOrientation(LinearLayout.VERTICAL);
        e.setGravity(Gravity.CENTER_HORIZONTAL);
        e.setPadding(dp(32), dp(72), dp(32), dp(24));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Ui.icon(this, R.drawable.ic_car, Ui.text2(this)));
        e.addView(iv, new LinearLayout.LayoutParams(dp(64), dp(64)));
        TextView t = Ui.text(this, "Aún no hay apps en el auto", 18, true, Ui.text(this));
        t.setPadding(0, dp(16), 0, dp(8));
        t.setGravity(Gravity.CENTER);
        e.addView(t);
        TextView b = Ui.text(this, "Elige las apps del celular que quieres ver en el auto.", 14, false, Ui.text2(this));
        b.setGravity(Gravity.CENTER);
        e.addView(b);
        return e;
    }

    // ------------------------------------------------------------------ actions

    private void tryApp(Apps.App a) {
        if (Mirror.carShowing()) return;
        startActivity(new Intent(this, PreviewActivity.class).putExtra(PreviewActivity.EXTRA_APP, a.component));
    }

    private boolean developer() {
        return android.provider.Settings.Global.getInt(getContentResolver(),
                android.provider.Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1;
    }

    /** El codigo se escribe en una notificacion: sin permiso para mostrarla no hay donde. */
    private void connectMotor() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, ASK_NOTIFY);
            return;
        }
        if (!developer()) {
            // sin las opciones de desarrollador no hay depuracion inalambrica que abrir
            android.widget.Toast.makeText(this, "Toca siete veces «Número de compilación» y vuelve a BecasAuto.",
                    android.widget.Toast.LENGTH_LONG).show();
            startActivity(new Intent(android.provider.Settings.ACTION_DEVICE_INFO_SETTINGS));
            return;
        }
        Emparejar.begin(this);
        openDebugging();
    }

    private static final int ASK_NOTIFY = 8;

    /** Opciones de desarrollador, con Depuracion inalambrica a la vista donde el celular lo permita. */
    private void openDebugging() {
        Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
        Bundle at = new Bundle();
        at.putString(":settings:fragment_args_key", "toggle_adb_wireless");
        i.putExtra(":settings:fragment_args_key", "toggle_adb_wireless").putExtra(":settings:show_fragment_args", at);
        try {
            startActivity(i);
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));
        }
    }

    private void installForCar() {
        String fix = Instalar.begin(this);
        if (fix != null) android.widget.Toast.makeText(this, fix, android.widget.Toast.LENGTH_LONG).show();
    }

    private void openStore() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + Shell.SHIZUKU_PACKAGE)));
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")));
        }
    }

    private void openShizuku() {
        String pkg = Shell.manager();
        Intent i = pkg == null ? null : getPackageManager().getLaunchIntentForPackage(pkg);
        if (i != null) startActivity(i);
        else openStore();
    }

    /** Installed as if from Google Play (Instalar): the only install Android Auto runs in a car. */
    static boolean installedForCar(Context c) {
        try {
            PackageManager pm = c.getPackageManager();
            String installer = Build.VERSION.SDK_INT >= 30
                    ? pm.getInstallSourceInfo(c.getPackageName()).getInstallingPackageName()
                    : pm.getInstallerPackageName(c.getPackageName());
            return "com.android.vending".equals(installer);
        } catch (Exception e) {
            return false;
        }
    }

    private long versionCode() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ chosen apps

    private final class AppAdapter extends BaseAdapter {
        @Override
        public int getCount() {
            return chosen.size();
        }

        @Override
        public Apps.App getItem(int i) {
            return chosen.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public boolean isEnabled(int i) {
            return !Mirror.carShowing();
        }

        @Override
        public View getView(int i, View v, ViewGroup parent) {
            Row r;
            if (v == null) {
                r = new Row();
                LinearLayout row = new LinearLayout(MainActivity.this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(16), dp(8), dp(8), dp(8));
                r.icon = new ImageView(MainActivity.this);
                row.addView(r.icon, new LinearLayout.LayoutParams(dp(40), dp(40)));
                r.label = Ui.text(MainActivity.this, "", 16, false, Ui.text(MainActivity.this));
                r.label.setPadding(dp(16), 0, dp(8), 0);
                row.addView(r.label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
                // the whole row is the target; the button only names it
                r.tryIt = Ui.textButton(MainActivity.this, "Probar");
                r.tryIt.setClickable(false);
                r.tryIt.setFocusable(false);
                row.addView(r.tryIt);
                row.setTag(r);
                v = row;
            } else {
                r = (Row) v.getTag();
            }
            Apps.App a = chosen.get(i);
            r.icon.setImageDrawable(a.icon(getPackageManager()));
            r.label.setText(a.label);
            r.tryIt.setAlpha(Mirror.carShowing() ? 0.38f : 1f);
            return v;
        }
    }

    private static final class Row {
        ImageView icon;
        TextView label;
        Button tryIt;
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
