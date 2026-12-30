package ec.becas.auto;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.TextView;

/**
 * El celular «apagado» mientras BecasAuto se ve en otra pantalla: negro y con el brillo al minimo,
 * tambien sobre la pantalla de bloqueo. No desbloquea nada. Dos toques la quitan; se va sola al
 * terminar.
 */
public final class Reposo extends Activity {
    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable check = this::check;
    private TextView text;
    private int idle;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        WindowManager.LayoutParams p = getWindow().getAttributes();
        p.screenBrightness = 0.01f;
        p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        getWindow().setAttributes(p);
        text = Ui.text(this, "BecasAuto está en otra pantalla\nToca dos veces para usar el celular", 16, false, 0xFF8B8B8B);
        text.setGravity(Gravity.CENTER);
        text.setBackgroundColor(0xFF000000);
        GestureDetector g = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent e) {
                hint();
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                finish();
                return true;
            }
        });
        text.setOnTouchListener((v, e) -> g.onTouchEvent(e));
        setContentView(text);
        hint();
    }

    /** El texto se ve unos segundos y desaparece: negro del todo. */
    private void hint() {
        text.setTextColor(0xFF8B8B8B);
        h.removeCallbacksAndMessages(null);
        h.postDelayed(() -> text.setTextColor(0xFF000000), 5000);
        h.postDelayed(check, 1500);
    }

    private void check() {
        idle = Mirror.elsewhere() ? 0 : idle + 1;
        if (idle >= 3) finish();
        else h.postDelayed(check, 1500);
    }

    @Override
    public void onWindowFocusChanged(boolean on) {
        super.onWindowFocusChanged(on);
        if (on && Build.VERSION.SDK_INT >= 30 && getWindow().getInsetsController() != null) {
            getWindow().getInsetsController().hide(WindowInsets.Type.statusBars());
        }
    }

    @Override
    protected void onDestroy() {
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
