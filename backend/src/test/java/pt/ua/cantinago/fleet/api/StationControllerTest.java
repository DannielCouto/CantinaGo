package pt.ua.cantinago.fleet.api;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import pt.ua.cantinago.ClockConfig;
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.fleet.FleetService;
import pt.ua.cantinago.fleet.domain.EBike;
import pt.ua.cantinago.fleet.domain.EBikeStatus;
import pt.ua.cantinago.fleet.domain.EBikeType;
import pt.ua.cantinago.fleet.domain.Station;

/** Reading stations and their e-bikes is public (no token); changing capacity is for the manager. */
@WebMvcTest(StationController.class)
@Import({SecurityConfig.class, ClockConfig.class})
class StationControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private FleetService fleet;

    @Test
    void listsStations() throws Exception {
        when(fleet.listStations()).thenReturn(List.of(new Station("Biblioteca", 40.63, -8.65, 10)));

        mvc.perform(get("/api/stations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Biblioteca"))
                .andExpect(jsonPath("$[0].capacity").value(10));
    }

    @Test
    void listsReservableEBikesFilteredByType() throws Exception {
        Station station = new Station("Biblioteca", 40.63, -8.65, 10);
        when(fleet.findStation(1L)).thenReturn(Optional.of(station));
        when(fleet.reservableEBikes(1L, EBikeType.CARGO)).thenReturn(
                List.of(new EBike("EB-11", EBikeType.CARGO, EBikeStatus.AVAILABLE, 79, station)));

        mvc.perform(get("/api/stations/1/ebikes").param("type", "CARGO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("EB-11"))
                .andExpect(jsonPath("$[0].battery").value(79));
    }

    @Test
    void managerChangesCapacity() throws Exception {
        when(fleet.changeCapacity(4L, 6)).thenReturn(new Station("Residências", 40.63, -8.66, 6));

        mvc.perform(put("/api/stations/4/capacity").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"capacity\":6}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(6));
    }

    @Test
    void operatorCannotChangeCapacity() throws Exception {
        mvc.perform(put("/api/stations/4/capacity").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_OPERATOR")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"capacity\":6}"))
                .andExpect(status().isForbidden());
        verify(fleet, never()).changeCapacity(anyLong(), anyInt());
    }

    @Test
    void anonymousCannotChangeCapacity() throws Exception {
        mvc.perform(put("/api/stations/4/capacity").contentType(MediaType.APPLICATION_JSON).content("{\"capacity\":6}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void negativeCapacityIs400() throws Exception {
        mvc.perform(put("/api/stations/4/capacity").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_MANAGER")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"capacity\":-1}"))
                .andExpect(status().isBadRequest());
        verify(fleet, never()).changeCapacity(anyLong(), anyInt());
    }

    @Test
    void unknownStationIs404() throws Exception {
        when(fleet.findStation(99L)).thenReturn(Optional.empty());

        mvc.perform(get("/api/stations/99/ebikes"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
