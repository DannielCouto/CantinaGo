package pt.ua.cantinago.accounts.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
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
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.CourierApplicationConflictException;
import pt.ua.cantinago.accounts.CourierApplicationService;
import pt.ua.cantinago.accounts.InvalidStudentNumberException;
import pt.ua.cantinago.accounts.SafetyTrainingRequiredException;
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.accounts.domain.CourierApplication;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;

/** US1.2 and US1.3 over HTTP: status codes and who may decide. */
@WebMvcTest(CourierApplicationController.class)
@Import({SecurityConfig.class, ClockConfig.class})
class CourierApplicationControllerTest {

    private static final Instant T = Instant.parse("2026-12-05T10:00:00Z");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private CourierApplicationService applications;

    @MockitoBean
    private AccountService accounts;

    private static RequestPostProcessor ines() {
        return jwt().jwt(j -> j.subject("8")).authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
    }

    private static RequestPostProcessor marta() {
        return jwt().jwt(j -> j.subject("1")).authorities(new SimpleGrantedAuthority("ROLE_MANAGER"));
    }

    private static CourierApplication pending() {
        return CourierApplication.withId(12L, 8L, "104512", T);
    }

    @BeforeEach
    void setUp() {
        when(accounts.findById(8L)).thenReturn(Optional.of(
                UserAccount.withId(8L, "Inês Carvalho", "ines@ua.test", Set.of(Role.CUSTOMER))));
    }

    @Test
    void applyReturns201WithLocation() throws Exception {
        when(applications.apply(8L, "104512")).thenReturn(pending());

        mvc.perform(post("/api/courier-applications").with(ines()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentNumber\":\"104512\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/courier-applications/12"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.studentNumber").value("104512"))
                .andExpect(jsonPath("$.name").value("Inês Carvalho"));
    }

    @Test
    void applyWithInvalidNumberIs400() throws Exception {
        when(applications.apply(8L, "1234")).thenThrow(new InvalidStudentNumberException());

        mvc.perform(post("/api/courier-applications").with(ines()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentNumber\":\"1234\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value("Student number must have 5 or 6 digits"));
    }

    @Test
    void mineReturnsTheLatestApplication() throws Exception {
        when(applications.mine(8L)).thenReturn(Optional.of(pending()));

        mvc.perform(get("/api/courier-applications/mine").with(ines()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(12));
    }

    @Test
    void mineIs204WhenNone() throws Exception {
        when(applications.mine(8L)).thenReturn(Optional.empty());

        mvc.perform(get("/api/courier-applications/mine").with(ines()))
                .andExpect(status().isNoContent());
    }

    @Test
    void listIsForbiddenForCustomers() throws Exception {
        mvc.perform(get("/api/courier-applications").param("status", "PENDING").with(ines()))
                .andExpect(status().isForbidden());
    }

    @Test
    void managerListsPendingWithNameAndEmail() throws Exception {
        when(applications.pending()).thenReturn(List.of(pending()));

        mvc.perform(get("/api/courier-applications").param("status", "PENDING").with(marta()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Inês Carvalho"))
                .andExpect(jsonPath("$[0].email").value("ines@ua.test"))
                .andExpect(jsonPath("$[0].studentNumber").value("104512"));
    }

    @Test
    void approvePassesTrainingFlagAndManagerId() throws Exception {
        CourierApplication approved = pending();
        approved.approve(1L, T);
        when(applications.approve(12L, 1L, true)).thenReturn(approved);

        mvc.perform(post("/api/courier-applications/12/approve").with(marta()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"safetyTrainingDone\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
        verify(applications).approve(12L, 1L, true);
    }

    @Test
    void customerCannotApprove() throws Exception {
        mvc.perform(post("/api/courier-applications/12/approve").with(ines()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"safetyTrainingDone\":true}"))
                .andExpect(status().isForbidden());
        verify(applications, never()).approve(anyLong(), anyLong(), anyBoolean());
    }

    @Test
    void approveWithoutTrainingIs422() throws Exception {
        when(applications.approve(12L, 1L, false)).thenThrow(new SafetyTrainingRequiredException());

        mvc.perform(post("/api/courier-applications/12/approve").with(marta()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"safetyTrainingDone\":false}"))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void approveTwiceIs409() throws Exception {
        when(applications.approve(12L, 1L, true))
                .thenThrow(new CourierApplicationConflictException("Courier application 12 was already approved"));

        mvc.perform(post("/api/courier-applications/12/approve").with(marta()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"safetyTrainingDone\":true}"))
                .andExpect(status().isConflict());
    }

    @Test
    void rejectSendsTheReason() throws Exception {
        CourierApplication rejected = pending();
        rejected.reject(1L, "Sem formação", T);
        when(applications.reject(12L, 1L, "Sem formação")).thenReturn(rejected);

        mvc.perform(post("/api/courier-applications/12/reject").with(marta()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Sem formação\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rejectionReason").value("Sem formação"));
    }

    @Test
    void customerCannotReject() throws Exception {
        mvc.perform(post("/api/courier-applications/12/reject").with(ines()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Sem formação\"}"))
                .andExpect(status().isForbidden());
        verify(applications, never()).reject(anyLong(), anyLong(), any());
    }

    @Test
    void rejectWithBlankReasonIs400() throws Exception {
        mvc.perform(post("/api/courier-applications/12/reject").with(marta()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"  \"}"))
                .andExpect(status().isBadRequest());
        verify(applications, never()).reject(anyLong(), anyLong(), any());
    }

    @Test
    void unauthenticatedIs401() throws Exception {
        mvc.perform(get("/api/courier-applications/mine"))
                .andExpect(status().isUnauthorized());
    }
}
