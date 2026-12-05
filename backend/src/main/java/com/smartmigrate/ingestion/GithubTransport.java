package com.smartmigrate.ingestion;

import org.eclipse.jgit.transport.Transport;
import org.eclipse.jgit.transport.TransportHttp;
import org.eclipse.jgit.transport.http.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.TimeUnit;

final class GithubTransport implements HttpConnectionFactory {
    private static final long MAX_HTTP_BYTES = 52L * 1024 * 1024;
    private final long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(90);
    private long remaining = MAX_HTTP_BYTES;

    void configure(Transport transport) {
        if (transport instanceof TransportHttp http) http.setHttpConnectionFactory(this);
    }

    @Override
    public HttpConnection create(URL url) throws IOException {
        return create(url, Proxy.NO_PROXY);
    }

    @Override
    public HttpConnection create(URL url, Proxy ignored) throws IOException {
        if (!url.getProtocol().equals("https") || !url.getHost().equalsIgnoreCase("github.com")
                || url.getUserInfo() != null || url.getPort() != -1) {
            throw new IOException("Hôte Git interdit.");
        }
        check(0);
        return new JDKHttpConnection(url, Proxy.NO_PROXY) {
            @Override
            public void setInstanceFollowRedirects(boolean follow) {
                super.setInstanceFollowRedirects(false);
            }

            @Override
            public int getResponseCode() throws IOException {
                check(0);
                int status = super.getResponseCode();
                if (status >= 300 && status < 400) throw new IOException("Redirection Git refusée.");
                return status;
            }

            @Override
            public InputStream getInputStream() throws IOException {
                return new FilterInputStream(super.getInputStream()) {
                    @Override public int read() throws IOException {
                        check(0);
                        int value = in.read();
                        if (value != -1) check(1);
                        return value;
                    }

                    @Override public int read(byte[] b, int off, int len) throws IOException {
                        check(0);
                        int count = in.read(b, off, len);
                        if (count > 0) check(count);
                        return count;
                    }
                };
            }
        };
    }

    private void check(int consumed) throws IOException {
        remaining -= consumed;
        if (remaining < 0 || System.nanoTime() - deadline >= 0) {
            throw new IOException("Limite de transfert Git atteinte.");
        }
    }
}
