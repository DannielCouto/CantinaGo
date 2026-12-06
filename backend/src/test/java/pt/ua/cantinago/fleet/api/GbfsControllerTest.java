package pt.ua.cantinago.fleet.api;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.cantinago.ClockConfig;
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.fleet.gbfs.GbfsFeed;
import pt.ua.cantinago.fleet.gbfs.GbfsService;
import pt.ua.cantinago.fleet.domain.Station;

/** SCRUM-1131 (US8.4): the GBFS feed is public, at /api/gbfs. */
@WebMvcTest(GbfsController.class)
@Import({SecurityConfig.class, ClockConfig.class})
class GbfsControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private GbfsService gbfs;

    private GbfsFeed feed(String base) {
        Station s = new Station("Biblioteca", 40.631, -8.659, 10);
        ReflectionTestUtils.setField(s, "id", 2L);
        return new GbfsFeed(List.of(s), List.of(), 20, new BigDecimal("0.4"), Instant.parse("2026-12-06T10:00:00Z"),
                base);
    }

    /** The feed URLs follow the address the client used. */
    @Test
    void discoveryNeedsNoLoginAndPointsToTheFeeds() throws Exception {
        when(gbfs.feed("http://localhost/api/gbfs")).thenReturn(feed("http://localhost/api/gbfs"));

        mvc.perform(get("/api/gbfs/gbfs.json"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.version").value("3.0"))
                .andExpect(jsonPath("$.data.feeds[4].url").value("http://localhost/api/gbfs/station_status.json"));
    }

    /** Behind the proxy (Nginx) the public address is the one the client saw. */
    @Test
    void behindTheProxyTheUrlsKeepThePublicAddress() throws Exception {
        when(gbfs.feed("https://cantinago.example.org:8000/api/gbfs"))
                .thenReturn(feed("https://cantinago.example.org:8000/api/gbfs"));

        mvc.perform(get("/api/gbfs/gbfs.json")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "cantinago.example.org:8000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.feeds[0].url").value("https://cantinago.example.org:8000/api/gbfs/gbfs.json"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"system_information", "vehicle_types", "station_information", "station_status"})
    void everyFeedIsPublic(String name) throws Exception {
        when(gbfs.feed("http://localhost/api/gbfs")).thenReturn(feed("http://localhost/api/gbfs"));

        mvc.perform(get("/api/gbfs/" + name + ".json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("3.0"))
                .andExpect(header().string("Access-Control-Allow-Origin", "*"));
    }

    @Test
    void stationStatusCarriesTheStations() throws Exception {
        when(gbfs.feed("http://localhost/api/gbfs")).thenReturn(feed("http://localhost/api/gbfs"));

        mvc.perform(get("/api/gbfs/station_status.json"))
                .andExpect(jsonPath("$.ttl").value(60))
                .andExpect(jsonPath("$.data.stations[0].station_id").value("2"))
                .andExpect(jsonPath("$.data.stations[0].num_docks_available").value(10));
    }

    @Test
    void anUnknownFeedIsNotFound() throws Exception {
        mvc.perform(get("/api/gbfs/vehicle_status.json")).andExpect(status().isNotFound());
    }
}
