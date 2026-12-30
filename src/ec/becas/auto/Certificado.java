package ec.becas.auto;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;

/**
 * Un certificado X.509 autofirmado, escrito a mano en DER: la depuracion inalambrica lo pide para
 * TLS y Android no trae como crearlo sin una libreria grande.
 */
final class Certificado {
    private Certificado() {
    }

    // sha256WithRSAEncryption, NULL
    private static final byte[] ALG = tlv(0x30, join(new byte[]{0x06, 0x09, 0x2A, (byte) 0x86, 0x48, (byte) 0x86,
            (byte) 0xF7, 0x0D, 0x01, 0x01, 0x0B}, new byte[]{0x05, 0x00}));

    static X509Certificate crear(KeyPair k, String nombre) throws GeneralSecurityException {
        byte[] cn = tlv(0x30, tlv(0x31, tlv(0x30, join(new byte[]{0x06, 0x03, 0x55, 0x04, 0x03},
                tlv(0x0C, nombre.getBytes(StandardCharsets.UTF_8))))));
        byte[] validez = tlv(0x30, join(tlv(0x17, ascii("200101000000Z")), tlv(0x18, ascii("20560101000000Z"))));
        byte[] tbs = tlv(0x30, join(
                tlv(0xA0, new byte[]{0x02, 0x01, 0x02}), // version 3
                tlv(0x02, new BigInteger(63, new SecureRandom()).add(BigInteger.ONE).toByteArray()),
                ALG, cn, validez, cn,
                k.getPublic().getEncoded()));
        Signature s = Signature.getInstance("SHA256withRSA");
        s.initSign(k.getPrivate());
        s.update(tbs);
        byte[] der = tlv(0x30, join(tbs, ALG, tlv(0x03, join(new byte[]{0}, s.sign()))));
        return leer(der);
    }

    static X509Certificate leer(byte[] der) throws GeneralSecurityException {
        return (X509Certificate) CertificateFactory.getInstance("X.509")
                .generateCertificate(new ByteArrayInputStream(der));
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.US_ASCII);
    }

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (byte[] p : parts) o.write(p, 0, p.length);
        return o.toByteArray();
    }

    private static byte[] tlv(int tag, byte[] v) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write(tag);
        if (v.length < 128) {
            o.write(v.length);
        } else {
            int n = v.length < 256 ? 1 : v.length < 65536 ? 2 : 3;
            o.write(0x80 | n);
            for (int i = n - 1; i >= 0; i--) o.write(v.length >> (8 * i));
        }
        o.write(v, 0, v.length);
        return o.toByteArray();
    }
}
