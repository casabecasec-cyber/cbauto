package ec.becas.auto;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ImageDecoder;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/**
 * El fondo del menu de inicio: un auto futurista original (sin marca) que avanza hacia el
 * atardecer, o la imagen que elija la persona. Se anima solo mientras se ve.
 */
final class Fondo extends View {
    private static final long FRAME_MS = 33;
    private static final float HORIZON = 560f / 1080f;
    private final Paint img = new Paint(Paint.FILTER_BITMAP_FLAG), line = new Paint(Paint.ANTI_ALIAS_FLAG),
            shade = new Paint(), glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect src = new Rect();
    private final RectF dst = new RectF();
    private Bitmap city, car, own;
    private boolean moving;
    private int lines;

    private boolean still;

    Fondo(Context c) {
        super(c);
        reload();
    }

    /** Sin animar: la pantalla del celular no gasta bateria en ello. */
    Fondo still() {
        still = true;
        moving = false;
        return this;
    }

    // ------------------------------------------------------------------ ajustes

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("fondo", Context.MODE_PRIVATE);
    }

    private static File file(Context c) {
        return new File(c.getFilesDir(), "fondo.jpg");
    }

    static boolean isOwn(Context c) {
        return file(c).isFile();
    }

    static boolean animated(Context c) {
        return prefs(c).getBoolean("animado", true);
    }

    static void setAnimated(Context c, boolean on) {
        prefs(c).edit().putBoolean("animado", on).putLong("cambio", System.nanoTime()).apply();
    }

    /** Cambia cada vez que cambia el fondo. */
    static long stamp(Context c) {
        return prefs(c).getLong("cambio", 0);
    }

    static void useDefault(Context c) {
        file(c).delete();
        prefs(c).edit().putLong("cambio", System.nanoTime()).apply();
    }

    /** Guarda una copia reducida: el original puede medir decenas de megapixeles. */
    static void use(Context c, Uri u) throws IOException {
        Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), u), (d, info, s) -> {
            d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            float k = Math.min(1f, 1920f / Math.max(info.getSize().getWidth(), info.getSize().getHeight()));
            d.setTargetSize(Math.max(1, Math.round(info.getSize().getWidth() * k)),
                    Math.max(1, Math.round(info.getSize().getHeight() * k)));
        });
        File tmp = new File(c.getFilesDir(), "fondo.tmp");
        try (FileOutputStream o = new FileOutputStream(tmp)) {
            b.compress(Bitmap.CompressFormat.JPEG, 90, o);
        }
        if (!tmp.renameTo(file(c))) throw new IOException("no se pudo guardar");
        prefs(c).edit().putLong("cambio", System.nanoTime()).apply();
    }

    void reload() {
        Context c = getContext();
        own = isOwn(c) ? BitmapFactory.decodeFile(file(c).getPath()) : null;
        if (own == null && city == null) {
            city = BitmapFactory.decodeResource(getResources(), R.drawable.fondo_ciudad);
            car = BitmapFactory.decodeResource(getResources(), R.drawable.fondo_auto);
        }
        moving = animated(c) && !still;
        invalidate();
    }

    // ------------------------------------------------------------------ dibujo

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        shade.setShader(new LinearGradient(0, 0, 0, h, new int[]{0x99070316, 0x00070316, 0x00070316, 0xB3070316},
                new float[]{0, .3f, .62f, 1}, Shader.TileMode.CLAMP));
    }

    /** La imagen llena la vista sin deformarse; devuelve donde quedo entera. */
    private RectF cover(Canvas cv, Bitmap b, float zoom, float anchorY) {
        float w = getWidth(), h = getHeight();
        float k = Math.max(w / b.getWidth(), h / b.getHeight()) * zoom;
        float bw = b.getWidth() * k, bh = b.getHeight() * k;
        float x = (w - bw) / 2, y = (h - bh) * anchorY;
        src.set(0, 0, b.getWidth(), b.getHeight());
        dst.set(x, y, x + bw, y + bh);
        cv.drawBitmap(b, src, dst, img);
        return dst;
    }

    @Override
    protected void onDraw(Canvas cv) {
        float t = moving ? (SystemClock.uptimeMillis() % 3_600_000L) / 1000f : 0;
        if (own != null) {
            // la imagen propia respira despacio
            cover(cv, own, 1.04f + .025f * (float) Math.sin(t * .18f), .5f);
            cv.drawColor(0x59070316);
            sparks(cv, t);
        } else {
            RectF r = cover(cv, city, 1.0f, .55f);
            float hz = r.top + r.height() * HORIZON, cx = getWidth() / 2f, bottom = getHeight();
            road(cv, t, cx, hz, bottom);
            // el auto: nunca mas alto que la mitad de la pantalla
            float ch = Math.min(getHeight() * .56f, getWidth() * .3f), cw = ch * car.getWidth() / car.getHeight();
            float bob = (float) Math.sin(t * 2.1f) * ch * .006f, sway = (float) Math.sin(t * .35f) * cw * .02f;
            float y = Math.min(bottom - ch * .92f, hz - ch * .16f) + bob;
            // luz que late bajo el auto y tras los faros
            float pulse = .5f + .5f * (float) Math.sin(t * 1.7f);
            glow.setShader(new android.graphics.RadialGradient(cx + sway, y + ch * .62f, cw * .62f,
                    new int[]{((int) (70 + 60 * pulse) << 24) | 0xFF2D78, 0x00FF2D78}, null, Shader.TileMode.CLAMP));
            cv.drawCircle(cx + sway, y + ch * .62f, cw * .62f, glow);
            src.set(0, 0, car.getWidth(), car.getHeight());
            dst.set(cx - cw / 2 + sway, y, cx + cw / 2 + sway, y + ch);
            cv.drawBitmap(car, src, dst, img);
        }
        cv.drawRect(0, 0, getWidth(), getHeight(), shade);
        if (moving && isShown()) postInvalidateDelayed(FRAME_MS);
    }

    /** Lineas del camino que vienen del horizonte, con perspectiva. */
    private void road(Canvas cv, float t, float cx, float hz, float bottom) {
        float depth = bottom - hz, w = getWidth();
        line.setStyle(Paint.Style.STROKE);
        for (int i = -9; i <= 9; i++) {
            if (i == 0) continue;
            line.setColor(Math.abs(i) == 3 ? 0xB322D3EE : 0x337C6BD0);
            line.setStrokeWidth(Math.abs(i) == 3 ? 3 : 1.5f);
            cv.drawLine(cx + i * w * .012f, hz, cx + i * w * .2f, bottom, line);
        }
        for (int i = 0; i < 12; i++) {
            float z = ((i / 12f) + t * .22f) % 1f, p = z * z * z; // cerca del horizonte van juntas
            line.setColor(((int) (20 + 110 * z) << 24) | 0xC084FC);
            line.setStrokeWidth(1 + 3 * p);
            float y = hz + depth * p;
            cv.drawLine(0, y, w, y, line);
        }
        // destellos que pasan a los lados
        line.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 10; i++) {
            float z = ((i * .37f) + t * (.35f + i % 3 * .09f)) % 1f, p = z * z * z, q = Math.max(0, z - .06f);
            q = q * q * q;
            float side = (i % 2 == 0 ? 1 : -1) * w * (.26f + .045f * (i % 5));
            line.setColor(((int) (230 * z) << 24) | (i % 3 == 0 ? 0x67E8F9 : i % 3 == 1 ? 0xF0ABFC : 0xFDE68A));
            line.setStrokeWidth(1.5f + 6 * p);
            cv.drawLine(cx + side * (.06f + 2.2f * q), hz + depth * q, cx + side * (.06f + 2.2f * p), hz + depth * p, line);
        }
        line.setStrokeCap(Paint.Cap.BUTT);
    }

    /** Polvo de luz que sube, sobre la imagen propia. */
    private void sparks(Canvas cv, float t) {
        glow.setShader(null);
        for (int i = 0; i < 26; i++) {
            float z = ((i * .618f) + t * (.02f + (i % 5) * .006f)) % 1f;
            float x = getWidth() * ((i * .377f) % 1f) + 14 * (float) Math.sin(t * .6f + i);
            int a = (int) (150 * Math.sin(Math.PI * z));
            glow.setColor((a << 24) | (i % 2 == 0 ? 0xA5F3FC : 0xF5D0FE));
            cv.drawCircle(x, getHeight() * (1 - z), 1.5f + i % 4, glow);
        }
    }
}
