package com.querymitra.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.util.Collection;
import java.util.HexFormat;

/**
 * Turns a CA certificate in PEM format into a Java truststore file.
 *
 * <p>Cloud providers give you their CA as a .pem file, but the MySQL driver only reads Java
 * truststores. Doing the conversion here saves the user from running keytool by hand.
 */
public final class TrustStoreBuilder {

    /** Where the truststore was written and the random password protecting it. */
    public record TrustStore(Path path, String password) {
    }

    private TrustStoreBuilder() {
    }

    public static TrustStore fromPem(Path pemFile) {
        if (!Files.isReadable(pemFile)) {
            throw new IllegalArgumentException("DB_SSL_CA file not found or not readable: " + pemFile);
        }
        try (InputStream in = Files.newInputStream(pemFile)) {
            Collection<? extends Certificate> certs =
                    CertificateFactory.getInstance("X.509").generateCertificates(in);
            if (certs.isEmpty()) {
                throw new IllegalArgumentException("DB_SSL_CA contains no certificates: " + pemFile);
            }

            KeyStore store = KeyStore.getInstance("PKCS12");
            store.load(null, null); // start empty
            int i = 0;
            for (Certificate cert : certs) {
                store.setCertificateEntry("ca-" + i++, cert);
            }

            String password = randomPassword();
            Path file = Files.createTempFile("querymitra-truststore", ".p12");
            file.toFile().deleteOnExit();
            try (OutputStream out = Files.newOutputStream(file)) {
                store.store(out, password.toCharArray());
            }
            return new TrustStore(file, password);
        } catch (IOException | java.security.GeneralSecurityException e) {
            throw new IllegalArgumentException("Could not read DB_SSL_CA as a PEM certificate: " + pemFile, e);
        }
    }

    private static String randomPassword() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
