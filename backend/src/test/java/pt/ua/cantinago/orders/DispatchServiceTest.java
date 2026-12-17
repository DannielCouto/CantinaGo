package pt.ua.cantinago.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.cantinago.backoffice.OrderRules;
import pt.ua.cantinago.backoffice.OrderRulesService;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.orders.domain.CourierAvailability;
import pt.ua.cantinago.orders.domain.CourierAvailabilityRepository;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderFixtures;
import pt.ua.cantinago.orders.domain.OrderRepository;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.orders.domain.Proposal;
import pt.ua.cantinago.orders.domain.ProposalRepository;
import pt.ua.cantinago.orders.domain.ProposalStatus;

class DispatchServiceTest {

    private static final long TIAGO = 6L;
    private static final Instant NOW = Instant.parse("2026-11-24T12:00:00Z");

    private final OrderRepository orders = mock(OrderRepository.class);
    private final ProposalRepository proposals = mock(ProposalRepository.class);
    private final CourierBikes bikes = mock(CourierBikes.class);
    private final OrderRulesService rules = mock(OrderRulesService.class);
    private final CourierAvailabilityRepository availability = mock(CourierAvailabilityRepository.class);
    private final VendorPositions vendors = mock(VendorPositions.class);
    private final MovableClock clock = new MovableClock(NOW);
    private DispatchService dispatch;
    private Order p101;

    @BeforeEach
    void setUp() {
        dispatch = new DispatchService(orders, proposals, bikes, rules, availability, vendors, clock);
        stubAvailability(TIAGO, Optional.of(CourierAvailability.of(TIAGO, true, NOW)));
        when(availability.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(rules.current()).thenReturn(OrderRules.defaults());
        when(bikes.typeInUse(TIAGO)).thenReturn(Optional.of(EBikeType.NORMAL));
        when(bikes.bikeInUse(TIAGO)).thenReturn(Optional.of(new CourierBikes.BikeInUse(EBikeType.NORMAL, 100, null, null, null)));
        when(vendors.all()).thenReturn(java.util.Map.of());
        when(orders.countByCourierIdAndStatusIn(TIAGO, List.of(OrderStatus.ASSIGNED, OrderStatus.PICKED_UP))).thenReturn(0L);
        p101 = OrderFixtures.order(OrderStatus.READY);
        ReflectionTestUtils.setField(p101, "id", 101L);
        when(orders.findByIdForUpdate(101L)).thenReturn(Optional.of(p101));
        when(orders.findByStatusOrderByDeliverAtAscCreatedAtAsc(OrderStatus.READY)).thenReturn(List.of(p101));
        when(proposals.findByStatus(ProposalStatus.ACTIVE)).thenReturn(List.of());
        when(proposals.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    /** Both the plain read and the locked read of the courier's availability. */
    private void stubAvailability(long courierId, Optional<CourierAvailability> a) {
        when(availability.findById(courierId)).thenReturn(a);
        when(availability.findByIdForUpdate(courierId)).thenReturn(a);
    }

    private Proposal proposedToTiago() {
        Proposal p = Proposal.of(101L, TIAGO, NOW, Duration.ofSeconds(60));
        when(proposals.findFirstByOrderIdAndCourierIdAndStatus(101L, TIAGO, ProposalStatus.ACTIVE)).thenReturn(Optional.of(p));
        return p;
    }

    @Test
    void offerProposesTheNextReadyOrderForTheTimeLimit() {
        Optional<Proposal> offer = dispatch.offer(TIAGO);

        assertThat(offer).get().extracting(Proposal::getOrderId).isEqualTo(101L);
        assertThat(offer.get().getExpiresAt()).isEqualTo(NOW.plusSeconds(60));
    }

    @Test
    void anOrderProposedToSomeoneElseIsNotOffered() {
        Proposal other = Proposal.of(101L, 15L, NOW, Duration.ofSeconds(60));
        when(proposals.findByStatus(ProposalStatus.ACTIVE)).thenReturn(List.of(other));

        assertThat(dispatch.offer(TIAGO)).isEmpty();
    }

    /** BR17: without an answer in 60 s the order is free for other couriers. */
    @Test
    void br17AnExpiredProposalFreesTheOrder() {
        Proposal other = Proposal.of(101L, 15L, NOW.minusSeconds(60), Duration.ofSeconds(60));
        when(proposals.findByStatus(ProposalStatus.ACTIVE)).thenReturn(List.of(other));

        assertThat(dispatch.offer(TIAGO)).get().extracting(Proposal::getOrderId).isEqualTo(101L);
        assertThat(other.getStatus()).isEqualTo(ProposalStatus.EXPIRED);
    }

    @Test
    void aRefusedOrderIsNotOfferedAgainToTheSameCourier() {
        when(proposals.existsByOrderIdAndCourierIdAndStatus(101L, TIAGO, ProposalStatus.REFUSED)).thenReturn(true);

        assertThat(dispatch.offer(TIAGO)).isEmpty();
    }

    /** BR19: couriers are also customers; their own order goes to someone else (fixture customer 7 is offered). */
    @Test
    void br19AnOwnOrderIsNotOffered() {
        ReflectionTestUtils.setField(p101, "customerId", TIAGO);

        assertThat(dispatch.offer(TIAGO)).isEmpty();
    }

    @Test
    void br19AnOwnOrderIsNotWaiting() {
        ReflectionTestUtils.setField(p101, "customerId", TIAGO);

        assertThat(dispatch.waiting(TIAGO)).isZero();
    }

    /** BR19: even with a proposal in hand, the courier cannot take their own order. */
    @Test
    void br19CannotAcceptAnOwnOrder() {
        ReflectionTestUtils.setField(p101, "customerId", TIAGO);
        proposedToTiago();

        assertThatThrownBy(() -> dispatch.accept(TIAGO, 101L)).isInstanceOf(CannotTakeOrderException.class);
        assertThat(p101.getStatus()).isEqualTo(OrderStatus.READY);
    }

    @Test
    void br8NoOfferWithoutABikeInUse() {
        when(bikes.typeInUse(TIAGO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> dispatch.offer(TIAGO)).isInstanceOf(CannotTakeOrderException.class);
    }

    /** US4.2: couriers are told when an order is ready, without one being proposed to them. */
    @Test
    void aReadyOrderIsWaitingForTheCourier() {
        assertThat(dispatch.waiting(TIAGO)).isEqualTo(1);
        verify(proposals, never()).save(any());
    }

    @Test
    void nothingIsWaitingWithoutABikeInUse() {
        when(bikes.typeInUse(TIAGO)).thenReturn(Optional.empty());

        assertThat(dispatch.waiting(TIAGO)).isZero();
    }

    @Test
    void anOrderRefusedByTheCourierIsNotWaiting() {
        when(proposals.existsByOrderIdAndCourierIdAndStatus(101L, TIAGO, ProposalStatus.REFUSED)).thenReturn(true);

        assertThat(dispatch.waiting(TIAGO)).isZero();
    }

    /** BR17: proposed to someone else, it waits again from the time limit on. */
    @Test
    void br17AnOrderProposedToSomeoneElseWaitsOnlyOnceExpired() {
        when(proposals.findByStatus(ProposalStatus.ACTIVE))
                .thenReturn(List.of(Proposal.of(101L, 15L, NOW, Duration.ofSeconds(60))));

        clock.advance(Duration.ofSeconds(59));
        assertThat(dispatch.waiting(TIAGO)).isZero();
        clock.advance(Duration.ofSeconds(1));
        assertThat(dispatch.waiting(TIAGO)).isEqualTo(1);
    }

    @Test
    void acceptWithinTheTimeLimitAssigns() {
        proposedToTiago();
        clock.advance(Duration.ofSeconds(59));

        Order o = dispatch.accept(TIAGO, 101L);

        assertThat(o.getStatus()).isEqualTo(OrderStatus.ASSIGNED);
        assertThat(o.getCourierId()).isEqualTo(TIAGO);
    }

    /** BR17: at 60 s the proposal has expired. */
    @Test
    void br17AcceptAfterTheTimeLimitIsRefused() {
        Proposal p = proposedToTiago();
        clock.advance(Duration.ofSeconds(60));

        assertThatThrownBy(() -> dispatch.accept(TIAGO, 101L)).isInstanceOf(CannotTakeOrderException.class);
        assertThat(p101.getStatus()).isEqualTo(OrderStatus.READY);
        assertThat(p.getStatus()).isEqualTo(ProposalStatus.EXPIRED);
    }

    @Test
    void cannotAcceptAnOrderNotProposedToYou() {
        assertThatThrownBy(() -> dispatch.accept(TIAGO, 101L)).isInstanceOf(CannotTakeOrderException.class);
    }

    /** BR8: normal bike up to 2 orders at once, cargo bike up to 4. */
    @ParameterizedTest(name = "{0} with {1} to deliver -> accepted={2}")
    @CsvSource({"NORMAL, 1, true", "NORMAL, 2, false", "CARGO, 3, true", "CARGO, 4, false"})
    void br8SimultaneousOrdersByBikeType(EBikeType type, long carrying, boolean accepted) {
        proposedToTiago();
        when(bikes.typeInUse(TIAGO)).thenReturn(Optional.of(type));
        when(orders.countByCourierIdAndStatusIn(TIAGO, List.of(OrderStatus.ASSIGNED, OrderStatus.PICKED_UP)))
                .thenReturn(carrying);

        if (accepted) {
            assertThat(dispatch.accept(TIAGO, 101L).getStatus()).isEqualTo(OrderStatus.ASSIGNED);
        } else {
            assertThatThrownBy(() -> dispatch.accept(TIAGO, 101L)).isInstanceOf(CannotTakeOrderException.class);
            assertThat(p101.getStatus()).isEqualTo(OrderStatus.READY);
        }
    }

    @Test
    void br8NoAcceptWithoutABikeInUse() {
        proposedToTiago();
        when(bikes.typeInUse(TIAGO)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> dispatch.accept(TIAGO, 101L)).isInstanceOf(CannotTakeOrderException.class);
    }

    @Test
    void refusingFreesTheOrder() {
        Proposal p = proposedToTiago();

        dispatch.refuse(TIAGO, 101L);

        assertThat(p.getStatus()).isEqualTo(ProposalStatus.REFUSED);
    }

    /** SCRUM-44: a courier who switched off is offered nothing. */
    @Test
    void unavailableCourierGetsNoOffer() {
        stubAvailability(TIAGO, Optional.of(CourierAvailability.of(TIAGO, false, NOW)));

        assertThat(dispatch.offer(TIAGO)).isEmpty();
        verify(proposals, never()).save(any());
    }

    @Test
    void unavailableCourierSeesNoWaitingOrders() {
        stubAvailability(TIAGO, Optional.of(CourierAvailability.of(TIAGO, false, NOW)));

        assertThat(dispatch.waiting(TIAGO)).isZero();
    }

    /** A courier who never switched on is unavailable: no offer, nothing waiting. */
    @Test
    void neverSwitchedCourierIsUnavailable() {
        stubAvailability(TIAGO, Optional.empty());

        assertThat(dispatch.availability(TIAGO).isAvailable()).isFalse();
        assertThat(dispatch.availability(TIAGO).getChangedAt()).isNull();
        assertThat(dispatch.offer(TIAGO)).isEmpty();
        assertThat(dispatch.waiting(TIAGO)).isZero();
    }

    /** Switching off frees the order proposed to the courier for everyone else at once. */
    @Test
    void switchingOffWithdrawsTheLiveProposal() {
        Proposal live = Proposal.of(101L, TIAGO, NOW, Duration.ofSeconds(60));
        when(proposals.findFirstByCourierIdAndStatus(TIAGO, ProposalStatus.ACTIVE)).thenReturn(Optional.of(live));

        dispatch.setAvailable(TIAGO, false);

        assertThat(live.getStatus()).isEqualTo(ProposalStatus.EXPIRED);
        long other = 15L;
        when(proposals.findByStatus(ProposalStatus.ACTIVE)).thenReturn(List.of(live));
        when(bikes.typeInUse(other)).thenReturn(Optional.of(EBikeType.NORMAL));
        when(bikes.bikeInUse(other)).thenReturn(Optional.of(new CourierBikes.BikeInUse(EBikeType.NORMAL, 100, null, null, null)));
        stubAvailability(other, Optional.of(CourierAvailability.of(other, true, NOW)));
        assertThat(dispatch.offer(other)).get().extracting(Proposal::getOrderId).isEqualTo(101L);
    }

    /** Switching off does not take away the orders in hand: the courier can still deliver them. */
    @Test
    void switchingOffStillLetsTheCourierDeliverWhatTheyCarry() {
        when(proposals.findFirstByCourierIdAndStatus(TIAGO, ProposalStatus.ACTIVE)).thenReturn(Optional.empty());
        p101.assign(TIAGO, NOW);
        p101.pickUp("pickup-token", NOW);

        dispatch.setAvailable(TIAGO, false);
        Order delivered = dispatch.deliver(TIAGO, 101L, "4821");

        assertThat(delivered.getStatus()).isEqualTo(OrderStatus.DELIVERED);
    }

    /**
     * Review fix: offer() and setAvailable() lock the courier's availability row, so a switch-off waits for
     * an offer being made and then withdraws it, instead of leaving it held for the BR17 time limit.
     */
    @Test
    void offerAndSwitchingLockTheAvailabilityRow() {
        when(availability.findByIdForUpdate(TIAGO)).thenReturn(Optional.of(CourierAvailability.of(TIAGO, true, NOW)));
        when(proposals.findFirstByCourierIdAndStatus(TIAGO, ProposalStatus.ACTIVE)).thenReturn(Optional.empty());

        dispatch.offer(TIAGO);
        dispatch.setAvailable(TIAGO, false);

        verify(availability, org.mockito.Mockito.times(2)).findByIdForUpdate(TIAGO);
    }

    /** A proposal can never be accepted by a courier who is off. */
    @Test
    void anUnavailableCourierCannotAccept() {
        proposedToTiago();
        stubAvailability(TIAGO, Optional.of(CourierAvailability.of(TIAGO, false, NOW)));

        assertThatThrownBy(() -> dispatch.accept(TIAGO, 101L)).isInstanceOf(CannotTakeOrderException.class);
        assertThat(p101.getStatus()).isEqualTo(OrderStatus.READY);
    }

    @Test
    void switchingOnRecordsTheTime() {
        stubAvailability(TIAGO, Optional.empty());

        CourierAvailability on = dispatch.setAvailable(TIAGO, true);

        assertThat(on.isAvailable()).isTrue();
        assertThat(on.getChangedAt()).isEqualTo(NOW);
        verify(availability).save(on);
    }

    /** Switching to the state it already has keeps the time it was switched. */
    @Test
    void switchingOnAgainKeepsTheFirstTime() {
        CourierAvailability on = CourierAvailability.of(TIAGO, true, NOW.minusSeconds(600));
        stubAvailability(TIAGO, Optional.of(on));

        assertThat(dispatch.setAvailable(TIAGO, true).getChangedAt()).isEqualTo(NOW.minusSeconds(600));
    }

    private static final class MovableClock extends java.time.Clock {
        private Instant now;

        MovableClock(Instant start) {
            now = start;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }

        @Override
        public ZoneId getZone() {
            return java.time.ZoneOffset.UTC;
        }

        @Override
        public java.time.Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    // --- SCRUM-49 (US6.3, BR18): distance and battery ---

    private static final double LAT = 40.63128;
    private static final double LON = -8.65744;

    /** A ready order at a point of sale, delivered {@code km} north of the campus centre. */
    private static Order readyOrder(long id, long vendorId, double km, Instant deliverAt, Instant createdAt) {
        double[] to = pt.ua.cantinago.orders.domain.Geo.pointAtDistanceNorth(LAT, LON, km);
        Order o = new Order(7L, vendorId, "Vendor " + vendorId,
                List.of(new pt.ua.cantinago.orders.domain.OrderLine(20L, "Sopa", new java.math.BigDecimal("1.00"), 1)),
                pt.ua.cantinago.orders.domain.DeliveryLocation.address("Rua de Teste", to[0], to[1]), deliverAt, createdAt,
                new java.math.BigDecimal("2.50"), "1111", "token-" + id);
        ReflectionTestUtils.setField(o, "id", id);
        ReflectionTestUtils.setField(o, "status", OrderStatus.READY);
        return o;
    }

    private void bikeAtCentre(int battery) {
        when(bikes.bikeInUse(TIAGO)).thenReturn(Optional.of(new CourierBikes.BikeInUse(EBikeType.NORMAL, battery, LAT, LON, null)));
    }

    private void vendorAt(long vendorId, double kmNorth) {
        double[] p = pt.ua.cantinago.orders.domain.Geo.pointAtDistanceNorth(LAT, LON, kmNorth);
        java.util.Map<Long, pt.ua.cantinago.orders.domain.GeoPoint> map = new java.util.HashMap<>(vendors.all());
        map.put(vendorId, new pt.ua.cantinago.orders.domain.GeoPoint(p[0], p[1]));
        when(vendors.all()).thenReturn(map);
    }

    private void ready(Order... list) {
        when(orders.findByStatusOrderByDeliverAtAscCreatedAtAsc(OrderStatus.READY)).thenReturn(List.of(list));
    }

    /** BR18: a 5 km trip needs 6 km of range with the 20 % margin; at 0.5 km per % that is 12 %. */
    @ParameterizedTest(name = "battery {0} % → offered {1}")
    @CsvSource({"12, true", "11, false"})
    void br18OffersOnlyWhatTheBatteryCanFinish(int battery, boolean offered) {
        bikeAtCentre(battery);
        vendorAt(2L, 0);
        ready(readyOrder(201L, 2L, 5.0, NOW, NOW));

        assertThat(dispatch.offer(TIAGO).isPresent()).isEqualTo(offered);
        assertThat(dispatch.waiting(TIAGO)).isEqualTo(offered ? 1 : 0);
    }

    /** BR18: the trip includes the ride to the point of sale, not only the delivery leg. */
    @Test
    void br18CountsTheRideToThePointOfSale() {
        bikeAtCentre(12);
        vendorAt(2L, 1.0); // 1 km out, then 4 km on to the address: 5 km in all
        ready(readyOrder(201L, 2L, 5.0, NOW, NOW));
        assertThat(dispatch.offer(TIAGO)).isPresent();

        vendorAt(2L, -1.0); // 1 km the other way, then 6 km back past the bike: 7 km
        assertThat(dispatch.offer(TIAGO)).isEmpty();
    }

    @Test
    void br18AFarPointOfSaleIsSkippedForAReachableOne() {
        bikeAtCentre(12);
        vendorAt(2L, -1.0); // 1 + 6 = 7 km: out of range
        vendorAt(3L, 0);
        ready(readyOrder(201L, 2L, 5.0, NOW, NOW), readyOrder(202L, 3L, 5.0, NOW.plusSeconds(600), NOW));

        assertThat(dispatch.offer(TIAGO)).get().extracting(Proposal::getOrderId).isEqualTo(202L);
    }

    /** US6.3: for the same delivery time, the nearer point of sale first. */
    @Test
    void sameDeliveryTimeNearerPointOfSaleFirst() {
        vendorAt(2L, 1.5);
        vendorAt(3L, 0.2);
        ready(readyOrder(201L, 2L, 1.0, NOW, NOW.minusSeconds(60)), readyOrder(202L, 3L, 1.0, NOW, NOW));

        assertThat(dispatch.offer(TIAGO)).get().extracting(Proposal::getOrderId).isEqualTo(202L);
    }

    /** US6.3: an order due earlier goes first even when its point of sale is farther. */
    @Test
    void anEarlierDeliveryTimeBeatsANearerPointOfSale() {
        vendorAt(2L, 1.5);
        vendorAt(3L, 0.2);
        ready(readyOrder(202L, 3L, 1.0, NOW.plusSeconds(300), NOW), readyOrder(201L, 2L, 1.0, NOW, NOW));

        assertThat(dispatch.offer(TIAGO)).get().extracting(Proposal::getOrderId).isEqualTo(201L);
    }

    /** Same delivery time and distance: the order placed first. */
    @Test
    void sameTimeAndDistanceOldestFirst() {
        vendorAt(2L, 0.5);
        ready(readyOrder(202L, 2L, 1.0, NOW, NOW), readyOrder(201L, 2L, 1.0, NOW, NOW.minusSeconds(60)));

        assertThat(dispatch.offer(TIAGO)).get().extracting(Proposal::getOrderId).isEqualTo(201L);
    }

    /** Without a known position the bike counts as at the campus centre, and so does a point of sale. */
    @Test
    void unknownPositionsCountAsTheCampusCentre() {
        when(bikes.bikeInUse(TIAGO)).thenReturn(Optional.of(new CourierBikes.BikeInUse(EBikeType.NORMAL, 12, null, null, null)));
        ready(readyOrder(201L, 9L, 5.0, NOW, NOW)); // vendor 9 has no position
        assertThat(dispatch.offer(TIAGO)).isPresent();
    }

    @Test
    void anUnknownBikePositionCannotStretchTheRange() {
        when(bikes.bikeInUse(TIAGO)).thenReturn(Optional.of(new CourierBikes.BikeInUse(EBikeType.NORMAL, 11, null, null, null)));
        ready(readyOrder(201L, 9L, 5.0, NOW, NOW));
        assertThat(dispatch.offer(TIAGO)).isEmpty();
    }

    /** Review fix: telemetry carries no position yet, so a delivery made since then tells where the bike is. */
    @Test
    void aDeliveryMadeAfterTheLastPositionMovesTheBike() {
        when(bikes.bikeInUse(TIAGO)).thenReturn(Optional.of(
                new CourierBikes.BikeInUse(EBikeType.NORMAL, 12, LAT, LON, NOW.minusSeconds(3600))));
        Order last = readyOrder(150L, 2L, 4.0, NOW.minusSeconds(1200), NOW.minusSeconds(3000));
        ReflectionTestUtils.setField(last, "deliveredAt", NOW.minusSeconds(600));
        when(orders.findFirstByCourierIdAndStatusOrderByDeliveredAtDesc(TIAGO, OrderStatus.DELIVERED))
                .thenReturn(Optional.of(last));
        vendorAt(2L, 0);
        ready(readyOrder(201L, 2L, 5.0, NOW, NOW)); // 4 km back to the shop, then 5 km: out of range at 12 %

        assertThat(dispatch.offer(TIAGO)).isEmpty();
    }

    @Test
    void aDeliveryOlderThanTheLastPositionDoesNotMoveTheBike() {
        when(bikes.bikeInUse(TIAGO)).thenReturn(Optional.of(
                new CourierBikes.BikeInUse(EBikeType.NORMAL, 12, LAT, LON, NOW.minusSeconds(3600))));
        Order last = readyOrder(150L, 2L, 4.0, NOW.minusSeconds(9000), NOW.minusSeconds(9000));
        ReflectionTestUtils.setField(last, "deliveredAt", NOW.minusSeconds(7200));
        when(orders.findFirstByCourierIdAndStatusOrderByDeliveredAtDesc(TIAGO, OrderStatus.DELIVERED))
                .thenReturn(Optional.of(last));
        vendorAt(2L, 0);
        ready(readyOrder(201L, 2L, 5.0, NOW, NOW));

        assertThat(dispatch.offer(TIAGO)).isPresent();
    }

    // --- SCRUM-48 (US6.2): orders for the same destination in one trip ---

    private void carrying(Order... held) {
        for (Order o : held) {
            ReflectionTestUtils.setField(o, "courierId", TIAGO);
        }
        when(orders.findByCourierIdAndStatusInOrderByDeliverAt(TIAGO,
                List.of(OrderStatus.ASSIGNED, OrderStatus.PICKED_UP))).thenReturn(List.of(held));
    }

    private static Order held(long id, double km, Instant deliverAt, OrderStatus status) {
        Order o = readyOrder(id, 2L, km, deliverAt, NOW.minusSeconds(600));
        ReflectionTestUtils.setField(o, "status", status);
        return o;
    }

    /** US6.2: after accepting one order, the courier is offered first one for the same destination. */
    @Test
    void anOrderForTheSameDestinationComesFirst() {
        vendorAt(2L, 0);
        carrying(held(150L, 1.0, NOW, OrderStatus.ASSIGNED));
        Order near = readyOrder(201L, 2L, 0.5, NOW, NOW);
        Order sameStop = readyOrder(202L, 2L, 1.0, NOW.plusSeconds(600), NOW);
        ready(near, sameStop);

        assertThat(dispatch.offer(TIAGO)).get().extracting(Proposal::getOrderId).isEqualTo(202L);
        assertThat(dispatch.groupedWith(TIAGO, sameStop)).contains(150L);
        assertThat(dispatch.groupedWith(TIAGO, near)).isEmpty();
    }

    /** Once the courier picked their order up, the trip has left the point of sale: no grouping. */
    @Test
    void aPickedUpOrderDoesNotGroup() {
        vendorAt(2L, 0);
        carrying(held(150L, 1.0, NOW, OrderStatus.PICKED_UP));
        Order sameStop = readyOrder(202L, 2L, 1.0, NOW.plusSeconds(600), NOW);
        ready(readyOrder(201L, 2L, 0.5, NOW, NOW), sameStop);

        assertThat(dispatch.offer(TIAGO)).get().extracting(Proposal::getOrderId).isEqualTo(201L);
        assertThat(dispatch.groupedWith(TIAGO, sameStop)).isEmpty();
    }

    /** Same destination but due much later: the usual order (US6.3) stands. */
    @Test
    void anOrderDueMuchLaterDoesNotGroup() {
        vendorAt(2L, 0);
        carrying(held(150L, 1.0, NOW, OrderStatus.ASSIGNED));
        ready(readyOrder(201L, 2L, 0.5, NOW, NOW), readyOrder(202L, 2L, 1.0, NOW.plusSeconds(901), NOW));

        assertThat(dispatch.offer(TIAGO)).get().extracting(Proposal::getOrderId).isEqualTo(201L);
    }

    /** BR18 still applies to an order that would group. */
    @Test
    void br18StillAppliesToAGroupedOrder() {
        bikeAtCentre(11);
        vendorAt(2L, 0);
        carrying(held(150L, 5.0, NOW, OrderStatus.ASSIGNED));
        ready(readyOrder(202L, 2L, 5.0, NOW, NOW));

        assertThat(dispatch.offer(TIAGO)).isEmpty();
    }
}
