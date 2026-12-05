package pt.ua.cantinago.orders.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import pt.ua.cantinago.ClockConfig;
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.orders.FreeTimeService;
import pt.ua.cantinago.orders.domain.WeeklySlot;

@WebMvcTest(FreeTimeController.class)
@Import({SecurityConfig.class, ClockConfig.class})
class FreeTimeControllerTest {

    private static final WeeklySlot MONDAY = new WeeklySlot(DayOfWeek.MONDAY, LocalTime.of(14, 0), LocalTime.of(18, 0));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private FreeTimeService freeTime;

    private static RequestPostProcessor tiago() {
        return jwt().jwt(j -> j.subject("6")).authorities(new SimpleGrantedAuthority("ROLE_COURIER"));
    }

    @Test
    void theCourierReadsTheirWeek() throws Exception {
        when(freeTime.mine(6L)).thenReturn(List.of(MONDAY));

        mvc.perform(get("/api/couriers/me/free-time").with(tiago()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].day").value("MONDAY"))
                .andExpect(jsonPath("$[0].start").value("14:00"))
                .andExpect(jsonPath("$[0].end").value("18:00"));
    }

    @Test
    void theCourierSavesTheirWeek() throws Exception {
        when(freeTime.replace(6L, List.of(MONDAY))).thenReturn(List.of(MONDAY));

        mvc.perform(put("/api/couriers/me/free-time").with(tiago()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"slots\":[{\"day\":\"MONDAY\",\"start\":\"14:00\",\"end\":\"18:00\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].day").value("MONDAY"));
        verify(freeTime).replace(6L, List.of(MONDAY));
    }

    @Test
    void anEmptyListClearsTheWeek() throws Exception {
        when(freeTime.replace(6L, List.of())).thenReturn(List.of());

        mvc.perform(put("/api/couriers/me/free-time").with(tiago()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"slots\":[]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void aSlotEndingBeforeItStartsIs400() throws Exception {
        mvc.perform(put("/api/couriers/me/free-time").with(tiago()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"slots\":[{\"day\":\"MONDAY\",\"start\":\"18:00\",\"end\":\"14:00\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        verify(freeTime, never()).replace(anyLong(), anyList());
    }

    @Test
    void aSlotWithoutADayIs400() throws Exception {
        mvc.perform(put("/api/couriers/me/free-time").with(tiago()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"slots\":[{\"start\":\"14:00\",\"end\":\"18:00\"}]}"))
                .andExpect(status().isBadRequest());
        verify(freeTime, never()).replace(anyLong(), anyList());
    }

    @Test
    void overlapsRefusedByTheServiceAre400() throws Exception {
        when(freeTime.replace(eq(6L), any())).thenThrow(new IllegalArgumentException("On MONDAY, 14:00–18:00 overlaps 17:00–19:00"));

        mvc.perform(put("/api/couriers/me/free-time").with(tiago()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"slots\":[{\"day\":\"MONDAY\",\"start\":\"14:00\",\"end\":\"18:00\"},"
                                + "{\"day\":\"MONDAY\",\"start\":\"17:00\",\"end\":\"19:00\"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("On MONDAY, 14:00–18:00 overlaps 17:00–19:00"));
    }

    @Test
    void aCustomerCannotSetFreeTime() throws Exception {
        mvc.perform(get("/api/couriers/me/free-time")
                        .with(jwt().jwt(j -> j.subject("7")).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void withoutATokenIs401() throws Exception {
        mvc.perform(get("/api/couriers/me/free-time")).andExpect(status().isUnauthorized());
    }
}
