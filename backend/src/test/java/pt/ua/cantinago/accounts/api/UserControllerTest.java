package pt.ua.cantinago.accounts.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.cantinago.ClockConfig;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.InvalidCredentialsException;
import pt.ua.cantinago.accounts.SecurityConfig;
import pt.ua.cantinago.accounts.SessionTooOldException;
import pt.ua.cantinago.accounts.domain.Role;
import pt.ua.cantinago.accounts.domain.UserAccount;

@WebMvcTest({UserController.class, AuthController.class})
@Import({SecurityConfig.class, ClockConfig.class})
class UserControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AccountService accounts;

    private final UserAccount tiago =
            UserAccount.withId(7L, "Tiago Almeida", "tiago@ua.pt", Set.of(Role.COURIER));

    @Test
    void loginReturnsTokenAndUser() throws Exception {
        when(accounts.login("tiago@ua.pt", "pw")).thenReturn(new AccountService.Login("signed", tiago));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"tiago@ua.pt\",\"password\":\"pw\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("signed"))
                .andExpect(jsonPath("$.user.roles[0]").value("COURIER"));
    }

    /** After a courier application is approved, a new token carries the new role. */
    @Test
    void refreshReturnsNewTokenWithCurrentRoles() throws Exception {
        UserAccount approved = UserAccount.withId(8L, "Inês Carvalho", "ines@ua.test", Set.of(Role.CUSTOMER, Role.COURIER));
        Instant loggedIn = Instant.parse("2026-12-05T08:00:00Z");
        when(accounts.refresh(8L, loggedIn)).thenReturn(new AccountService.Login("fresh", approved));

        mvc.perform(post("/api/auth/refresh")
                        .with(jwt().jwt(j -> j.subject("8").claim("auth_time", loggedIn))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("fresh"))
                .andExpect(jsonPath("$.user.roles", org.hamcrest.Matchers.hasItem("COURIER")));
    }

    /** Tokens issued before the login time was added count from when they were issued. */
    @Test
    void refreshOfATokenWithoutLoginTimeCountsFromItsIssue() throws Exception {
        Instant issued = Instant.parse("2026-12-05T09:00:00Z");
        when(accounts.refresh(7L, issued)).thenReturn(new AccountService.Login("fresh", tiago));

        mvc.perform(post("/api/auth/refresh").with(jwt().jwt(j -> j.subject("7").issuedAt(issued))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("fresh"));
    }

    @Test
    void refreshOfASessionTooOldIs401ProblemDetail() throws Exception {
        Instant loggedIn = Instant.parse("2026-12-04T08:00:00Z");
        when(accounts.refresh(7L, loggedIn)).thenThrow(new SessionTooOldException());

        mvc.perform(post("/api/auth/refresh")
                        .with(jwt().jwt(j -> j.subject("7").claim("auth_time", loggedIn))))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void refreshWithoutTokenIs401() throws Exception {
        mvc.perform(post("/api/auth/refresh")).andExpect(status().isUnauthorized());
    }

    @Test
    void badCredentialsAre401ProblemDetail() throws Exception {
        when(accounts.login(any(), any())).thenThrow(new InvalidCredentialsException());

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"tiago@ua.pt\",\"password\":\"bad\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void loginWithoutEmailIs400() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"pw\"}"))
                .andExpect(status().isBadRequest());
    }

    /** US1.5: a request without authentication is 401. */
    @Test
    void meWithoutTokenIs401ProblemDetail() throws Exception {
        mvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void meReturnsTheAuthenticatedUser() throws Exception {
        when(accounts.findById(7L)).thenReturn(Optional.of(tiago));

        mvc.perform(get("/api/users/me").with(jwt().jwt(j -> j.subject("7"))
                        .authorities(new SimpleGrantedAuthority("ROLE_COURIER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("tiago@ua.pt"));
    }

    /** US1.5: a request to an endpoint of another role is 403. */
    @Test
    void courierCannotListUsers() throws Exception {
        mvc.perform(get("/api/users").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_COURIER"))))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));
        verifyNoInteractions(accounts);
    }

    @Test
    void adminListsUsers() throws Exception {
        when(accounts.listUsers()).thenReturn(List.of(tiago));

        mvc.perform(get("/api/users").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Tiago Almeida"));
    }

    @Test
    void adminSetsRoles() throws Exception {
        UserAccount staff = UserAccount.withId(7L, "Tiago Almeida", "tiago@ua.pt", Set.of(Role.STAFF));
        when(accounts.setRoles(7L, Set.of(Role.STAFF))).thenReturn(staff);

        mvc.perform(put("/api/users/7/roles").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"roles\":[\"STAFF\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles[0]").value("STAFF"));
    }

    @Test
    void adminCreatesUser() throws Exception {
        UserAccount ines = UserAccount.withId(8L, "Inês Carvalho", "ines@ua.pt", Set.of(Role.CUSTOMER));
        when(accounts.createUser("Inês Carvalho", "ines@ua.pt", "a-password", Set.of(Role.CUSTOMER)))
                .thenReturn(ines);

        mvc.perform(post("/api/users").with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Inês Carvalho","email":"ines@ua.pt","password":"a-password",
                                 "roles":["CUSTOMER"]}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(8));
    }
}
