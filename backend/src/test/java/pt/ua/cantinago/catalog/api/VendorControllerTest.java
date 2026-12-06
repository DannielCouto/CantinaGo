package pt.ua.cantinago.catalog.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.cantinago.ClockConfig;
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.catalog.CatalogService;
import pt.ua.cantinago.catalog.domain.Product;
import pt.ua.cantinago.catalog.domain.ServiceWindow;
import pt.ua.cantinago.catalog.domain.Vendor;

@WebMvcTest(VendorController.class)
@Import({SecurityConfig.class, ClockConfig.class})
class VendorControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CatalogService catalog;

    private final Vendor crasto = vendor();

    private static Vendor vendor() {
        Vendor v = new Vendor("Cantina do Crasto", List.of(new ServiceWindow(LocalTime.of(11, 30), LocalTime.of(14, 30))),
                Set.of(9L));
        ReflectionTestUtils.setField(v, "id", 2L);
        return v;
    }

    private static Product product(boolean soldOut) {
        Product p = new Product(2L, "Peixe grelhado", "Com legumes", new BigDecimal("3.10"));
        ReflectionTestUtils.setField(p, "id", 20L);
        p.setSoldOut(soldOut);
        return p;
    }

    /** US2.1: anyone sees the points of sale and their hours. */
    @Test
    void vendorsArePublic() throws Exception {
        when(catalog.vendors()).thenReturn(List.of(crasto));
        when(catalog.isOpenNow(crasto)).thenReturn(true);

        mvc.perform(get("/api/vendors"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Cantina do Crasto"))
                .andExpect(jsonPath("$[0].openNow").value(true))
                .andExpect(jsonPath("$[0].windows[0].opensAt").value("11:30:00"));
    }

    @Test
    void menuShowsPricesAndAvailability() throws Exception {
        when(catalog.menu(2L, null)).thenReturn(List.of(product(true)));

        mvc.perform(get("/api/vendors/2/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].price").value(3.10))
                .andExpect(jsonPath("$[0].available").value(false));
    }

    @Test
    void menuOfAGivenDay() throws Exception {
        when(catalog.menu(2L, LocalDate.of(2026, 11, 25))).thenReturn(List.of(product(false)));

        mvc.perform(get("/api/vendors/2/products").param("date", "2026-11-25"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Peixe grelhado"));
    }

    @Test
    void anInvalidDayIs400() throws Exception {
        mvc.perform(get("/api/vendors/2/products").param("date", "amanha")).andExpect(status().isBadRequest());
    }

    /** US2.2 */
    @Test
    void staffMarksSoldOut() throws Exception {
        when(catalog.setSoldOut(9L, 2L, 20L, true)).thenReturn(product(true));

        mvc.perform(put("/api/vendors/2/products/20/sold-out")
                        .with(jwt().jwt(j -> j.subject("9")).authorities(new SimpleGrantedAuthority("ROLE_STAFF")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"soldOut\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false));
    }

    @Test
    void customerCannotMarkSoldOut() throws Exception {
        mvc.perform(put("/api/vendors/2/products/20/sold-out")
                        .with(jwt().jwt(j -> j.subject("7")).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"soldOut\":true}"))
                .andExpect(status().isForbidden());
        verify(catalog, never()).setSoldOut(anyLong(), anyLong(), anyLong(), anyBoolean());
    }

    @Test
    void staffSeesTheirPointsOfSale() throws Exception {
        when(catalog.vendorsOfStaff(9L)).thenReturn(List.of(crasto));

        mvc.perform(get("/api/vendors/mine")
                        .with(jwt().jwt(j -> j.subject("9")).authorities(new SimpleGrantedAuthority("ROLE_STAFF"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(2));
    }

    @Test
    void myPointsOfSaleNeedAuthentication() throws Exception {
        mvc.perform(get("/api/vendors/mine")).andExpect(status().isUnauthorized());
    }

    /** US2.3 */
    @Test
    void staffSetTheOrderingHours() throws Exception {
        crasto.setOrderWindows(List.of(new ServiceWindow(LocalTime.of(12, 0), LocalTime.of(13, 30))));
        when(catalog.setOrderWindows(9L, 2L, List.of(new ServiceWindow(LocalTime.of(12, 0), LocalTime.of(13, 30)))))
                .thenReturn(crasto);

        mvc.perform(put("/api/vendors/2/order-hours")
                        .with(jwt().jwt(j -> j.subject("9")).authorities(new SimpleGrantedAuthority("ROLE_STAFF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"windows\":[{\"opensAt\":\"12:00\",\"closesAt\":\"13:30\"}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.windows[0].opensAt").value("11:30:00"))
                .andExpect(jsonPath("$.orderWindows[0].opensAt").value("12:00:00"))
                .andExpect(jsonPath("$.orderWindows[0].closesAt").value("13:30:00"));
    }

    @Test
    void aWindowNeedsBothEnds() throws Exception {
        mvc.perform(put("/api/vendors/2/order-hours")
                        .with(jwt().jwt(j -> j.subject("9")).authorities(new SimpleGrantedAuthority("ROLE_STAFF")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"windows\":[{\"opensAt\":\"12:00\"}]}"))
                .andExpect(status().isBadRequest());
        verify(catalog, never()).setOrderWindows(anyLong(), anyLong(), any());
    }

    @Test
    void customersDoNotSetOrderingHours() throws Exception {
        mvc.perform(put("/api/vendors/2/order-hours")
                        .with(jwt().jwt(j -> j.subject("7")).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"windows\":[]}"))
                .andExpect(status().isForbidden());
        verify(catalog, never()).setOrderWindows(anyLong(), anyLong(), any());
    }
}
