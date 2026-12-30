package ec.becas.auto.car;

import android.content.ComponentName;
import android.content.Intent;

import androidx.annotation.NonNull;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.Session;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import ec.becas.auto.Apps;
import ec.becas.auto.Mirror;
import ec.becas.auto.Prefs;
import ec.becas.auto.Shell;

/**
 * One car session, one virtual display for its whole life. The root screen is the mirror; the
 * apps grid goes on top of it when no app was shown before (or that app is gone).
 */
public final class AnySession extends Session {
    private Mirror mirror;
    private MirrorScreen screen;

    @NonNull
    @Override
    public Screen onCreateScreen(@NonNull Intent intent) {
        CarContext c = getCarContext();
        Shell.init(c);
        mirror = new Mirror(c, () -> {
            if (screen != null) screen.invalidate();
        }, true);
        screen = new MirrorScreen(c, mirror);
        getLifecycle().addObserver(new DefaultLifecycleObserver() {
            @Override
            public void onDestroy(@NonNull LifecycleOwner owner) {
                mirror.release();
            }
        });
        ComponentName last = Prefs.last(c);
        // sigue donde quedo; si no, el menu de inicio a color
        if (last != null && Apps.find(c, last) != null) mirror.open(last);
        else mirror.openHome();
        return screen;
    }
}
