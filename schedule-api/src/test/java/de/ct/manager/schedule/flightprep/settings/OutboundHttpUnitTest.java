package de.ct.manager.schedule.flightprep.settings;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Map;

import org.apache.hc.client5.http.DnsResolver;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Addresses of administrators must not lead into the network of the server. */
class OutboundHttpUnitTest {

    @ParameterizedTest
    @ValueSource(strings = { "127.0.0.1", "10.1.2.3", "172.16.0.1", "172.31.255.255", "192.168.1.1", "169.254.169.254", "0.0.0.0", "100.64.0.1", "192.0.0.1", "192.0.2.1", "198.18.0.1",
            "198.51.100.7", "203.0.113.9", "224.0.0.1", "240.0.0.1", "255.255.255.255", "::1", "::", "fe80::1", "fc00::1", "fd12:3456::1", "ff02::1", "::ffff:10.0.0.1", "2002:0a00:0001::1",
            "2001:0:1::1", "2001:db8::1", "64:ff9b::a00:1" })
    void testRefusesInternalAndReservedAddresses(String address) throws Exception {
        assertThat(OutboundHttp.isPublic(InetAddress.getByName(address))).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = { "1.1.1.1", "172.32.0.1", "100.128.0.1", "141.38.2.2", "2a01:4f8::1", "2001:4860:4860::8888" })
    void testAdmitsPublicAddresses(String address) throws Exception {
        assertThat(OutboundHttp.isPublic(InetAddress.getByName(address))).isTrue();
    }

    @Test
    void testChecksWhereTheNameLeads() throws Exception {
        try (var http = closing(new OutboundHttp(names("1.1.1.1", "192.168.1.1")))) {
            assertError(http.http, "https://looks-public.example.com/", InterfaceError.NOT_ALLOWED);
        }
        try (var http = closing(new OutboundHttp(names()))) {
            assertError(http.http, "https://unknown.example.com/", InterfaceError.UNREACHABLE);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = { "http://example.com/", "file:///etc/passwd", "ftp://example.com/", "https:/nothing" })
    void testOnlyHttps(String address) throws Exception {
        try (var http = closing(new OutboundHttp(names("1.1.1.1")))) {
            assertError(http.http, address, InterfaceError.NOT_ALLOWED);
        }
    }

    private static void assertError(OutboundHttp http, String address, InterfaceError error) {
        assertThatThrownBy(() -> http.get(URI.create(address), Map.of(), 100)).isInstanceOfSatisfying(InterfaceException.class, e -> assertThat(e.error()).isEqualTo(error));
    }

    private record Closing(OutboundHttp http) implements AutoCloseable {
        @Override
        public void close() throws Exception {
            http.close();
        }
    }

    private static Closing closing(OutboundHttp http) {
        return new Closing(http);
    }

    private static DnsResolver names(String... addresses) {
        return new DnsResolver() {
            @Override
            public InetAddress[] resolve(String host) throws UnknownHostException {
                if (addresses.length == 0) {
                    throw new UnknownHostException(host);
                }
                InetAddress[] found = new InetAddress[addresses.length];
                for (int i = 0; i < addresses.length; i++) {
                    found[i] = InetAddress.getByName(addresses[i]);
                }
                return found;
            }

            @Override
            public String resolveCanonicalHostname(String host) {
                return host;
            }
        };
    }
}
