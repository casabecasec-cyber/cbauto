package ec.becas.auto;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * El menu de inicio, en el auto, la computadora o el monitor. Primero la portada: reloj, el fondo
 * animado y un estante con las apps mas usadas. «Todas» sube el panel con todas, por categorias.
 * Corre en la pantalla virtual, asi que no tiene los limites de las plantillas de Android Auto.
 */
public final class HomeActivity extends Activity {
    private static final int[] KINDS = {Apps.ALL, Apps.MAPS, Apps.MUSIC, Apps.VIDEO, Apps.CHAT, Apps.WEB, Apps.GAMES, Apps.OTHER};
    private static final String[] NAMES = {"Todas", "Mapas", "Música", "Video", "Mensajes", "Internet", "Juegos", "Otras"};
    private static final int DOCK = 8;

    private final Tiles tiles = new Tiles();
    private final List<TextView> chips = new ArrayList<>();
    private List<Apps.App> all = new ArrayList<>();
    private int kind = Apps.ALL;
    private LinearLayout chipRow, dock;
    private View cover, panel;
    private TextView status, empty;
    private GridView grid;
    private Fondo back;
    private long backStamp;
    private boolean open;
    private final Runnable motion = this::showMotion;

    static ComponentName component(Context c) {
        return new ComponentName(c.getPackageName(), HomeActivity.class.getName());
    }

    /** Los dos tonos de cada categoria. */
    private static int[] colors(int kind) {
        switch (kind) {
            case Apps.MAPS:
                return new int[]{0xFF10B981, 0xFF06B6D4};
            case Apps.MUSIC:
                return new int[]{0xFFEC4899, 0xFFA855F7};
            case Apps.VIDEO:
                return new int[]{0xFFEF4444, 0xFFF97316};
            case Apps.CHAT:
                return new int[]{0xFF3B82F6, 0xFF22D3EE};
            case Apps.WEB:
                return new int[]{0xFF6366F1, 0xFF38BDF8};
            case Apps.GAMES:
                return new int[]{0xFFF59E0B, 0xFFEF4444};
            case Apps.ALL:
                return Ui.BRAND;
            default:
                return new int[]{0xFF8B5CF6, 0xFF64748B};
        }
    }

    // ------------------------------------------------------------------ piezas

    /** Vidrio oscuro con borde de luz del color de la categoria. */
    private Drawable glass(int[] c, float radius) {
        GradientDrawable edge = Ui.gradient(new int[]{c[0], c[1] & 0x55FFFFFF, c[1]}, dp(radius));
        GradientDrawable in = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{mix(c[0], 0xFF120A2C, .34f), mix(c[1], 0xFF0A0620, .12f)});
        in.setCornerRadius(dp(radius) - dp(1.5f));
        LayerDrawable l = new LayerDrawable(new Drawable[]{edge, in});
        int i = Math.max(1, dp(1.5f));
        l.setLayerInset(1, i, i, i, i);
        l.setAlpha(235);
        return new RippleDrawable(ColorStateList.valueOf(0x66FFFFFF), l, null);
    }

    private static int mix(int a, int b, float k) {
        int r = 0xFF;
        for (int s = 16; s >= 0; s -= 8) {
            r = r << 8 | Math.round((a >> s & 0xFF) * k + (b >> s & 0xFF) * (1 - k));
        }
        return r;
    }

    /** Se hunde al tocarla y vuelve con rebote. */
    private static void press(View v) {
        v.setOnTouchListener((x, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) x.animate().scaleX(.92f).scaleY(.92f).setDuration(90).start();
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
                x.animate().scaleX(1).scaleY(1).setDuration(260).setInterpolator(new OvershootInterpolator(2.4f)).start();
            return false;
        });
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF070316);
        back = new Fondo(this);
        backStamp = Fondo.stamp(this);
        root.addView(back, match());
        root.addView(cover = cover(), match());
        root.addView(panel = panel(), match());
        panel.setVisibility(View.GONE);
        setContentView(root);
    }

    private static FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    /** La portada: hora y fecha arriba, el fondo libre en medio y el estante abajo. */
    private View cover() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(24), dp(14), dp(24), dp(16));
        LinearLayout top = new LinearLayout(this);
        LinearLayout when = new LinearLayout(this);
        when.setOrientation(LinearLayout.VERTICAL);
        TextClock clock = clock("h:mm", "H:mm", 58, "sans-serif-light");
        clock.setIncludeFontPadding(false);
        when.addView(clock);
        TextClock date = clock("EEEE d 'de' MMMM", "EEEE d 'de' MMMM", 17, "sans-serif-medium");
        date.setTextColor(0xFFE9D5FF);
        when.addView(date);
        top.addView(when, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        status = Ui.text(this, "", 16, true, 0xFFFFFFFF);
        status.setPadding(dp(16), dp(9), dp(16), dp(9));
        status.setBackground(Ui.round(0x8C120A2C, dp(20)));
        status.setMaxWidth(dp(330));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.setMargins(dp(12), dp(4), dp(64), 0); // a la derecha queda el boton de Android Auto
        top.addView(status, sp);
        c.addView(top);
        c.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));

        LinearLayout shelf = new LinearLayout(this);
        shelf.setGravity(Gravity.CENTER_VERTICAL);
        shelf.setPadding(dp(10), dp(8), dp(10), dp(8));
        GradientDrawable g = Ui.round(0xA6120A2C, dp(28));
        g.setStroke(Math.max(1, dp(1)), 0x40FFFFFF);
        shelf.setBackground(g);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        dock = new LinearLayout(this);
        hs.addView(dock);
        shelf.addView(hs, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout more = new LinearLayout(this);
        more.setOrientation(LinearLayout.VERTICAL);
        more.setGravity(Gravity.CENTER);
        ImageView mi = new ImageView(this);
        mi.setImageDrawable(Ui.icon(this, R.drawable.ic_apps, 0xFFFFFFFF));
        more.addView(mi, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView mt = Ui.text(this, "Todas", 14, true, 0xFFFFFFFF);
        mt.setGravity(Gravity.CENTER);
        mt.setPadding(0, dp(5), 0, 0);
        more.addView(mt);
        more.setBackground(new RippleDrawable(ColorStateList.valueOf(0x66FFFFFF), Ui.gradient(Ui.BRAND, dp(22)), null));
        more.setOnClickListener(v -> toggle(true));
        press(more);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(dp(92), dp(92));
        mp.setMargins(dp(10), 0, 0, 0);
        shelf.addView(more, mp);
        c.addView(shelf);
        return c;
    }

    private TextClock clock(String h12, String h24, int sp, String font) {
        TextClock t = new TextClock(this);
        t.setFormat12Hour(h12);
        t.setFormat24Hour(h24);
        t.setTextSize(sp);
        t.setTextColor(0xFFFFFFFF);
        t.setTypeface(Typeface.create(font, Typeface.NORMAL));
        t.setShadowLayer(dp(8), 0, dp(1), 0x99000000);
        return t;
    }

    /** Todas las apps, por categorias, sobre el fondo oscurecido. */
    private View panel() {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setBackgroundColor(0xE00B0620);
        p.setPadding(dp(20), dp(12), dp(20), 0);
        p.setClickable(true);
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        ImageView down = new ImageView(this);
        down.setImageDrawable(Ui.icon(this, R.drawable.ic_arrow_down, 0xFFFFFFFF));
        down.setScaleType(ImageView.ScaleType.CENTER);
        down.setBackground(new RippleDrawable(ColorStateList.valueOf(0x66FFFFFF), Ui.round(0x26FFFFFF, dp(24)), null));
        down.setContentDescription("Volver a la portada");
        down.setOnClickListener(v -> toggle(false));
        LinearLayout.LayoutParams dn = new LinearLayout.LayoutParams(dp(48), dp(48));
        dn.setMargins(0, 0, dp(12), 0);
        bar.addView(down, dn);
        chipRow = new LinearLayout(this);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chipRow);
        bar.addView(hs, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.setMargins(0, 0, dp(64), dp(12));
        p.addView(bar, bp);

        grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(122));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(dp(12));
        grid.setVerticalSpacing(dp(12));
        grid.setClipToPadding(false);
        grid.setClipChildren(false);
        grid.setPadding(0, dp(2), 0, dp(20));
        grid.setVerticalScrollBarEnabled(false);
        grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        grid.setAdapter(tiles);
        p.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        empty = Ui.text(this, "Aún no hay apps elegidas.\nMárcalas en BecasAuto, en el celular.", 20, false, 0xFFDDD6FE);
        empty.setGravity(Gravity.CENTER);
        empty.setVisibility(View.GONE); // el aviso solo tras cargar la lista
        p.addView(empty, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        return p;
    }

    private void toggle(boolean on) {
        if (open == on) return;
        open = on;
        float h = Math.max(1, getWindow().getDecorView().getHeight());
        if (on) {
            panel.setVisibility(View.VISIBLE);
            panel.setTranslationY(h * .5f);
            panel.setAlpha(0);
            panel.animate().translationY(0).alpha(1).setDuration(320).setInterpolator(new DecelerateInterpolator(2)).withEndAction(null).start();
            cover.animate().alpha(0).scaleX(.96f).scaleY(.96f).setDuration(220).start();
            tiles.enter();
        } else {
            panel.animate().translationY(h * .5f).alpha(0).setDuration(240).withEndAction(() -> {
                if (!open) panel.setVisibility(View.GONE);
            }).start();
            cover.animate().alpha(1).scaleX(1).scaleY(1).setDuration(260).start();
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (backStamp != Fondo.stamp(this)) {
            backStamp = Fondo.stamp(this);
            back.reload();
        }
        MotionGuard.start(this, motion);
        showMotion();
        // la primera vez enseguida; al volver de una app, cuando ya termino el cambio de pantalla
        status.removeCallbacks(refresh);
        status.postDelayed(refresh, all.isEmpty() ? 0 : 1200);
    }

    @Override
    protected void onStop() {
        status.removeCallbacks(refresh);
        MotionGuard.stop(motion);
        super.onStop();
    }

    private final Runnable refresh = this::refresh;
    private String listed = "";

    /** Lee las apps en segundo plano y solo rehace el menu si algo cambio. */
    private void refresh() {
        new Thread(() -> {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            List<Apps.App> apps = Apps.byUse(this);
            StringBuilder b = new StringBuilder();
            for (Apps.App a : apps) {
                Apps.kind(this, a.component.getPackageName()); // queda en memoria
                b.append(a.component.flattenToString()).append(a.label).append(a.info.activityInfo.applicationInfo.sourceDir);
            }
            String now = b.toString();
            if (now.equals(listed)) return;
            for (int i = 0; i < Math.min(DOCK, apps.size()); i++) apps.get(i).icon(getPackageManager());
            runOnUiThread(() -> {
                listed = now;
                all = apps;
                buildDock();
                buildChips();
                tiles.rebuild();
                grid.setEmptyView(empty);
            });
            for (Apps.App a : apps) a.icon(getPackageManager()); // para que el panel abra sin tirones
        }, "becasauto-inicio").start();
    }

    /** Es el inicio: Atras cierra el panel, no el menu. */
    @Override
    public void onBackPressed() {
        toggle(false);
    }

    /** Tocar Apps en la barra lateral vuelve a la portada. */
    @Override
    protected void onNewIntent(android.content.Intent i) {
        super.onNewIntent(i);
        toggle(false);
    }

    /** En una computadora o un monitor no hay auto que vigilar. */
    private String blocks(Apps.App a) {
        return Mirror.deskShowing() ? null : MotionGuard.blocks(this, a.component);
    }

    private void showMotion() {
        String s = Mirror.deskShowing() ? "" : !MotionGuard.allowed(this) ? "Solo mapas y música: falta la ubicación en el celular"
                : MotionGuard.moving() ? "En marcha · mapas y música" : "";
        status(s);
        for (int i = 0; dock != null && i < dock.getChildCount(); i++) {
            View v = dock.getChildAt(i);
            v.setAlpha(blocks((Apps.App) v.getTag()) == null ? 1 : .38f);
        }
        tiles.notifyDataSetChanged();
    }

    private void status(String s) {
        status.setText(s);
        status.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE);
        status.removeCallbacks(clearStatus);
        if (!s.isEmpty()) status.postDelayed(clearStatus, 8000);
    }

    private final Runnable clearStatus = this::clearStatus;

    private void clearStatus() {
        status("");
    }

    private void launch(View v, Apps.App a) {
        String why = blocks(a);
        if (why != null) {
            toggle(false);
            status(why);
            return;
        }
        if (Apps.isProtected(a.component.getPackageName())) {
            // abrirla solo dejaria la pantalla en negro con el sonido de fondo
            toggle(false);
            boolean desk = Mirror.deskShowing();
            status(a.label + " protege su video y aquí saldría en negro."
                    + (desk && Escritorio.connected() ? "" : ""));
            if (desk) Escritorio.protectedApp(a.label, a.component.getPackageName());
            return;
        }
        Mirror.openFromHome(this, a.component);
    }

    // ------------------------------------------------------------------ estante

    private void buildDock() {
        dock.removeAllViews();
        for (int i = 0; i < Math.min(DOCK, all.size()); i++) {
            Apps.App a = all.get(i);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER);
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(a.icon(getPackageManager()));
            box.addView(iv, new LinearLayout.LayoutParams(dp(50), dp(50)));
            TextView t = label(a.label, 13);
            box.addView(t);
            box.setBackground(glass(colors(kindOf(a)), 22));
            box.setTag(a);
            box.setOnClickListener(v -> launch(v, a));
            press(box);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(92), dp(92));
            lp.setMargins(0, 0, dp(10), 0);
            dock.addView(box, lp);
            float to = blocks(a) == null ? 1 : .38f;
            box.setAlpha(0);
            box.setTranslationY(dp(40));
            box.animate().alpha(to).translationY(0).setStartDelay(60L * i).setDuration(420)
                    .setInterpolator(new DecelerateInterpolator(2)).start();
        }
    }

    private TextView label(String s, int sp) {
        TextView t = Ui.text(this, s, sp, true, 0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setPadding(dp(6), dp(6), dp(6), 0);
        return t;
    }

    // ------------------------------------------------------------------ panel

    /** Solo las categorias que tienen apps. */
    private void buildChips() {
        chipRow.removeAllViews();
        chips.clear();
        for (int i = 0; i < KINDS.length; i++) {
            int k = KINDS[i];
            boolean any = k == Apps.ALL;
            for (Apps.App a : all) any |= kindOf(a) == k;
            if (!any) {
                if (kind == k) kind = Apps.ALL;
                continue;
            }
            TextView t = Ui.text(this, NAMES[i], 17, true, 0xFFFFFFFF);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(20), 0, dp(20), 0);
            t.setTag(k);
            t.setOnClickListener(v -> {
                kind = k;
                styleChips();
                tiles.rebuild();
                tiles.enter();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48));
            lp.setMargins(0, 0, dp(10), 0);
            chipRow.addView(t, lp);
            chips.add(t);
        }
        styleChips();
    }

    private void styleChips() {
        for (TextView t : chips) {
            int k = (Integer) t.getTag();
            t.setBackground(k == kind ? Ui.gradient(colors(k), dp(24)) : Ui.round(0x1FFFFFFF, dp(24)));
        }
    }

    private int kindOf(Apps.App a) {
        return Apps.kind(this, a.component.getPackageName());
    }

    private final class Tiles extends BaseAdapter {
        private final List<Apps.App> shown = new ArrayList<>();

        void rebuild() {
            shown.clear();
            for (Apps.App a : all) {
                if (kind == Apps.ALL || kindOf(a) == kind) shown.add(a);
            }
            notifyDataSetChanged();
        }

        /** Las tarjetas entran en cascada. */
        void enter() {
            grid.setSelection(0);
            grid.post(() -> {
                for (int i = 0; i < grid.getChildCount(); i++) {
                    View v = grid.getChildAt(i);
                    v.setTranslationY(dp(36));
                    v.setScaleX(.9f);
                    v.setScaleY(.9f);
                    v.animate().translationY(0).scaleX(1).scaleY(1).setStartDelay(Math.min(i, 16) * 18L).setDuration(300)
                            .setInterpolator(new DecelerateInterpolator(2)).start();
                }
            });
        }

        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Apps.App getItem(int i) {
            return shown.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int i, View v, ViewGroup parent) {
            Tile t;
            if (v == null) {
                t = new Tile();
                LinearLayout box = new LinearLayout(HomeActivity.this);
                box.setOrientation(LinearLayout.VERTICAL);
                box.setGravity(Gravity.CENTER);
                box.setPadding(dp(4), dp(10), dp(4), dp(10));
                box.setLayoutParams(new GridView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(118)));
                t.icon = new ImageView(HomeActivity.this);
                box.addView(t.icon, new LinearLayout.LayoutParams(dp(58), dp(58)));
                t.label = label("", 15);
                box.addView(t.label);
                box.setTag(t);
                press(box);
                v = box;
            } else {
                t = (Tile) v.getTag();
            }
            Apps.App a = shown.get(i);
            if (t.of != a) {
                t.of = a;
                v.setBackground(glass(colors(kindOf(a)), 22));
                t.icon.setImageDrawable(a.icon(getPackageManager()));
                t.label.setText(a.label);
            }
            // tapada en marcha: se ve apagada, pero tocarla explica por que
            v.setAlpha(blocks(a) == null ? 1f : .38f);
            v.setOnClickListener(x -> launch(x, a));
            return v;
        }
    }

    private static final class Tile {
        ImageView icon;
        TextView label;
        Apps.App of;
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
