package ec.becas.auto;

import android.content.Context;
import android.os.Build;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.cert.Certificate;
import java.security.spec.PKCS8EncodedKeySpec;

import io.github.muntashirakon.adb.AbsAdbConnectionManager;

/**
 * La llave con la que el celular reconoce a BecasAuto en Depuracion inalambrica. Vive en los
 * archivos privados de la app y no se incluye en copias de seguridad (allowBackup=false).
 */
final class Enlace extends AbsAdbConnectionManager {
    private final PrivateKey key;
    private final Certificate cert;

    Enlace(Context c) throws Exception {
        setApi(Build.VERSION.SDK_INT);
        File k = new File(c.getNoBackupFilesDir(), "llave"), x = new File(c.getNoBackupFilesDir(), "certificado");
        if (!k.isFile() || !x.isFile()) {
            KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
            g.initialize(2048);
            KeyPair p = g.generateKeyPair();
            write(k, p.getPrivate().getEncoded());
            write(x, Certificado.crear(p, "BecasAuto").getEncoded());
        }
        key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(k.toPath())));
        cert = Certificado.leer(Files.readAllBytes(x.toPath()));
    }

    private static void write(File f, byte[] b) throws IOException {
        try (FileOutputStream o = new FileOutputStream(f)) {
            o.write(b);
        }
    }

    @Override
    protected PrivateKey getPrivateKey() {
        return key;
    }

    @Override
    protected Certificate getCertificate() {
        return cert;
    }

    @Override
    protected String getDeviceName() {
        return "BecasAuto";
    }
}
