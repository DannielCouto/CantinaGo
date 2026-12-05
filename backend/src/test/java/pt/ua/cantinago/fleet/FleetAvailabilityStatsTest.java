package pt.ua.cantinago.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.EnumSet;
import org.junit.jupiter.api.Test;
import pt.ua.cantinago.backoffice.FleetStats;
import pt.ua.cantinago.fleet.domain.EBikeRepository;
import pt.ua.cantinago.fleet.domain.EBikeStatus;

/** US11.3: retired e-bikes are not in the fleet; those in maintenance are not available. */
class FleetAvailabilityStatsTest {

    private final EBikeRepository repository = mock(EBikeRepository.class);

    @Test
    void countsExcludeRetiredAndMaintenance() {
        when(repository.countByStatusNot(EBikeStatus.RETIRED)).thenReturn(20L);
        when(repository.countByStatusNotIn(EnumSet.of(EBikeStatus.RETIRED, EBikeStatus.MAINTENANCE))).thenReturn(17L);

        assertThat(new FleetAvailabilityStats(repository).fleetStats()).isEqualTo(new FleetStats(20, 17));
    }
}
