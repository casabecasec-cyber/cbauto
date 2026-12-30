package ec.becas.auto;

import android.app.ActionBar;
import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.MenuItem;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Help: set-up, what happens while in the car, the limits. */
public final class HelpActivity extends Activity {

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Ayuda");
        ActionBar ab = getActionBar();
        if (ab != null) ab.setDisplayHomeAsUpEnabled(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(8), dp(16), dp(16));

        heading(col, "Preparación");
        para(col, "1. Conectar (una sola vez): con WiFi, toca Conectar, enciende Depuración inalámbrica en Ajustes, elige «Vincular dispositivo con código» y escribe los seis números en la notificación.");
        para(col, "2. Instalar para el auto: BecasAuto se reinstala como la pide Android Auto. Se repite tras cada actualización.");
        para(col, "3. Permite la ubicación todo el tiempo para el modo conducción.");
        para(col, "4. En el auto, abre BecasAuto desde el menú de Android Auto.");

        heading(col, "El motor");
        para(col, "Es la parte que abre tus apps en la pantalla del auto. Usa los mismos permisos que una computadora conectada por USB, solo dentro de tu celular.");
        para(col, "Si reinicias el celular, vuelve a arrancar solo al conectarse a un WiFi conocido. Si no, abre BecasAuto y toca Iniciar.");
        para(col, "Para que no se cierre, la depuración USB queda encendida. Si conectas el celular a una computadora desconocida, no aceptes el aviso de depuración.");
        para(col, "Para quitarlo todo: desinstala BecasAuto, reinicia el celular y apaga las Opciones de desarrollador.");

        heading(col, "En el auto");
        para(col, "El menú de inicio muestra tus apps, las más usadas primero. Las categorías de arriba las filtran.");
        para(col, "La barra lateral tiene Atrás, Apps (vuelve al inicio), Teclado, Cerrar y Ocultar. Si la ocultas, el botón redondo de Android Auto la devuelve.");
        para(col, "Con el auto en marcha solo quedan mapas y música. Lo demás vuelve al detenerte. Es para que no te distraigas: no se puede desactivar.");

        heading(col, "En una computadora o un monitor");
        para(col, "Computadora: en Computadora y monitor toca Encender. En el navegador de la computadora escribe la dirección y el PIN. Las dos deben estar en el mismo WiFi. El clic derecho es Atrás. Marca «Sonido en esta computadora» si quieres oírlo ahí (Android 12 o superior); el celular se queda en silencio mientras tanto.");
        para(col, "Monitor o televisor con Google Cast: conéctalo al mismo WiFi, transmite la pantalla del celular con Google Home y toca Pantalla completa.");
        para(col, "Monitor o televisor con Miracast: toca Buscar y elige la pantalla. El celular pasa a ser el control.");
        para(col, "Se usa en una pantalla a la vez: si abres BecasAuto en el auto, el auto tiene prioridad.");

        para(col, "Puedes apagar la pantalla del celular con su botón: queda bloqueado y BecasAuto sigue. Para usarlo mientras tanto, presiona el botón dos veces seguidas. En Samsung es distinto: el celular muestra una pantalla negra; déjalo así y tócala dos veces para usarlo.");

        heading(col, "Fondo de pantalla");
        para(col, "En la pantalla principal toca Fondo de pantalla: el auto futurista, una imagen tuya o el fondo sin animación.");

        heading(col, "Imagen y fluidez");
        para(col, "Si notas retraso, deja ⋮ → Resolución de imagen en «La del auto». Para video más nítido con el auto estacionado, prueba 720p o 1080p.");
        para(col, "La conexión la hace Android Auto: Bluetooth encuentra el auto y WiFi lleva la imagen. Ten los dos encendidos.");

        heading(col, "Autos con perilla");
        para(col, "Elige el botón ✥ de Android Auto: aparece un anillo que se mueve con la perilla. Si tu auto no muestra ese botón, activa ⋮ → Botones de puntero.");

        heading(col, "Límites");
        para(col, "Las apps que protegen su pantalla (bancos, Netflix y similares) se ven en negro.");
        para(col, "Las apps abiertas en el auto no piden el bloqueo del celular.");
        para(col, "Probar no está disponible mientras el auto muestra BecasAuto.");

        heading(col, "Licencia");
        para(col, "BecasAuto es una versión modificada de AnyAuto (© 2026 GitMag) e incluye LibADB y SPAKE2-Java (© Muntashir Al-Islam) y el método de UnknownAuto (© 2026 GitMag). Es software libre bajo la licencia GPL 3.0, sin garantía.");

        ScrollView scroll = new ScrollView(this);
        scroll.addView(col);
        scroll.setClipToPadding(false);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            int top = Build.VERSION.SDK_INT >= 30
                    ? insets.getInsets(WindowInsets.Type.systemBars()).top
                    : insets.getSystemWindowInsetTop();
            int bottom = Build.VERSION.SDK_INT >= 30
                    ? insets.getInsets(WindowInsets.Type.systemBars()).bottom
                    : insets.getSystemWindowInsetBottom();
            v.setPadding(0, top, 0, bottom);
            return insets;
        });
        setContentView(scroll);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) {
            finish();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void heading(LinearLayout col, String s) {
        TextView t = Ui.text(this, s, 16, true, Ui.text(this));
        t.setPadding(0, dp(20), 0, dp(4));
        col.addView(t);
    }

    private void para(LinearLayout col, String s) {
        TextView t = Ui.text(this, s, 14, false, Ui.text2(this));
        t.setPadding(0, dp(4), 0, dp(4));
        t.setLineSpacing(0, 1.15f);
        col.addView(t);
    }

    private int dp(float v) {
        return Ui.dp(this, v);
    }
}
