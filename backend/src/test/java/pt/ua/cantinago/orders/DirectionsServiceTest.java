package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.orders.domain.Building;
import pt.ua.cantinago.orders.domain.BuildingRepository;
import pt.ua.cantinago.orders.domain.DeliveryLocation;
import pt.ua.cantinago.orders.domain.Directions;
import pt.ua.cantinago.orders.domain.Entrance;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderLine;

/** SCRUM-52 (US8.2): where the courier rides to, up to the building's entrance. */
class DirectionsServiceTest {

    private static final Instant T = Instant.parse("2026-11-24T12:00:00Z");

    private final BuildingRepository buildings = mock(BuildingRepository.class);
    private final DirectionsService directions = new DirectionsService(buildings);

    private static Order to(DeliveryLocation where) {
        return new Order(7L, 2L, "Cantina do Crasto", List.of(new OrderLine(20L, "Sopa", new BigDecimal("0.80"), 1)),
                where, T, T, new BigDecimal("1.50"), "4821", "token");
    }

    private Building deti(Entrance entrance) {
        Building b = new Building("Edifício 4 — DETI", 40.63331, -8.65954, List.of("4.2.15"));
        ReflectionTestUtils.setField(b, "id", 4L);
        ReflectionTestUtils.setField(b, "entrance", entrance);
        when(buildings.findById(4L)).thenReturn(Optional.of(b));
        return b;
    }

    @Test
    void aCampusOrderLeadsToTheEntranceOfTheBuilding() {
        deti(new Entrance(40.63310, -8.65950, "Porta principal, junto ao parque de bicicletas"));

        Directions d = directions.to(to(DeliveryLocation.campus(4L, "Edifício 4 — DETI", "4.2.15", 40.63331, -8.65954)));

        assertThat(d).isEqualTo(new Directions(40.63310, -8.65950, "Porta principal, junto ao parque de bicicletas"));
    }

    /** No entrance recorded: the middle of the building, with no note. */
    @Test
    void withoutAnEntranceTheBuildingItself() {
        deti(null);

        Directions d = directions.to(to(DeliveryLocation.campus(4L, "Edifício 4 — DETI", "4.2.15", 40.63331, -8.65954)));

        assertThat(d).isEqualTo(new Directions(40.63331, -8.65954, null));
    }

    @Test
    void anAddressLeadsToTheAddress() {
        Directions d = directions.to(to(DeliveryLocation.address("Rua de Teste, 1", 40.64, -8.65)));

        assertThat(d).isEqualTo(new Directions(40.64, -8.65, null));
    }

    /** A building removed since the order: the place stored with the order. */
    @Test
    void anUnknownBuildingFallsBackToTheOrder() {
        when(buildings.findById(99L)).thenReturn(Optional.empty());

        Directions d = directions.to(to(DeliveryLocation.campus(99L, "Edifício 99", "1.1", 40.6, -8.6)));

        assertThat(d).isEqualTo(new Directions(40.6, -8.6, null));
    }
}
