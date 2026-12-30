package ec.becas.auto;

import android.app.Activity;
import android.content.ComponentName;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.provider.Settings;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Vuelve a instalar BecasAuto como la pide Android Auto: con el instalador del sistema y Google
 * Play como origen. El metodo es el de UnknownAuto (Copyright (c) 2026 GitMag, licencia MIT). La
 * clase es tambien el ContentProvider que le presta al instalador el APK propio, solo de lectura.
 */
public final class Instalar extends ContentProvider {
    private static final String VENDING = "com.android.vending", APK = "application/vnd.android.package-archive";
    private static final Uri URI = Uri.parse("content://ec.becas.auto.apk/BecasAuto.apk");
    static final int REQUEST = 51;

    /** null si el instalador se abrio; si no, que hacer. */
    static String begin(Activity a) {
        SharedPreferences sp = a.getSharedPreferences("instalar", Activity.MODE_PRIVATE);
        boolean direct = sp.getBoolean("directo", false);
        // Algunos Android 17 solo guardan el origen si el instalador lo abre la propia app, y otros
        // solo si lo abre el shell. Si el intento anterior se instalo pero sin la marca, se cambia.
        try {
            long tried = sp.getLong("intento", 0);
            if (tried > 0 && a.getPackageManager().getPackageInfo(a.getPackageName(), 0).lastUpdateTime > tried) {
                direct = !direct;
            }
        } catch (PackageManager.NameNotFoundException e) {
            // es esta misma app
        }
        sp.edit().putBoolean("directo", direct).putLong("intento", System.currentTimeMillis()).commit();
        // Android 14 y anteriores revisan ademas el permiso de la app que lo pide
        boolean old = Build.VERSION.SDK_INT <= 34 || direct;
        if (old && !a.getPackageManager().canRequestPackageInstalls()) {
            a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            return "Activa «Permitir de esta fuente» y vuelve a tocar Instalar.";
        }
        IDisplayService s = Shell.service();
        if (s == null && !direct) return "Primero conecta el motor.";
        ComponentName sys = installer(a);
        if (sys == null) return "No se encontró el instalador de este celular.";
        a.grantUriPermission(sys.getPackageName(), URI, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        Intent i = new Intent(Intent.ACTION_INSTALL_PACKAGE).setComponent(sys).setDataAndType(URI, APK)
                .putExtra("android.intent.extra.INSTALLER_PACKAGE_NAME", VENDING)
                .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
                .putExtra("android.intent.extra.INSTALL_REASON", 1)
                .putExtra("android.intent.extra.REFERRER_NAME", "android-app://" + VENDING)
                .putExtra(Intent.EXTRA_RETURN_RESULT, old);
        if (direct) {
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    .putExtra("android.content.pm.extra.VERIFICATION_INSTALLER_PACKAGE", VENDING)
                    .putExtra(Intent.EXTRA_REFERRER, Uri.parse("android-app://" + VENDING))
                    .putExtra("android.content.pm.extra.REQUEST_UPDATE_OWNERSHIP", true);
            a.startActivityForResult(i, REQUEST);
            return null;
        }
        IBinder me = old ? a.getWindow().getAttributes().token : null;
        try {
            String r = s.startInstaller(i, me, old ? REQUEST : -1);
            return "ok".equals(r) ? null : "No se abrió el instalador: " + r;
        } catch (android.os.RemoteException e) {
            Shell.lost(s);
            return "Se cortó la conexión con el motor. Inténtalo otra vez.";
        }
    }

    /** El instalador del sistema: el de Google, si no el de AOSP, si no el del fabricante. */
    private static ComponentName installer(Activity a) {
        ComponentName best = null;
        int rank = 9;
        for (ResolveInfo r : a.getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_INSTALL_PACKAGE).setDataAndType(URI, APK), PackageManager.MATCH_DEFAULT_ONLY)) {
            if ((r.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) == 0) continue;
            String p = r.activityInfo.packageName;
            int k = p.equals("com.google.android.packageinstaller") ? 0 : p.equals("com.android.packageinstaller") ? 1 : 2;
            if (k < rank) {
                rank = k;
                best = new ComponentName(p, r.activityInfo.name);
            }
        }
        return best;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(new File(getContext().getPackageCodePath()), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri u, String[] cols, String s, String[] args, String order) {
        if (cols == null) cols = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = "BecasAuto.apk";
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = new File(getContext().getPackageCodePath()).length();
        }
        MatrixCursor c = new MatrixCursor(cols, 1);
        c.addRow(row);
        return c;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri u) {
        return APK;
    }

    @Override
    public Uri insert(Uri u, ContentValues v) {
        return null;
    }

    @Override
    public int delete(Uri u, String s, String[] a) {
        return 0;
    }

    @Override
    public int update(Uri u, ContentValues v, String s, String[] a) {
        return 0;
    }
}
