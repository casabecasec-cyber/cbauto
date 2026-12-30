package ec.becas.auto;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;

/**
 * BecasAuto a pantalla completa en el propio celular, en horizontal: con Google Cast se transmite
 * la pantalla del celular, y asi en el monitor o televisor se ve solo BecasAuto.
 */
public final class Completa extends Activity implements SurfaceHolder.Callback {
    private Mirror mirror;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Shell.init(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        mirror = new Mirror(this, () -> { }, false);
        mirror.asDesk(true);
        SurfaceView v = new SurfaceView(this);
        v.getHolder().addCallback(this);
        v.setOnTouchListener((x, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE || a == MotionEvent.ACTION_UP
                    || a == MotionEvent.ACTION_CANCEL) mirror.deskTouch(a, e.getX(), e.getY());
            return true;
        });
        setContentView(v);
        if (Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController() != null) {
            getWindow().getInsetsController().hide(WindowInsets.Type.systemBars());
            getWindow().getInsetsController().setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        }
    }

    @Override
    protected void onDestroy() {
        mirror.release();
        super.onDestroy();
    }

    @Override
    public void surfaceCreated(SurfaceHolder h) {
    }

    @Override
    public void surfaceChanged(SurfaceHolder h, int f, int w, int height) {
        mirror.surface(h.getSurface(), w, height, Math.max(160, height * 160 / 480));
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder h) {
        mirror.surfaceGone();
    }
}
