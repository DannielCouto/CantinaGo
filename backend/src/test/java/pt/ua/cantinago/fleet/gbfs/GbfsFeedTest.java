package pt.ua.cantinago.fleet.gbfs;

import static org.assertj.core.api.Assertions.assertThat;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.fleet.domain.EBike;
import pt.ua.cantinago.fleet.domain.EBikeStatus;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.fleet.domain.Station;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** SCRUM-1131 (US8.4): the public GBFS v3.0 feed, checked against the official JSON Schemas. */
class GbfsFeedTest {

    private static final Instant NOW = Instant.parse("2026-12-06T10:00:00Z");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final SchemaRegistry SCHEMAS = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7);

    private final Station biblioteca = station(2L, "Biblioteca", 10);
    private final Station reitoria = station(5L, "Reitoria", 2);

    private static Station station(long id, String name, int capacity) {
        Station s = new Station(name, 40.631, -8.659, capacity);
        ReflectionTestUtils.setField(s, "id", id);
        return s;
    }

    private static EBike bike(String code, EBikeType type, EBikeStatus status, int battery, Station at) {
        return new EBike(code, type, status, battery, at);
    }

    /** At the Biblioteca: one bike to rent, one under the minimum battery, one in maintenance, one reserved. */
    private final List<EBike> bikes = List.of(
            bike("EB-01", EBikeType.NORMAL, EBikeStatus.AVAILABLE, 80, biblioteca),
            bike("EB-02", EBikeType.NORMAL, EBikeStatus.AVAILABLE, 19, biblioteca),
            bike("EB-03", EBikeType.CARGO, EBikeStatus.MAINTENANCE, 90, biblioteca),
            bike("EB-04", EBikeType.NORMAL, EBikeStatus.RESERVED, 90, biblioteca),
            bike("EB-05", EBikeType.CARGO, EBikeStatus.AVAILABLE, 20, reitoria),
            bike("EB-06", EBikeType.NORMAL, EBikeStatus.AVAILABLE, 50, reitoria),
            bike("EB-07", EBikeType.NORMAL, EBikeStatus.IN_USE, 70, null),
            bike("EB-08", EBikeType.NORMAL, EBikeStatus.RETIRED, 0, null));

    private final GbfsFeed feed = new GbfsFeed(List.of(biblioteca, reitoria), bikes, 20, new BigDecimal("0.4"), NOW,
            "https://cantinago.test/api/gbfs");

    private static JsonNode json(Object o) {
        return JSON.valueToTree(o);
    }

    private static List<Error> errors(String name, Object document) throws IOException {
        try (InputStream in = GbfsFeedTest.class.getResourceAsStream("/gbfs/v3.0/" + name + ".json")) {
            Schema schema = SCHEMAS.getSchema(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            return schema.validate(json(document));
        }
    }

    private Object document(String name) {
        return switch (name) {
            case "gbfs" -> feed.discovery();
            case "system_information" -> feed.systemInformation();
            case "vehicle_types" -> feed.vehicleTypes();
            case "station_information" -> feed.stationInformation();
            case "station_status" -> feed.stationStatus();
            default -> throw new IllegalArgumentException(name);
        };
    }

    @ParameterizedTest
    @ValueSource(strings = {"gbfs", "system_information", "vehicle_types", "station_information", "station_status"})
    void everyFeedFollowsTheOfficialSchema(String name) throws IOException {
        assertThat(errors(name, document(name))).isEmpty();
    }

    /** The check is real: a feed missing a required field is caught. */
    @Test
    void aBrokenFeedIsCaught() throws IOException {
        tools.jackson.databind.node.ObjectNode broken = (tools.jackson.databind.node.ObjectNode) json(feed.stationStatus());
        broken.remove("ttl");

        try (InputStream in = getClass().getResourceAsStream("/gbfs/v3.0/station_status.json")) {
            Schema schema = SCHEMAS.getSchema(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            assertThat(schema.validate(broken)).isNotEmpty();
        }
    }

    @Test
    void discoveryListsEveryFeedWithItsFullUrl() {
        JsonNode d = json(feed.discovery());

        assertThat(d.get("version").asString()).isEqualTo("3.0");
        assertThat(d.get("last_updated").asString()).isEqualTo("2026-12-06T10:00:00Z");
        assertThat(d.get("data").get("feeds").findValuesAsString("url")).containsExactly(
                "https://cantinago.test/api/gbfs/gbfs.json",
                "https://cantinago.test/api/gbfs/system_information.json",
                "https://cantinago.test/api/gbfs/vehicle_types.json",
                "https://cantinago.test/api/gbfs/station_information.json",
                "https://cantinago.test/api/gbfs/station_status.json");
    }

    /** BR1: only bikes with at least the minimum battery can be rented; maintenance counts as disabled. */
    @Test
    void stationStatusCountsWhatCanBeRented() {
        JsonNode b = json(feed.stationStatus()).get("data").get("stations").get(0);

        assertThat(b.get("station_id").asString()).isEqualTo("2");
        assertThat(b.get("num_vehicles_available").asInt()).isEqualTo(1);
        assertThat(b.get("num_vehicles_disabled").asInt()).isEqualTo(1);
        assertThat(b.get("vehicle_types_available").toString())
                .isEqualTo("[{\"vehicle_type_id\":\"normal\",\"count\":1},{\"vehicle_type_id\":\"cargo\",\"count\":0}]");
    }

    /** BR3: 4 of 10 docks taken at the Biblioteca; the Reitoria is full (2 of 2) and takes no returns. */
    @ParameterizedTest
    @CsvSource({"0, 6, true", "1, 0, false"})
    void docksFollowTheCapacity(int index, int docks, boolean returning) {
        JsonNode s = json(feed.stationStatus()).get("data").get("stations").get(index);

        assertThat(s.get("num_docks_available").asInt()).isEqualTo(docks);
        assertThat(s.get("is_returning").asBoolean()).isEqualTo(returning);
        assertThat(s.get("is_renting").asBoolean()).isTrue();
    }

    /** A capacity lowered below the bikes already there (US7.14) gives no free docks, never fewer than none. */
    @Test
    void neverFewerThanNoDocks() {
        GbfsFeed lowered = new GbfsFeed(List.of(station(5L, "Reitoria", 1)),
                List.of(bike("EB-05", EBikeType.CARGO, EBikeStatus.AVAILABLE, 20, reitoria),
                        bike("EB-06", EBikeType.NORMAL, EBikeStatus.AVAILABLE, 50, reitoria)),
                20, new BigDecimal("0.4"), NOW, "https://cantinago.test/api/gbfs");

        assertThat(json(lowered.stationStatus()).get("data").get("stations").get(0).get("num_docks_available").asInt())
                .isZero();
    }

    /** BR18: a full battery rides 100 × 0.4 km = 40 km. */
    @Test
    void vehicleTypesAreElectricAssistBicycles() {
        JsonNode types = json(feed.vehicleTypes()).get("data").get("vehicle_types");

        assertThat(types.findValuesAsString("form_factor")).containsExactly("bicycle", "cargo_bicycle");
        assertThat(types.findValuesAsString("propulsion_type")).containsOnly("electric_assist");
        assertThat(types.get(0).get("max_range_meters").asInt()).isEqualTo(40_000);
    }

    @Test
    void stationInformationGivesPlaceAndCapacity() {
        JsonNode s = json(feed.stationInformation()).get("data").get("stations").get(1);

        assertThat(s.get("station_id").asString()).isEqualTo("5");
        assertThat(s.get("name").get(0).get("text").asString()).isEqualTo("Reitoria");
        assertThat(s.get("name").get(0).get("language").asString()).isEqualTo("pt");
        assertThat(s.get("capacity").asInt()).isEqualTo(2);
    }
}
