package de.ct.manager.schedule.flightprep.settings;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.Map;

import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.SystemDefaultDnsResolver;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

/**
 * Reads the addresses administrators of the clubs enter, so it must not become a way into the network of the server: only
 * https, only public addresses (checked where the name is resolved, so the connection goes to exactly what was checked), no
 * redirects, limits for time and size. Neither addresses with their query nor headers are logged, they may hold a key.
 */
@Component
public class OutboundHttp {

    /** Generic on purpose, some interfaces ask for a name. */
    private static final String USER_AGENT = "club-management-tool";
    /** For a whole answer, also one that trickles in. */
    private static final Duration DEADLINE = Duration.ofMinutes(2);

    private final CloseableHttpClient client;

    @Autowired
    public OutboundHttp() {
        this(SystemDefaultDnsResolver.INSTANCE);
    }

    OutboundHttp(DnsResolver names) {
        client = HttpClientBuilder.create()
                .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create().setDnsResolver(new PublicOnly(names))
                        .setDefaultConnectionConfig(ConnectionConfig.custom().setConnectTimeout(Timeout.ofSeconds(5)).setSocketTimeout(Timeout.ofSeconds(30)).build()).build())
                .setDefaultRequestConfig(RequestConfig.custom().setResponseTimeout(Timeout.ofSeconds(30)).build())
                .disableRedirectHandling().disableAutomaticRetries().disableCookieManagement().disableAuthCaching().setUserAgent(USER_AGENT).build();
    }

    public byte[] get(URI address, Map<String, String> headers, int maxBytes) throws InterfaceException {
        if (!"https".equalsIgnoreCase(address.getScheme()) || address.getHost() == null) {
            throw new InterfaceException(InterfaceError.NOT_ALLOWED);
        }
        HttpGet request = new HttpGet(address);
        headers.forEach(request::setHeader);
        try {
            return client.execute(request, response -> {
                InterfaceError error = errorOf(response.getCode());
                if (error != null) {
                    throw new InterfaceIOException(error);
                }
                return read(response.getEntity(), maxBytes);
            });
        } catch (InterfaceIOException e) {
            throw new InterfaceException(e.error);
        } catch (NotPublicException e) {
            throw new InterfaceException(InterfaceError.NOT_ALLOWED);
        } catch (IOException e) {
            throw new InterfaceException(InterfaceError.UNREACHABLE);
        }
    }

    private static InterfaceError errorOf(int status) {
        return switch (status) {
            case 200, 204 -> null;
            case 401, 403 -> InterfaceError.REFUSED;
            case 429 -> InterfaceError.RATE_LIMITED;
            default -> status >= 500 ? InterfaceError.UNREACHABLE : InterfaceError.INVALID;
        };
    }

    private static byte[] read(HttpEntity entity, int maxBytes) throws IOException {
        if (entity == null) {
            return new byte[0];
        }
        long end = System.nanoTime() + DEADLINE.toNanos();
        var result = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[16_384];
        // counts what is unpacked, so a small compressed answer cannot fill the memory
        try (InputStream content = entity.getContent()) {
            for (int read = content.read(buffer); read >= 0; read = content.read(buffer)) {
                if (result.size() + read > maxBytes) {
                    throw new InterfaceIOException(InterfaceError.INVALID);
                }
                if (System.nanoTime() > end) {
                    throw new InterfaceIOException(InterfaceError.UNREACHABLE);
                }
                result.write(buffer, 0, read);
            }
        }
        return result.toByteArray();
    }

    @PreDestroy
    void close() throws IOException {
        client.close();
    }

    private static final class InterfaceIOException extends IOException {
        private static final long serialVersionUID = 1L;
        private final InterfaceError error;

        InterfaceIOException(InterfaceError error) {
            super(error.name());
            this.error = error;
        }
    }

    private static final class NotPublicException extends UnknownHostException {
        private static final long serialVersionUID = 1L;
    }

    /** One internal address is enough to refuse the name. */
    private record PublicOnly(DnsResolver names) implements DnsResolver {

        @Override
        public InetAddress[] resolve(String host) throws UnknownHostException {
            InetAddress[] addresses = names.resolve(host);
            for (InetAddress address : addresses) {
                if (!isPublic(address)) {
                    throw new NotPublicException();
                }
            }
            return addresses;
        }

        @Override
        public String resolveCanonicalHostname(String host) throws UnknownHostException {
            return names.resolveCanonicalHostname(host);
        }
    }

    /** Without the networks reserved for something else than the public internet (IANA special purpose registries). */
    static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress() || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        int first = bytes[0] & 0xFF;
        int second = bytes[1] & 0xFF;
        int third = bytes[2] & 0xFF;
        if (bytes.length == 4) {
            return first != 0 && first < 224 // "this" network, multicast and reserved
                    && !(first == 100 && second >= 64 && second < 128) // carrier grade NAT
                    && !(first == 192 && second == 0 && (third == 0 || third == 2))
                    && !(first == 198 && (second == 18 || second == 19 || (second == 51 && third == 100)))
                    && !(first == 203 && second == 0 && third == 113);
        }
        // only global unicast, without the ranges that carry an IPv4 address (6to4, Teredo) and the documentation
        return (first & 0xE0) == 0x20 && !(first == 0x20 && second == 0x02)
                && !(first == 0x20 && second == 0x01 && (third < 0x02 || (third == 0x0D && (bytes[3] & 0xFF) == 0xB8)));
    }
}
