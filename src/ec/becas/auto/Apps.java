package ec.becas.auto;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The phone's apps with a launcher icon (the manifest's queries element makes them visible). */
public final class Apps {
    public static final class App {
        public final ComponentName component;
        public final String label;
        final ResolveInfo info;

        App(ComponentName component, String label, ResolveInfo info) {
            this.component = component;
            this.label = label;
            this.info = info;
        }

        public Drawable icon(PackageManager pm) {
            // sourceDir cambia al actualizarse la app: el icono viejo no se queda
            String key = component.flattenToString() + info.activityInfo.applicationInfo.sourceDir;
            Drawable.ConstantState s = icons.get(key);
            if (s != null) return s.newDrawable();
            Drawable d = info.loadIcon(pm);
            if (d != null && d.getConstantState() != null) icons.put(key, d.getConstantState());
            return d;
        }
    }

    private Apps() {
    }

    // categorias del menu de inicio; MAPS y MUSIC son las que quedan con el auto en marcha
    static final int ALL = -1, OTHER = 0, MAPS = 1, MUSIC = 2, VIDEO = 3, CHAT = 4, GAMES = 5, WEB = 6;
    private static final android.util.LruCache<String, Drawable.ConstantState> icons = new android.util.LruCache<>(400);
    private static final java.util.Map<String, Integer> kinds = new java.util.concurrent.ConcurrentHashMap<>();
    // Android solo sabe la categoria si la app la declara: las conocidas van por nombre de paquete,
    // y la musica antes que el video (YouTube Music contiene «youtube»)
    private static final Object[][] KNOWN = {
            {MUSIC, "youtube.music", "spotify", "deezer", "apple.android.music", "soundcloud", "tunein", "amazon.mp3",
                    "poweramp", "audible", "podcast", "tidal"},
            {MAPS, "com.waze", "google.android.apps.maps", "sygic", "com.here.", "osmand", "organicmaps", "tomtom",
                    "maps.me", "mapswithme"},
            {VIDEO, "youtube", "netflix", "disney", "amazon.avod", "videolan", "mxtech", "tiktok", "musically", "ugc.trill",
                    "twitch", "com.hbo", "wbd.stream", "crunchyroll", "plexapp", "kodi", "iptv", "paraboli", "xtream", "com.univision.vix", "blim", "tv.pluto"},
            {CHAT, "whatsapp", "telegram", "facebook", "instagram", "messenger", "twitter", "discord", "securesms", "snapchat",
                    "messaging", "threads"},
            {WEB, "chrome", "firefox", "browser", "com.opera", "brave", "microsoft.emmx", "duckduckgo"},
    };

    // protegen su video: fuera de la pantalla del celular salen en negro
    private static final String[] PROTECTED = {"netflix", "disney", "amazon.avod", "com.hbo", "wbd.stream", "crunchyroll",
            "paramount", "com.cbs.app", "starz", "directvgo", "com.dtv", "apple.atve", "com.univision.vix"};

    // solo las pruebas: setprop debug.becasauto.protegida <paquete>
    private static final String PRETEND = pretend();

    private static String pretend() {
        try {
            return (String) Class.forName("android.os.SystemProperties").getMethod("get", String.class)
                    .invoke(null, "debug.becasauto.protegida");
        } catch (Throwable t) {
            return "";
        }
    }

    static boolean isProtected(String pkg) {
        if (pkg.equals(PRETEND)) return true;
        String low = pkg.toLowerCase(java.util.Locale.ROOT);
        for (String s : PROTECTED) {
            if (low.contains(s)) return true;
        }
        return false;
    }

    static int kind(Context c, String pkg) {
        Integer k = kinds.get(pkg);
        if (k == null) kinds.put(pkg, k = findKind(c, pkg));
        return k;
    }

    private static int findKind(Context c, String pkg) {
        String low = pkg.toLowerCase(java.util.Locale.ROOT);
        for (Object[] row : KNOWN) {
            for (int i = 1; i < row.length; i++) {
                if (low.contains((String) row[i])) return (Integer) row[0];
            }
        }
        try {
            switch (c.getPackageManager().getApplicationInfo(pkg, 0).category) {
                case ApplicationInfo.CATEGORY_MAPS:
                    return MAPS;
                case ApplicationInfo.CATEGORY_AUDIO:
                    return MUSIC;
                case ApplicationInfo.CATEGORY_VIDEO:
                    return VIDEO;
                case ApplicationInfo.CATEGORY_SOCIAL:
                    return CHAT;
                case ApplicationInfo.CATEGORY_GAME:
                    return GAMES;
                default:
                    return OTHER;
            }
        } catch (PackageManager.NameNotFoundException e) {
            return OTHER;
        }
    }

    /** All launchable apps but AnyAuto itself, sorted by name. */
    static List<App> launchable(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<App> out = new ArrayList<>();
        for (ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
            if (ri.activityInfo == null || c.getPackageName().equals(ri.activityInfo.packageName)) continue;
            ComponentName cn = new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name);
            out.add(new App(cn, String.valueOf(ri.loadLabel(pm)), ri));
        }
        Collator col = Collator.getInstance();
        Collections.sort(out, (a, b) -> col.compare(a.label, b.label));
        return out;
    }

    /** Todos los componentes con icono de inicio, sin cargar nombres (rapido). */
    static Set<String> components(Context c) {
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> out = new HashSet<>();
        for (ResolveInfo ri : c.getPackageManager().queryIntentActivities(main, 0)) {
            if (ri.activityInfo == null || c.getPackageName().equals(ri.activityInfo.packageName)) continue;
            out.add(new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name).flattenToString());
        }
        return out;
    }

    private static int rank(Context c, App a) {
        int k = kind(c, a.component.getPackageName());
        return k == OTHER || k == GAMES || k == WEB ? 9 : k; // MAPS, MUSIC, VIDEO, CHAT
    }

    /** Las del auto, las mas usadas primero y luego por nombre. */
    static List<App> byUse(Context c) {
        List<App> out = chosen(c);
        java.util.Map<App, Integer> uses = new java.util.HashMap<>();
        for (App a : out) uses.put(a, Prefs.opens(c, a.component));
        // sin uso todavia, primero lo propio de un auto; el orden es estable: dentro, por nombre
        Collections.sort(out, (a, b) -> {
            int u = Integer.compare(uses.get(b), uses.get(a));
            return u != 0 ? u : Integer.compare(rank(c, a), rank(c, b));
        });
        return out;
    }

    /** The chosen car apps that are still installed, sorted by name. */
    public static List<App> chosen(Context c) {
        Set<String> want = Prefs.carApps(c);
        List<App> out = new ArrayList<>();
        for (App a : launchable(c)) {
            if (want.contains(a.component.flattenToString())) out.add(a);
        }
        return out;
    }

    public static App find(Context c, ComponentName cn) {
        if (cn == null) return null;
        for (App a : launchable(c)) {
            if (a.component.equals(cn)) return a;
        }
        return null;
    }

    public static Bitmap bitmap(Drawable d, int size) {
        Bitmap b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        d.setBounds(0, 0, size, size);
        d.draw(cv);
        return b;
    }
}
