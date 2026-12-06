package pt.ua.cantinago.fleet.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import pt.ua.cantinago.ClockConfig;
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.fleet.FleetService;
import pt.ua.cantinago.fleet.domain.EBike;
import pt.ua.cantinago.fleet.domain.EBikeNotAvailableException;
import pt.ua.cantinago.fleet.domain.EBikeStatus;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.fleet.domain.Station;

@WebMvcTest({EBikeAdminController.class, StationController.class})
@Import({SecurityConfig.class, ClockConfig.class})
class EBikeAdminControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private FleetService fleet;

    private final Station crasto = station(3L, "Cantina do Crasto", 8);

    private static Station station(long id, String name, int capacity) {
        Station s = new Station(name, 40.62, -8.65, capacity);
        ReflectionTestUtils.setField(s, "id", id);
        return s;
    }

    private static RequestPostProcessor as(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    /** US7.3: location, battery and state of every bike, for the manager and the operator. */
    @Test
    void managerSeesTheWholeFleet() throws Exception {
        EBike bike = new EBike("EB-12", EBikeType.NORMAL, EBikeStatus.MAINTENANCE, 40, crasto);
        when(fleet.allEBikes()).thenReturn(List.of(bike));

        mvc.perform(get("/api/ebikes").with(as("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("EB-12"))
                .andExpect(jsonPath("$[0].status").value("MAINTENANCE"))
                .andExpect(jsonPath("$[0].stationName").value("Cantina do Crasto"))
                .andExpect(jsonPath("$[0].battery").value(40));
    }

    @Test
    void courierCannotSeeTheWholeFleet() throws Exception {
        mvc.perform(get("/api/ebikes").with(as("COURIER"))).andExpect(status().isForbidden());
    }

    /** US7.7 */
    @Test
    void operatorRegistersAnEBike() throws Exception {
        when(fleet.registerEBike("EB-31", EBikeType.CARGO, 3L))
                .thenReturn(new EBike("EB-31", EBikeType.CARGO, EBikeStatus.AVAILABLE, 100, crasto));

        mvc.perform(post("/api/ebikes").with(as("OPERATOR")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"EB-31\",\"type\":\"CARGO\",\"stationId\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AVAILABLE"));
    }

    @Test
    void managerCannotRegisterEBikes() throws Exception {
        mvc.perform(post("/api/ebikes").with(as("MANAGER")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"EB-31\",\"type\":\"CARGO\",\"stationId\":3}"))
                .andExpect(status().isForbidden());
        verify(fleet, never()).registerEBike(anyString(), any(), anyLong());
    }

    @Test
    void operatorRegistersAStation() throws Exception {
        when(fleet.registerStation("Ciências", 40.63, -8.66, 8)).thenReturn(station(6L, "Ciências", 8));

        mvc.perform(post("/api/stations").with(as("OPERATOR")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Ciências\",\"latitude\":40.63,\"longitude\":-8.66,\"capacity\":8}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(6));
    }

    /** US7.8 */
    @Test
    void operatorRetiresAnEBike() throws Exception {
        when(fleet.retire("EB-05")).thenReturn(new EBike("EB-05", EBikeType.NORMAL, EBikeStatus.RETIRED, 55, null));

        mvc.perform(post("/api/ebikes/EB-05/retire").with(as("OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RETIRED"))
                .andExpect(jsonPath("$.stationName").doesNotExist());
    }

    @Test
    void retiringABikeInUseIs409() throws Exception {
        when(fleet.retire("EB-07")).thenThrow(new EBikeNotAvailableException("EB-07", "cannot be retired while IN_USE"));

        mvc.perform(post("/api/ebikes/EB-07/retire").with(as("OPERATOR"))).andExpect(status().isConflict());
    }

    @Test
    void operatorDeactivatesAndActivates() throws Exception {
        when(fleet.deactivate("EB-01")).thenReturn(new EBike("EB-01", EBikeType.NORMAL, EBikeStatus.MAINTENANCE, 90, crasto));
        when(fleet.activate("EB-01")).thenReturn(new EBike("EB-01", EBikeType.NORMAL, EBikeStatus.AVAILABLE, 90, crasto));

        mvc.perform(post("/api/ebikes/EB-01/deactivate").with(as("OPERATOR")))
                .andExpect(jsonPath("$.status").value("MAINTENANCE"));
        mvc.perform(post("/api/ebikes/EB-01/activate").with(as("OPERATOR")))
                .andExpect(jsonPath("$.status").value("AVAILABLE"));
    }

    private static RequestPostProcessor sofia() {
        return jwt().jwt(j -> j.subject("5")).authorities(new SimpleGrantedAuthority("ROLE_OPERATOR"));
    }

    private pt.ua.cantinago.fleet.domain.EBikeMove move() {
        EBike bike = new EBike("EB-07", EBikeType.NORMAL, EBikeStatus.AVAILABLE, 80, crasto);
        return new pt.ua.cantinago.fleet.domain.EBikeMove(bike, station(1L, "Biblioteca", 10), crasto,
                java.time.Instant.parse("2026-12-06T10:00:00Z"), 5L);
    }

    /** SCRUM-1130 (US7.13): the operator records a move; who moved it comes from the token. */
    @Test
    void operatorMovesAnEBike() throws Exception {
        when(fleet.move("EB-07", 3L, 5L)).thenReturn(move());

        mvc.perform(post("/api/ebikes/EB-07/moves").with(sofia())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"toStationId\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ebikeCode").value("EB-07"))
                .andExpect(jsonPath("$.from").value("Biblioteca"))
                .andExpect(jsonPath("$.to").value("Cantina do Crasto"))
                .andExpect(jsonPath("$.movedAt").value("2026-12-06T10:00:00Z"));
    }

    @Test
    void aMoveNeedsADestination() throws Exception {
        mvc.perform(post("/api/ebikes/EB-07/moves").with(sofia())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        org.mockito.Mockito.verifyNoInteractions(fleet);
    }

    @Test
    void aBikeInUseIsNotMoved() throws Exception {
        when(fleet.move("EB-07", 3L, 5L)).thenThrow(new EBikeNotAvailableException("EB-07", "cannot be moved while IN_USE"));

        mvc.perform(post("/api/ebikes/EB-07/moves").with(sofia())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"toStationId\":3}"))
                .andExpect(status().isConflict());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"MANAGER", "COURIER", "TECHNICIAN"})
    void onlyTheOperatorMovesEBikes(String role) throws Exception {
        mvc.perform(post("/api/ebikes/EB-07/moves").with(as(role))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"toStationId\":3}"))
                .andExpect(status().isForbidden());
        org.mockito.Mockito.verifyNoInteractions(fleet);
    }

    @Test
    void theOperatorAndTheManagerSeeTheLatestMoves() throws Exception {
        when(fleet.recentMoves()).thenReturn(List.of(move()));

        for (RequestPostProcessor who : List.of(sofia(), as("MANAGER"))) {
            mvc.perform(get("/api/ebikes/moves").with(who))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].ebikeCode").value("EB-07"))
                    .andExpect(jsonPath("$[0].to").value("Cantina do Crasto"));
        }
        mvc.perform(get("/api/ebikes/moves").with(as("COURIER"))).andExpect(status().isForbidden());
    }
}
