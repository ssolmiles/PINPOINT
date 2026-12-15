package com.pinpoint.util;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.security.KeyStore;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * TLS for outgoing connections (address lookup, SMTP). Trusts Java's own certificate authorities and, on
 * Windows, also the ones Windows trusts, which is what browsers on the same computer use. This matters where
 * antivirus HTTPS scanning (Avast, Kaspersky, ...) re-signs connections with a root that only Windows knows.
 * Certificates are always checked; nothing is accepted that neither store trusts.
 */
public final class Tls {
    private static final SSLContext CONTEXT = build();

    private Tls() { }

    public static SSLContext context() {
        return CONTEXT;
    }

    private static SSLContext build() {
        try {
            List<X509TrustManager> managers = new ArrayList<>();
            managers.add(trustManager(null));                       // Java's cacerts
            if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")) {
                try {
                    KeyStore windows = KeyStore.getInstance("Windows-ROOT");
                    windows.load(null, null);
                    managers.add(trustManager(windows));
                } catch (Exception e) {
                    System.err.println("[tls] Windows certificate store unavailable: " + e.getMessage());
                }
            }
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, new TrustManager[] {new AnyOf(managers)}, null);
            return ctx;
        } catch (Exception e) {
            throw new IllegalStateException("TLS setup failed", e);
        }
    }

    private static X509TrustManager trustManager(KeyStore store) throws Exception {
        TrustManagerFactory f = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        f.init(store);
        for (TrustManager tm : f.getTrustManagers()) if (tm instanceof X509TrustManager x) return x;
        throw new IllegalStateException("No X509 trust manager");
    }

    /** Accepts a server certificate chain if any of the stores validates it. */
    private record AnyOf(List<X509TrustManager> managers) implements X509TrustManager {
        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            CertificateException last = null;
            for (X509TrustManager m : managers) {
                try {
                    m.checkServerTrusted(chain, authType);
                    return;
                } catch (CertificateException e) {
                    last = e;
                }
            }
            throw last != null ? last : new CertificateException("Untrusted server certificate");
        }

        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            managers.get(0).checkClientTrusted(chain, authType);
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            List<X509Certificate> all = new ArrayList<>();
            for (X509TrustManager m : managers) all.addAll(List.of(m.getAcceptedIssuers()));
            return all.toArray(new X509Certificate[0]);
        }
    }
}
