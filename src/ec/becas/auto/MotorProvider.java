package ec.becas.auto;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.IBinder;

/** Por aqui entrega el motor su binder. Solo se acepta del usuario shell (o root). */
public final class MotorProvider extends ContentProvider {
    static final String AUTHORITY = "ec.becas.auto.motor", DELIVER = "entregar", BINDER = "motor", OK = "ok";

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        int uid = Binder.getCallingUid();
        if (uid != 2000 && uid != 0) throw new SecurityException("solo el motor");
        if (!DELIVER.equals(method) || extras == null) return null;
        IBinder b = extras.getBinder(BINDER);
        Bundle r = new Bundle();
        r.putBoolean(OK, b != null && Shell.own(getContext(), b));
        return r;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
        return null;
    }

    @Override
    public String getType(Uri u) {
        return null;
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
