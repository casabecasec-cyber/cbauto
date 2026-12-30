package ec.becas.auto;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * El menu de inicio en la pantalla del auto: reloj, categorias y todas las apps elegidas, cada una
 * en una tarjeta con el color de su categoria. Corre en la pantalla virtual, asi que no tiene el
 * limite de apps ni el aspecto de las plantillas de Android Auto. Tocar una app la abre ahi mismo.
 */
public final class HomeActivity extends Activity {
    private static final int BG_TOP = 0xFF1E1147, BG_BOTTOM = 0xFF0A1128;
    private static final int[] KINDS = {Apps.ALL, Apps.MAPS, Apps.MUSIC, Apps.VIDEO, Apps.CHAT, Apps.WEB, Apps.GAMES, Apps.OTHER};
    private static final String[] NAMES = {"Todas", "Mapas", "Música", "Video", "Mensajes", "Internet", "Juegos", "Otras"};

    private final Tiles tiles = new Tiles();
    private final List<TextView> chips = new ArrayList<>();
    private List<Apps.App> all = new ArrayList<>();
    private int kind = Apps.ALL;
    private LinearLayout chipRow;
    private TextView status;
    private GridView grid;
    private View empty;
    private final Runnable motion = this::showMotion;

    static ComponentName component(Context c) {
        return new ComponentName(c.getPackageName(), HomeActivity.class.getName());
    }

    /** Los dos tonos de la tarjeta de cada categoria. */
    private static int[] colors(int kind) {
        switch (kind) {
            case Apps.MAPS:
                return new int[]{0xFF059669, 0xFF0D9488};
            case Apps.MUSIC:
                return new int[]{0xFFDB2777, 0xFF9333EA};
            case Apps.VIDEO:
                return new int[]{0xFFDC2626, 0xFFEA580C};
            case Apps.CHAT:
                return new int[]{0xFF2563EB, 0xFF0891B2};
            case Apps.WEB:
                return new int[]{0xFF4F46E5, 0xFF2563EB};
            case Apps.GAMES:
                return new int[]{0xFFB45309, 0xFFDC2626};
            case Apps.ALL:
                return Ui.BRAND;
            default:
                return new int[]{0xFF475569, 0xFF6D28D9};
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{BG_TOP, BG_BOTTOM}));
        root.setPadding(dp(20), dp(12), dp(20), 0);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("H:mm");
        clock.setTextSize(34);
        clock.setTextColor(0xFFFFFFFF);
        clock.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
        top.addView(clock);
        status = Ui.text(this, "", 16, false, 0xFFDDD6FE);
        status.setGravity(Gravity.END);
        status.setMaxLines(2);
        // a la derecha queda el boton redondo de Android Auto: se le deja sitio
        status.setPadding(dp(16), 0, dp(72), 0);
        top.addView(status, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(top);

        chipRow = new LinearLayout(this);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(chipRow);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hp.setMargins(0, dp(8), 0, dp(12));
        root.addView(hs, hp);

        GridView grid = new GridView(this);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(dp(120));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(dp(12));
        grid.setVerticalSpacing(dp(12));
        grid.setClipToPadding(false);
        grid.setPadding(0, 0, 0, dp(20));
        grid.setVerticalScrollBarEnabled(false);
        grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        grid.setAdapter(tiles);
        TextView empty = Ui.text(this, "Aún no hay apps elegidas.\nMárcalas en BecasAuto, en el celular.", 20, false, 0xFFDDD6FE);
        empty.setGravity(Gravity.CENTER);
        root.addView(grid, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(empty, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        empty.setVisibility(View.GONE); // el aviso solo tras cargar la lista
        this.grid = grid;
        this.empty = empty;
        setContentView(root);
    }

    @Override
    protected void onStart() {
        super.onStart();
        MotionGuard.start(this, motion);
        showMotion();
        new Thread(() -> {
            List<Apps.App> apps = Apps.byUse(this);
            for (Apps.App a : apps) Apps.kind(this, a.component.getPackageName()); // queda en memoria
            runOnUiThread(() -> {
                all = apps;
                buildChips();
                tiles.rebuild();
                grid.setEmptyView(empty);
            });
        }, "becasauto-inicio").start();
    }

    @Override
    protected void onStop() {
        MotionGuard.stop(motion);
        super.onStop();
    }

    /** Es el inicio: Atras no lo cierra. */
    @Override
    public void onBackPressed() {
    }

    private void showMotion() {
        status.setText(!MotionGuard.allowed(this) ? "Solo mapas y música: falta la ubicación en el celular"
                : MotionGuard.moving() ? "En marcha: mapas y música" : "");
        tiles.notifyDataSetChanged();
    }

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
                box.setPadding(dp(8), dp(12), dp(8), dp(10));
                box.setLayoutParams(new GridView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(124)));
                t.icon = new ImageView(HomeActivity.this);
                box.addView(t.icon, new LinearLayout.LayoutParams(dp(60), dp(60)));
                t.label = Ui.text(HomeActivity.this, "", 16, true, 0xFFFFFFFF);
                t.label.setGravity(Gravity.CENTER);
                t.label.setSingleLine(true);
                t.label.setEllipsize(TextUtils.TruncateAt.END);
                t.label.setPadding(0, dp(8), 0, 0);
                box.addView(t.label);
                box.setTag(t);
                v = box;
            } else {
                t = (Tile) v.getTag();
            }
            Apps.App a = shown.get(i);
            v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55FFFFFF),
                    Ui.gradient(colors(kindOf(a)), dp(20)), null));
            if (t.of != a) {
                t.of = a;
                t.icon.setImageDrawable(a.icon(getPackageManager()));
                t.label.setText(a.label);
            }
            // tapada en marcha: se ve apagada, pero tocarla explica por que
            v.setAlpha(MotionGuard.blocks(HomeActivity.this, a.component) == null ? 1f : 0.35f);
            v.setOnClickListener(x -> {
                String why = MotionGuard.blocks(HomeActivity.this, a.component);
                if (why != null) status.setText(why);
                else Mirror.openFromHome(HomeActivity.this, a.component);
            });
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
