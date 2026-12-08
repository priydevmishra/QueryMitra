package com.querymitra.config;

/** The TLS modes we allow. The names match MySQL Connector/J's sslMode values. */
public enum SslMode {
    /** No encryption. Only for a database on the same machine or Docker network. */
    DISABLED,
    /** Encrypted, but the server's certificate is not checked. */
    REQUIRED,
    /** Encrypted, and the certificate must be signed by a trusted CA. */
    VERIFY_CA,
    /** Like VERIFY_CA, and the host name must match the certificate. The default. */
    VERIFY_IDENTITY;

    /** True when the server's certificate is actually checked. */
    public boolean verifiesCertificate() {
        return this == VERIFY_CA || this == VERIFY_IDENTITY;
    }
}
