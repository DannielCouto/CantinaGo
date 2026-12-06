package pt.ua.cantinago.fleet.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

/** SCRUM-1130 (US7.13): the operator moves docked e-bikes between stations to balance the offer. */
class EBikeMoveTest {

    private final Station deti = station(1L, "DETI");
    private final Station crasto = station(2L, "Crasto");

    private static Station station(long id, String name) {
        Station s = new Station(name, 40.63, -8.66, 10);
        ReflectionTestUtils.setField(s, "id", id);
        return s;
    }

    private EBike bike(EBikeStatus status) {
        return new EBike("EB-07", EBikeType.NORMAL, status, 80, deti);
    }

    /** A bike in maintenance can be taken to where it is repaired; it stays in maintenance. */
    @ParameterizedTest
    @EnumSource(value = EBikeStatus.class, names = {"AVAILABLE", "MAINTENANCE"})
    void aDockedBikeMovesAndKeepsItsStatus(EBikeStatus status) {
        EBike b = bike(status);

        Station from = b.moveTo(crasto);

        assertThat(from).isSameAs(deti);
        assertThat(b.getStation()).isSameAs(crasto);
        assertThat(b.getStatus()).isEqualTo(status);
    }

    /** Reserved: a courier is coming for it. In use: it is not at a station. Retired: out of the fleet. */
    @ParameterizedTest
    @EnumSource(value = EBikeStatus.class, names = {"RESERVED", "IN_USE", "RETIRED"})
    void onlyDockedBikesMove(EBikeStatus status) {
        EBike b = bike(status);

        assertThatThrownBy(() -> b.moveTo(crasto)).isInstanceOf(EBikeNotAvailableException.class);
        assertThat(b.getStation()).isSameAs(deti);
    }

    @Test
    void notToTheStationItIsAt() {
        EBike b = bike(EBikeStatus.AVAILABLE);

        assertThatThrownBy(() -> b.moveTo(station(1L, "DETI"))).isInstanceOf(IllegalArgumentException.class);
    }
}
