package pt.ua.cantinago.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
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
    private final FleetService fleet = new FleetService(stations, ebikes, rules);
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

    private static UsageRules withMinBattery(int min) {
        return new UsageRules(120, min, 15, new BigDecimal("10.00"), 15, new BigDecimal("0.50"), true);
    }
}
