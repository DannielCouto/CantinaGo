package pt.ua.cantinago.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pt.ua.cantinago.backoffice.UsageRules;
import pt.ua.cantinago.backoffice.UsageRulesService;
import pt.ua.cantinago.fleet.domain.EBike;
import pt.ua.cantinago.fleet.domain.EBikeRepository;
import pt.ua.cantinago.fleet.domain.EBikeStatus;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.fleet.domain.Station;
import pt.ua.cantinago.fleet.domain.StationRepository;

class FleetServiceTest {

    private final StationRepository stations = mock(StationRepository.class);
    private final EBikeRepository ebikes = mock(EBikeRepository.class);
    private final UsageRulesService rules = mock(UsageRulesService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final pt.ua.cantinago.fleet.domain.EBikeMoveRepository moves =
            mock(pt.ua.cantinago.fleet.domain.EBikeMoveRepository.class);
    private static final java.time.Instant NOW = java.time.Instant.parse("2026-12-06T10:00:00Z");
    private final FleetService fleet = new FleetService(stations, ebikes, rules, events, moves,
            java.time.Clock.fixed(NOW, java.time.ZoneOffset.UTC));
    private final Station deti = new Station("DETI", 40.63, -8.66, 10);

    /** US7.14: the minimum battery comes from the current rules, so a change applies at once. */
    @Test
    void reservableUsesTheCurrentMinimumBattery() {
        when(ebikes.findByStationIdOrderByCode(1L)).thenReturn(List.of(
                new EBike("EB-01", EBikeType.NORMAL, EBikeStatus.AVAILABLE, 22, deti),
                new EBike("EB-02", EBikeType.NORMAL, EBikeStatus.AVAILABLE, 30, deti)));

        when(rules.current()).thenReturn(withMinBattery(20));
        assertThat(fleet.reservableEBikes(1L, null)).extracting(EBike::getCode).containsExactly("EB-01", "EB-02");

        when(rules.current()).thenReturn(withMinBattery(25));
        assertThat(fleet.reservableEBikes(1L, null)).extracting(EBike::getCode).containsExactly("EB-02");
    }

    @Test
    void capacityCanGoBelowTheCurrentOccupancy() {
        when(stations.findById(4L)).thenReturn(Optional.of(deti));

        Station changed = fleet.changeCapacity(4L, 6);

        assertThat(changed.getCapacity()).isEqualTo(6);
    }

    @Test
    void capacityCannotBeNegative() {
        when(stations.findById(4L)).thenReturn(Optional.of(deti));

        assertThatThrownBy(() -> fleet.changeCapacity(4L, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void changingCapacityOfUnknownStationFails() {
        when(stations.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fleet.changeCapacity(99L, 6)).isInstanceOf(StationNotFoundException.class);
    }

    /** BR3: a rental only ends at a station with a free dock. */
    @ParameterizedTest(name = "{0} of {1} docks taken -> accepted={2}")
    @CsvSource({"9, 10, true", "10, 10, false", "8, 6, false", "5, 6, true", "0, 0, false"})
    void br3ReturnNeedsAFreeDock(long occupied, int capacity, boolean accepted) {
        Station station = new Station("Biblioteca", 40.63, -8.66, capacity);
        EBike bike = new EBike("EB-07", EBikeType.NORMAL, EBikeStatus.IN_USE, 60, null);
        when(stations.findByIdForUpdate(2L)).thenReturn(Optional.of(station));
        when(ebikes.findByIdForUpdate(7L)).thenReturn(Optional.of(bike));
        when(ebikes.countByStationIdAndStatusNot(2L, EBikeStatus.RETIRED)).thenReturn(occupied);

        if (accepted) {
            fleet.returnBike(7L, 2L);
            assertThat(bike.getStatus()).isEqualTo(EBikeStatus.AVAILABLE);
            assertThat(bike.getStation()).isSameAs(station);
        } else {
            assertThatThrownBy(() -> fleet.returnBike(7L, 2L)).isInstanceOf(StationFullException.class);
            assertThat(bike.getStatus()).isEqualTo(EBikeStatus.IN_USE);
        }
    }

    @Test
    void returningToAnUnknownStationFails() {
        when(stations.findByIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fleet.returnBike(7L, 99L)).isInstanceOf(StationNotFoundException.class);
    }

    /** US7.7: a new station. */
    @Test
    void registersAStation() {
        when(stations.existsByNameIgnoreCase("Ciências")).thenReturn(false);
        when(stations.save(any())).thenAnswer(inv -> inv.getArgument(0));

        Station s = fleet.registerStation("Ciências", 40.63, -8.66, 8);

        assertThat(s.getCapacity()).isEqualTo(8);
    }

    @Test
    void stationNamesAreUnique() {
        when(stations.existsByNameIgnoreCase("Biblioteca")).thenReturn(true);

        assertThatThrownBy(() -> fleet.registerStation("Biblioteca", 40.63, -8.66, 8))
                .isInstanceOf(AlreadyRegisteredException.class);
    }

    /** US7.7: a new e-bike starts available, docked at a station with room (BR3), fully charged. */
    @Test
    void registersAnEBikeAtAStation() {
        when(ebikes.existsByCode("EB-31")).thenReturn(false);
        when(stations.findByIdForUpdate(2L)).thenReturn(Optional.of(deti));
        when(ebikes.countByStationIdAndStatusNot(2L, EBikeStatus.RETIRED)).thenReturn(9L);
        when(ebikes.save(any())).thenAnswer(inv -> inv.getArgument(0));

        EBike bike = fleet.registerEBike("EB-31", EBikeType.CARGO, 2L);

        assertThat(bike.getStatus()).isEqualTo(EBikeStatus.AVAILABLE);
        assertThat(bike.getType()).isEqualTo(EBikeType.CARGO);
        assertThat(bike.getBattery()).isEqualTo(100);
        assertThat(bike.getStation()).isSameAs(deti);
    }

    @Test
    void cannotRegisterAnEBikeAtAFullStation() {
        when(ebikes.existsByCode("EB-31")).thenReturn(false);
        when(stations.findByIdForUpdate(2L)).thenReturn(Optional.of(deti));
        when(ebikes.countByStationIdAndStatusNot(2L, EBikeStatus.RETIRED)).thenReturn(10L);

        assertThatThrownBy(() -> fleet.registerEBike("EB-31", EBikeType.NORMAL, 2L))
                .isInstanceOf(StationFullException.class);
    }

    @Test
    void eBikeCodesAreUnique() {
        when(ebikes.existsByCode("EB-07")).thenReturn(true);

        assertThatThrownBy(() -> fleet.registerEBike("EB-07", EBikeType.NORMAL, 2L))
                .isInstanceOf(AlreadyRegisteredException.class);
    }

    /** Deactivating or retiring a reserved bike frees its reservation. */
    @Test
    void retiringAReservedBikeTellsTheOtherModules() {
        EBike bike = new EBike("EB-07", EBikeType.NORMAL, EBikeStatus.RESERVED, 80, deti);
        ReflectionTestUtils.setField(bike, "id", 7L);
        when(ebikes.findByCodeForUpdate("EB-07")).thenReturn(Optional.of(bike));

        fleet.retire("EB-07");

        verify(events).publishEvent(new EBikeWithdrawnEvent(7L, "EB-07"));
    }

    private static UsageRules withMinBattery(int min) {
        return new UsageRules(120, min, 15, new BigDecimal("10.00"), 15, new BigDecimal("0.50"), true, 24, 4);
    }

    private Station stationWithId(long id, String name, int capacity) {
        Station s = new Station(name, 40.63, -8.66, capacity);
        ReflectionTestUtils.setField(s, "id", id);
        return s;
    }

    /** SCRUM-1130 (US7.13): what moved, from where to where, when and by whom. */
    @Test
    void aMoveIsRecorded() {
        Station from = stationWithId(1L, "DETI", 10);
        Station to = stationWithId(2L, "Crasto", 10);
        EBike bike = new EBike("EB-07", EBikeType.NORMAL, EBikeStatus.AVAILABLE, 80, from);
        when(ebikes.findByCodeForUpdate("EB-07")).thenReturn(Optional.of(bike));
        when(stations.findByIdForUpdate(2L)).thenReturn(Optional.of(to));
        when(ebikes.countByStationIdAndStatusNot(2L, EBikeStatus.RETIRED)).thenReturn(9L);
        when(moves.save(any())).thenAnswer(inv -> inv.getArgument(0));

        pt.ua.cantinago.fleet.domain.EBikeMove move = fleet.move("EB-07", 2L, 5L);

        assertThat(bike.getStation()).isSameAs(to);
        assertThat(move.getEbikeCode()).isEqualTo("EB-07");
        assertThat(move.getFromStationName()).isEqualTo("DETI");
        assertThat(move.getToStationName()).isEqualTo("Crasto");
        assertThat(move.getMovedAt()).isEqualTo(NOW);
        assertThat(move.getMovedBy()).isEqualTo(5L);
        verify(moves).save(move);
    }

    /** BR3: 10 of 10 docks taken at the destination. */
    @Test
    void aFullStationTakesNoMoreBikes() {
        Station from = stationWithId(1L, "DETI", 10);
        Station to = stationWithId(2L, "Crasto", 10);
        EBike bike = new EBike("EB-07", EBikeType.NORMAL, EBikeStatus.AVAILABLE, 80, from);
        when(ebikes.findByCodeForUpdate("EB-07")).thenReturn(Optional.of(bike));
        when(stations.findByIdForUpdate(2L)).thenReturn(Optional.of(to));
        when(ebikes.countByStationIdAndStatusNot(2L, EBikeStatus.RETIRED)).thenReturn(10L);

        assertThatThrownBy(() -> fleet.move("EB-07", 2L, 5L)).isInstanceOf(StationFullException.class);
        assertThat(bike.getStation()).isSameAs(from);
        org.mockito.Mockito.verifyNoInteractions(moves);
    }

    @Test
    void anUnknownBikeIsNotMoved() {
        when(ebikes.findByCodeForUpdate("EB-99")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> fleet.move("EB-99", 2L, 5L)).isInstanceOf(EBikeNotFoundException.class);
        org.mockito.Mockito.verifyNoInteractions(moves);
    }
}
