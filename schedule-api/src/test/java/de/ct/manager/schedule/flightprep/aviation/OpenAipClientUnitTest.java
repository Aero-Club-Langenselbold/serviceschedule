package de.ct.manager.schedule.flightprep.aviation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import de.ct.manager.schedule.flightprep.settings.InterfaceError;
import de.ct.manager.schedule.flightprep.settings.InterfaceException;
import de.ct.manager.schedule.flightprep.settings.InterfaceSettings.Connection;
import de.ct.manager.schedule.flightprep.settings.OutboundHttp;

class OpenAipClientUnitTest {

    private static final Connection CONNECTION = new Connection("https://openaip.example.com/api/", Optional.of("key"));

    private final OutboundHttp http = mock(OutboundHttp.class);
    private final OpenAipClient client = new OpenAipClient(http, new OpenAipReader(), 1);

    private static byte[] page(int pages, String... items) {
        return ("{\"totalPages\":" + pages + ",\"items\":[" + String.join(",", items) + "]}").getBytes(StandardCharsets.UTF_8);
    }

    private static String airspace(String id) {
        return ("{'_id':'" + id + "','type':4,'icaoClass':3,'lowerLimit':{'value':0,'unit':1,'referenceDatum':0},'upperLimit':{'value':100,'unit':6,'referenceDatum':2},"
                + "'geometry':{'type':'Polygon','coordinates':[[[9,50],[9.1,50],[9.1,50.1],[9,50]]]}}").replace('\'', '"');
    }

    @Test
    void testReadsEveryPageOfEveryCountryAndTriesAgainAfterTooManyRequests() throws Exception {
        List<String> asked = new ArrayList<>();
        when(http.get(any(), eq(Map.of("x-openaip-api-key", "key")), anyInt())).thenAnswer(call -> {
            String address = call.getArgument(0, URI.class).toString();
            asked.add(address);
            if (asked.size() == 1) {
                throw new InterfaceException(InterfaceError.RATE_LIMITED);
            }
            if (address.contains("/airspaces?country=DE")) {
                return address.endsWith("&page=1") ? page(2, airspace("a"), airspace("b")) : page(2, airspace("c"));
            }
            // at the border: the same record again
            return address.contains("/airspaces?country=AT") ? page(1, airspace("c")) : page(0);
        });

        AviationData data = client.load(CONNECTION);

        assertThat(data.airspaces()).extracting(AviationData.Airspace::id).containsExactly("a", "b", "c");
        assertThat(asked).hasSize(3 * OpenAipClient.COUNTRIES.size() + 2);
        assertThat(asked.get(1)).isEqualTo(asked.get(0)).startsWith("https://openaip.example.com/api/airspaces?country=DE&");
    }

    @Test
    void testGivesUpAtOnceWhenTheKeyIsRefusedAndLaterWhenUnreachable() throws Exception {
        when(http.get(any(), any(), anyInt())).thenThrow(new InterfaceException(InterfaceError.REFUSED));
        assertFails(InterfaceError.REFUSED);
        verify(http, times(1)).get(any(), any(), anyInt());
    }

    @Test
    void testStopsAfterSomeAttempts() throws Exception {
        when(http.get(any(), any(), anyInt())).thenThrow(new InterfaceException(InterfaceError.UNREACHABLE));
        assertFails(InterfaceError.UNREACHABLE);
        verify(http, times(4)).get(any(), any(), anyInt());
    }

    /** Otherwise an empty answer would delete every airspace from the map. */
    @Test
    void testRefusesAnswersThatAreNotWhatTheySeem() throws Exception {
        for (byte[] answer : List.of(page(1), "[]".getBytes(), "<html>".getBytes(), "{\"items\":[]}".getBytes())) {
            org.mockito.Mockito.reset(http);
            when(http.get(any(), any(), anyInt())).thenReturn(answer);
            assertFails(InterfaceError.INVALID);
        }
    }

    private void assertFails(InterfaceError error) {
        assertThatThrownBy(() -> client.load(CONNECTION)).isInstanceOfSatisfying(InterfaceException.class, e -> assertThat(e.error()).isEqualTo(error));
    }
}
