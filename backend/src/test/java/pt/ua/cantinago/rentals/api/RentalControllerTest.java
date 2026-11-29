package pt.ua.cantinago.rentals.api;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import pt.ua.cantinago.ClockConfig;
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.fleet.StationFullException;
import pt.ua.cantinago.fleet.domain.EBikeNotAvailableException;
import pt.ua.cantinago.payments.GatewayResult;
import pt.ua.cantinago.payments.PaymentDeclinedException;
import pt.ua.cantinago.payments.PaymentService;
import pt.ua.cantinago.payments.domain.Charge;
import pt.ua.cantinago.payments.domain.ChargeType;
import pt.ua.cantinago.rentals.CourierBusyException;
import pt.ua.cantinago.rentals.RentalService;
import pt.ua.cantinago.rentals.domain.Rental;
import pt.ua.cantinago.rentals.domain.Reservation;

@WebMvcTest({ReservationController.class, RentalController.class})
@Import({SecurityConfig.class, ClockConfig.class})
class RentalControllerTest {

    private static final Instant NOW = Instant.parse("2026-11-24T12:00:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RentalService rentals;

    @MockitoBean
    private PaymentService payments;

    private static RequestPostProcessor courier() {
        return jwt().jwt(j -> j.subject("6")).authorities(new SimpleGrantedAuthority("ROLE_COURIER"));
    }

    @Test
    void courierReservesAnEBike() throws Exception {
        when(rentals.reserve(6L, "EB-07")).thenReturn(new Reservation(6L, 7L, "EB-07", NOW, Duration.ofMinutes(15)));

        mvc.perform(post("/api/reservations").with(courier())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ebikeCode\":\"EB-07\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ebikeCode").value("EB-07"))
                .andExpect(jsonPath("$.expiresAt").value("2026-11-24T12:15:00Z"));
    }

    @Test
    void customerCannotReserve() throws Exception {
        mvc.perform(post("/api/reservations")
                        .with(jwt().jwt(j -> j.subject("7")).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ebikeCode\":\"EB-07\"}"))
                .andExpect(status().isForbidden());
        verify(rentals, never()).reserve(anyLong(), anyString());
    }

    @Test
    void reservingAnUnavailableBikeIs409() throws Exception {
        when(rentals.reserve(6L, "EB-04"))
                .thenThrow(new EBikeNotAvailableException("EB-04", "has 18 % battery, below the minimum of 20 %"));

        mvc.perform(post("/api/reservations").with(courier())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ebikeCode\":\"EB-04\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("E-bike EB-04 has 18 % battery, below the minimum of 20 %"));
    }

    @Test
    void missingCodeIs400() throws Exception {
        mvc.perform(post("/api/reservations").with(courier()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cancelReservationIs204() throws Exception {
        mvc.perform(delete("/api/reservations/1").with(courier())).andExpect(status().isNoContent());
        verify(rentals).cancelReservation(6L, 1L);
    }

    @Test
    void noActiveReservationIs204() throws Exception {
        when(rentals.findActiveReservation(6L)).thenReturn(Optional.empty());

        mvc.perform(get("/api/reservations/active").with(courier())).andExpect(status().isNoContent());
    }

    @Test
    void courierUnlocksAnEBike() throws Exception {
        Rental rental = new Rental(6L, 7L, "EB-07", 3L, NOW, 120);
        when(rentals.unlock(6L, "EB-07")).thenReturn(rental);

        mvc.perform(post("/api/rentals").with(courier())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ebikeCode\":\"EB-07\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.ebikeCode").value("EB-07"))
                .andExpect(jsonPath("$.maxRentalMinutes").value(120))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void secondRentalIs409() throws Exception {
        when(rentals.unlock(6L, "EB-08")).thenThrow(new CourierBusyException("You already have an e-bike in use"));

        mvc.perform(post("/api/rentals").with(courier())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ebikeCode\":\"EB-08\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void activeRentalIsReturned() throws Exception {
        when(rentals.findActiveRental(6L)).thenReturn(Optional.of(new Rental(6L, 7L, "EB-07", 3L, NOW, 120)));

        mvc.perform(get("/api/rentals/active").with(courier()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ebikeCode").value("EB-07"));
    }

    /** US7.5/US7.6: the return answers with what was charged (sequence diagram 5). */
    @Test
    void returnShowsTheCharges() throws Exception {
        Rental rental = new Rental(6L, 7L, "EB-07", 3L, NOW, 120);
        ReflectionTestUtils.setField(rental, "id", 21L);
        rental.end(2L, NOW.plus(Duration.ofMinutes(140)));
        when(rentals.returnBike(6L, 21L, 2L)).thenReturn(rental);
        when(payments.forRental(21L)).thenReturn(List.of(
                Charge.of(ChargeType.DEPOSIT, new BigDecimal("10.00"), 21L, NOW, GatewayResult.accepted("a")),
                Charge.of(ChargeType.OVERTIME, new BigDecimal("1.00"), 21L, NOW, GatewayResult.accepted("b")),
                Charge.of(ChargeType.DEPOSIT_REFUND, new BigDecimal("10.00"), 21L, NOW, GatewayResult.accepted("c"))));

        mvc.perform(patch("/api/rentals/21").with(courier())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"endStationId\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENDED"))
                .andExpect(jsonPath("$.endStationId").value(2))
                .andExpect(jsonPath("$.durationMinutes").value(140))
                .andExpect(jsonPath("$.deposit").value(10.00))
                .andExpect(jsonPath("$.depositRefunded").value(10.00))
                .andExpect(jsonPath("$.overtime").value(1.00));
    }

    @Test
    void returnToAFullStationIs409() throws Exception {
        when(rentals.returnBike(6L, 21L, 1L)).thenThrow(new StationFullException("DETI (edifício 4)"));

        mvc.perform(patch("/api/rentals/21").with(courier())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"endStationId\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(
                        "Station DETI (edifício 4) has no free dock; return the e-bike at another station"));
    }

    @Test
    void returnWithoutStationIs400() throws Exception {
        mvc.perform(patch("/api/rentals/21").with(courier()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void declinedDepositIs402() throws Exception {
        when(rentals.unlock(6L, "EB-07")).thenThrow(new PaymentDeclinedException("card declined"));

        mvc.perform(post("/api/rentals").with(courier())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ebikeCode\":\"EB-07\"}"))
                .andExpect(status().isPaymentRequired());
    }

    /** US7.2: the courier reports a fault during the use. */
    @Test
    void courierReportsAFault() throws Exception {
        Rental rental = new Rental(6L, 7L, "EB-07", 3L, NOW, 120);
        ReflectionTestUtils.setField(rental, "id", 21L);
        rental.cancel(NOW.plus(Duration.ofMinutes(2)));
        when(rentals.reportFault(6L, 21L, "pedal partido", null)).thenReturn(rental);
        when(payments.forRental(21L)).thenReturn(List.of());

        mvc.perform(post("/api/rentals/21/fault").with(courier())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"description\":\"pedal partido\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void faultNeedsADescription() throws Exception {
        mvc.perform(post("/api/rentals/21/fault").with(courier())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"description\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rentalsNeedAuthentication() throws Exception {
        mvc.perform(get("/api/rentals/active")).andExpect(status().isUnauthorized());
    }
}
