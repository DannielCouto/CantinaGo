package pt.ua.cantinago.orders.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import pt.ua.cantinago.ClockConfig;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;
import pt.ua.cantinago.orders.ProblemNotFoundException;
import pt.ua.cantinago.orders.ProblemService;
import pt.ua.cantinago.orders.domain.Order;
import pt.ua.cantinago.orders.domain.OrderFixtures;
import pt.ua.cantinago.orders.domain.OrderStatus;
import pt.ua.cantinago.orders.domain.Photo;
import pt.ua.cantinago.orders.domain.ProblemReport;
import pt.ua.cantinago.orders.domain.ProblemReport.Item;

/** SCRUM-61 */
@WebMvcTest(ProblemController.class)
@Import({SecurityConfig.class, ClockConfig.class})
class ProblemControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ProblemService problems;

    @MockitoBean
    private AccountService accounts;

    private ProblemReport report;

    @BeforeEach
    void setUp() {
        Order o = OrderFixtures.order(OrderStatus.DELIVERED);
        ReflectionTestUtils.setField(o, "id", 101L);
        report = ProblemReport.of(o, "Faltou a francesinha", List.of(new Item(20L, 1)),
                new Photo(new byte[] {1, 2, 3}, "image/png"), OrderFixtures.T);
        ReflectionTestUtils.setField(report, "id", 9L);
        when(accounts.findById(7L)).thenReturn(Optional.of(
                UserAccount.withId(7L, "Inês Carvalho", "ines@ua.test", Set.of(Role.CUSTOMER))));
    }

    private static RequestPostProcessor as(String id, String role) {
        return jwt().jwt(j -> j.subject(id)).authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }

    private static MockMultipartFile json(String body) {
        return new MockMultipartFile("report", "", MediaType.APPLICATION_JSON_VALUE, body.getBytes());
    }

    @Test
    void customerReportsWithAPhoto() throws Exception {
        when(problems.report(eq(7L), eq(101L), eq("Faltou a francesinha"), eq(List.of(new Item(20L, 1))), any()))
                .thenReturn(report);

        mvc.perform(multipart("/api/orders/101/problem")
                        .file(json("{\"description\":\"Faltou a francesinha\",\"items\":[{\"productId\":20,\"quantity\":1}]}"))
                        .file(new MockMultipartFile("photo", "saco.png", "image/png", new byte[] {1, 2, 3}))
                        .with(as("7", "CUSTOMER")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.refundAmount").value(4.50))
                .andExpect(jsonPath("$.hasPhoto").value(true));
        verify(problems).report(eq(7L), eq(101L), eq("Faltou a francesinha"), eq(List.of(new Item(20L, 1))),
                eq(new Photo(new byte[] {1, 2, 3}, "image/png")));
    }

    @Test
    void thePhotoIsOptional() throws Exception {
        when(problems.report(eq(7L), eq(101L), any(), any(), eq(null))).thenReturn(report);

        mvc.perform(multipart("/api/orders/101/problem")
                        .file(json("{\"description\":\"Faltou\",\"items\":[{\"productId\":20,\"quantity\":1}]}"))
                        .with(as("7", "CUSTOMER")))
                .andExpect(status().isCreated());
    }

    @Test
    void aDescriptionIsRequired() throws Exception {
        mvc.perform(multipart("/api/orders/101/problem")
                        .file(json("{\"description\":\"\",\"items\":[{\"productId\":20,\"quantity\":1}]}"))
                        .with(as("7", "CUSTOMER")))
                .andExpect(status().isBadRequest());
        verify(problems, never()).report(anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void operatorSeesWhatToDecide() throws Exception {
        when(problems.pending()).thenReturn(List.of(report));
        when(problems.orderOf(report)).thenReturn(OrderFixtures.order(OrderStatus.DELIVERED));

        mvc.perform(get("/api/assistance/problems").with(as("4", "OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(9))
                .andExpect(jsonPath("$[0].orderId").value(101))
                .andExpect(jsonPath("$[0].vendorName").value("Cantina do Crasto"))
                .andExpect(jsonPath("$[0].customerName").value("Inês Carvalho"))
                .andExpect(jsonPath("$[0].customerEmail").value("ines@ua.test"))
                .andExpect(jsonPath("$[0].description").value("Faltou a francesinha"))
                .andExpect(jsonPath("$[0].lines[0].productName").value("Francesinha"))
                .andExpect(jsonPath("$[0].refundAmount").value(4.50))
                .andExpect(jsonPath("$[0].hasPhoto").value(true));
    }

    @Test
    void operatorApprovesAndRejects() throws Exception {
        when(problems.approve(4L, 9L)).thenReturn(report);
        when(problems.reject(4L, 9L, "Estava no saco")).thenReturn(report);

        mvc.perform(post("/api/assistance/problems/9/approve").with(as("4", "OPERATOR")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/assistance/problems/9/reject").with(as("4", "OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Estava no saco\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/assistance/problems/9/reject").with(as("4", "OPERATOR"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest());

        verify(problems).approve(4L, 9L);
        verify(problems).reject(4L, 9L, "Estava no saco");
    }

    @ParameterizedTest
    @ValueSource(strings = {"COURIER", "CUSTOMER", "STAFF", "MANAGER"})
    void onlyTheOperatorDecides(String role) throws Exception {
        mvc.perform(get("/api/assistance/problems").with(as("7", role))).andExpect(status().isForbidden());
        mvc.perform(post("/api/assistance/problems/9/approve").with(as("7", role))).andExpect(status().isForbidden());
    }

    @Test
    void onlyCustomersReport() throws Exception {
        mvc.perform(multipart("/api/orders/101/problem")
                        .file(json("{\"description\":\"x\",\"items\":[{\"productId\":20,\"quantity\":1}]}"))
                        .with(as("4", "OPERATOR")))
                .andExpect(status().isForbidden());
    }

    @Test
    void thePhotoIsServedAsTheImageItIs() throws Exception {
        when(problems.photo(9L, 4L, true)).thenReturn(Optional.of(new Photo(new byte[] {1, 2, 3}, "image/png")));

        mvc.perform(get("/api/problems/9/photo").with(as("4", "OPERATOR")))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(new byte[] {1, 2, 3}));
    }

    @Test
    void anotherCustomersPhotoIs404() throws Exception {
        when(problems.photo(9L, 8L, false)).thenThrow(new ProblemNotFoundException(9L));

        mvc.perform(get("/api/problems/9/photo").with(as("8", "CUSTOMER"))).andExpect(status().isNotFound());
    }

    @Test
    void noPhotoIs404() throws Exception {
        when(problems.photo(9L, 7L, false)).thenReturn(Optional.empty());

        mvc.perform(get("/api/problems/9/photo").with(as("7", "CUSTOMER"))).andExpect(status().isNotFound());
    }
}
