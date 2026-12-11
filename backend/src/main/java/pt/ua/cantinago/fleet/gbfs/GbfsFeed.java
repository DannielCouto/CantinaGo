package pt.ua.cantinago.fleet.gbfs;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import pt.ua.cantinago.fleet.domain.EBike;
import pt.ua.cantinago.fleet.domain.EBikeStatus;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.fleet.domain.Station;

/**
 * SCRUM-1131 (US8.4): the fleet as a public GBFS v3.0 feed, for other applications to show the UA
 * e-bike stations. Station-based: no vehicle_status feed, so no position of a bike in use is published.
 */
public class GbfsFeed {

    static final String VERSION = "3.0";
    static final String LANGUAGE = "pt";
    /** Static data changes rarely; the status follows the fleet. */
    static final int TTL_STATIC = 3600;
    static final int TTL_STATUS = 60;
    static final List<String> FEEDS =
            List.of("gbfs", "system_information", "vehicle_types", "station_information", "station_status");

    private final List<Station> stations;
    private final List<EBike> bikes;
    private final int minBattery;
    private final BigDecimal kmPerBatteryPercent;
    private final String lastUpdated;
    private final String baseUrl;

    /**
     * @param minBattery BR1: a bike with less battery cannot be rented
     * @param kmPerBatteryPercent BR18: how far 1 % of battery rides, for the range of a full battery
     * @param baseUrl where the feeds are published, without the trailing slash
     */
    public GbfsFeed(List<Station> stations, List<EBike> bikes, int minBattery, BigDecimal kmPerBatteryPercent,
            Instant now, String baseUrl) {
        this.stations = List.copyOf(stations);
        this.bikes = List.copyOf(bikes);
        this.minBattery = minBattery;
        this.kmPerBatteryPercent = kmPerBatteryPercent;
        this.lastUpdated = DateTimeFormatter.ISO_INSTANT.format(now.truncatedTo(ChronoUnit.SECONDS));
        this.baseUrl = baseUrl;
    }

    /** Every GBFS file: when, for how long it holds, which version, and its data. */
    public record Document<T>(
            @JsonProperty("last_updated") String lastUpdated, int ttl, String version, T data) {}

    public record Text(String text, String language) {}

    public record Feed(String name, String url) {}

    public record Feeds(List<Feed> feeds) {}

    public record SystemInformation(
            @JsonProperty("system_id") String systemId,
            List<String> languages,
            List<Text> name,
            List<Text> operator,
            @JsonProperty("opening_hours") String openingHours,
            @JsonProperty("feed_contact_email") String feedContactEmail,
            String timezone) {}

    public record VehicleType(
            @JsonProperty("vehicle_type_id") String vehicleTypeId,
            @JsonProperty("form_factor") String formFactor,
            @JsonProperty("propulsion_type") String propulsionType,
            @JsonProperty("max_range_meters") int maxRangeMeters,
            List<Text> name) {}

    public record VehicleTypes(@JsonProperty("vehicle_types") List<VehicleType> vehicleTypes) {}

    public record StationInfo(
            @JsonProperty("station_id") String stationId, List<Text> name, double lat, double lon, int capacity) {}

    public record TypeCount(@JsonProperty("vehicle_type_id") String vehicleTypeId, int count) {}

    public record StationStatus(
            @JsonProperty("station_id") String stationId,
            @JsonProperty("num_vehicles_available") int numVehiclesAvailable,
            @JsonProperty("vehicle_types_available") List<TypeCount> vehicleTypesAvailable,
            @JsonProperty("num_vehicles_disabled") int numVehiclesDisabled,
            @JsonProperty("num_docks_available") int numDocksAvailable,
            @JsonProperty("is_installed") boolean installed,
            @JsonProperty("is_renting") boolean renting,
            @JsonProperty("is_returning") boolean returning,
            @JsonProperty("last_reported") String lastReported) {}

    public record Stations<T>(List<T> stations) {}

    private <T> Document<T> document(int ttl, T data) {
        return new Document<>(lastUpdated, ttl, VERSION, data);
    }

    private static List<Text> pt(String text) {
        return List.of(new Text(text, LANGUAGE));
    }

    /** gbfs.json: where the other files are. */
    public Document<Feeds> discovery() {
        return document(TTL_STATIC,
                new Feeds(FEEDS.stream().map(f -> new Feed(f, baseUrl + "/" + f + ".json")).toList()));
    }

    public Document<SystemInformation> systemInformation() {
        return document(TTL_STATIC, new SystemInformation("cantinago-ua", List.of(LANGUAGE),
                pt("CantinaGo — e-bikes da Universidade de Aveiro"), pt("MoveLeve"), "24/7", "frota@cantinago.example.org",
                "Europe/Lisbon"));
    }

    static String typeId(EBikeType type) {
        return type == EBikeType.CARGO ? "cargo" : "normal";
    }

    public Document<VehicleTypes> vehicleTypes() {
        int range = kmPerBatteryPercent.multiply(BigDecimal.valueOf(100 * 1000)).intValue();
        return document(TTL_STATIC, new VehicleTypes(List.of(
                new VehicleType("normal", "bicycle", "electric_assist", range, pt("E-bike")),
                new VehicleType("cargo", "cargo_bicycle", "electric_assist", range, pt("E-bike de carga")))));
    }

    public Document<Stations<StationInfo>> stationInformation() {
        return document(TTL_STATIC, new Stations<>(stations.stream()
                .map(s -> new StationInfo(String.valueOf(s.getId()), pt(s.getName()), s.getLatitude(), s.getLongitude(),
                        s.getCapacity()))
                .toList()));
    }

    public Document<Stations<StationStatus>> stationStatus() {
        return document(TTL_STATUS, new Stations<>(stations.stream().map(this::status).toList()));
    }

    private StationStatus status(Station s) {
        List<EBike> here = bikes.stream()
                .filter(b -> b.getStation() != null && Objects.equals(b.getStation().getId(), s.getId()))
                .filter(b -> b.getStatus() != EBikeStatus.RETIRED)
                .toList();
        List<EBike> rentable = here.stream().filter(b -> b.isReservable(minBattery)).toList();
        int disabled = (int) here.stream().filter(b -> b.getStatus() == EBikeStatus.MAINTENANCE).count();
        // BR3: every bike at the station takes a dock; a lowered capacity leaves none free, never fewer.
        int docks = Math.max(0, s.getCapacity() - here.size());
        List<TypeCount> byType = List.of(EBikeType.NORMAL, EBikeType.CARGO).stream()
                .map(t -> new TypeCount(typeId(t), (int) rentable.stream().filter(b -> b.getType() == t).count()))
                .toList();
        return new StationStatus(String.valueOf(s.getId()), rentable.size(), byType, disabled, docks, true, true,
                docks > 0, lastUpdated);
    }
}
