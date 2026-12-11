package pt.ua.cantinago.accounts.api;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import pt.ua.cantinago.ClockConfig;
import pt.ua.cantinago.accounts.AccountCsv;
import pt.ua.cantinago.accounts.AccountImportService;
import pt.ua.cantinago.accounts.AccountService;
import pt.ua.cantinago.accounts.EmailTakenException;
import pt.ua.cantinago.accounts.ImportError;
import pt.ua.cantinago.accounts.InvalidCredentialsException;
import pt.ua.cantinago.accounts.RoleNotAssignableException;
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

    @MockitoBean
    private AccountImportService importer;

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
        when(accounts.createUser(1L, "Inês Carvalho", "ines@ua.pt", "a-password", Set.of(Role.CUSTOMER)))
                .thenReturn(ines);

        mvc.perform(post("/api/users").with(as(1, "ROLE_ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Inês Carvalho","email":"ines@ua.pt","password":"a-password",
                                 "roles":["CUSTOMER"]}"""))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/users/8"))
                .andExpect(jsonPath("$.id").value(8));
    }

    /** SCRUM-1133: the manager creates accounts for the operational roles. */
    @Test
    void managerCreatesTechnicianAccount() throws Exception {
        UserAccount rita = UserAccount.withId(20L, "Rita Nunes", "rita@ua.test", Set.of(Role.TECHNICIAN));
        when(accounts.createUser(2L, "Rita Nunes", "rita@ua.test", "a-password", Set.of(Role.TECHNICIAN)))
                .thenReturn(rita);

        mvc.perform(post("/api/users").with(as(2, "ROLE_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(account("TECHNICIAN")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.roles[0]").value("TECHNICIAN"));
    }

    @Test
    void managerGivingAdminRoleIs403ProblemDetail() throws Exception {
        when(accounts.createUser(2L, "Rita Nunes", "rita@ua.test", "a-password", Set.of(Role.ADMIN)))
                .thenThrow(new RoleNotAssignableException(Set.of(Role.ADMIN)));

        mvc.perform(post("/api/users").with(as(2, "ROLE_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(account("ADMIN")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void takenEmailIs409ProblemDetail() throws Exception {
        when(accounts.createUser(2L, "Rita Nunes", "rita@ua.test", "a-password", Set.of(Role.STAFF)))
                .thenThrow(new EmailTakenException("rita@ua.test"));

        mvc.perform(post("/api/users").with(as(2, "ROLE_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(account("STAFF")))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));
    }

    /** Boundary of the password rule: 7 characters is refused (8 is accepted above). */
    @Test
    void passwordWithSevenCharactersIs400ProblemDetail() throws Exception {
        mvc.perform(post("/api/users").with(as(2, "ROLE_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Rita Nunes","email":"rita@ua.test","password":"1234567",
                                 "roles":["STAFF"]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        verifyNoInteractions(accounts);
    }

    @Test
    void invalidEmailOrNoRolesIs400ProblemDetail() throws Exception {
        mvc.perform(post("/api/users").with(as(2, "ROLE_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Rita Nunes","email":"not-an-email","password":"a-password","roles":[]}"""))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        verifyNoInteractions(accounts);
    }

    @Test
    void unknownRoleIs400() throws Exception {
        mvc.perform(post("/api/users").with(as(2, "ROLE_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(account("BOSS")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(accounts);
    }

    /** Same email rule as the CSV import (UserAccount.EMAIL_REGEX): the domain needs a dot. */
    @Test
    void emailWithoutDotInTheDomainIs400() throws Exception {
        mvc.perform(post("/api/users").with(as(2, "ROLE_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(account("Rita Nunes", "rita@ua", "STAFF")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(accounts);
    }

    /** Boundary of the column sizes (V3): a name of 100 characters and an email of 150 are accepted... */
    @Test
    void nameOf100AndEmailOf150CharactersAreAccepted() throws Exception {
        String name = "N".repeat(UserAccount.MAX_NAME);
        String email = "e".repeat(UserAccount.MAX_EMAIL - "@ua.test".length()) + "@ua.test";
        when(accounts.createUser(2L, name, email, "a-password", Set.of(Role.STAFF)))
                .thenReturn(UserAccount.withId(20L, name, email, Set.of(Role.STAFF)));

        mvc.perform(post("/api/users").with(as(2, "ROLE_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(account(name, email, "STAFF")))
                .andExpect(status().isCreated());
    }

    /** ...and 101 or 151 are a 400, not a database error. */
    @Test
    void nameOf101OrEmailOf151CharactersIs400ProblemDetail() throws Exception {
        String longName = "N".repeat(UserAccount.MAX_NAME + 1);
        String longEmail = "e".repeat(UserAccount.MAX_EMAIL + 1 - "@ua.test".length()) + "@ua.test";

        mvc.perform(post("/api/users").with(as(2, "ROLE_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(account(longName, "rita@ua.test", "STAFF")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        mvc.perform(post("/api/users").with(as(2, "ROLE_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content(account("Rita Nunes", longEmail, "STAFF")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        verifyNoInteractions(accounts);
    }

    /** SCRUM-1133: a role other than MANAGER or ADMIN cannot create accounts. */
    @ParameterizedTest
    @ValueSource(strings = {"ROLE_STAFF", "ROLE_OPERATOR", "ROLE_TECHNICIAN", "ROLE_COURIER", "ROLE_CUSTOMER"})
    void otherRolesCannotCreateAccounts(String role) throws Exception {
        mvc.perform(post("/api/users").with(as(5, role))
                        .contentType(MediaType.APPLICATION_JSON).content(account("STAFF")))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
        verifyNoInteractions(accounts);
    }

    @Test
    void creatingAccountWithoutTokenIs401() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(account("STAFF")))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(accounts);
    }

    @Test
    void managerListsTheAccountsTheyCreated() throws Exception {
        UserAccount rita = UserAccount.withId(20L, "Rita Nunes", "rita@ua.test", Set.of(Role.TECHNICIAN));
        when(accounts.accountsCreatedBy(2L)).thenReturn(List.of(rita));

        mvc.perform(get("/api/users/created").with(as(2, "ROLE_MANAGER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("rita@ua.test"));
    }

    /** The manager creates accounts but does not manage everyone's: the full list stays ADMIN only. */
    @Test
    void managerCannotListAllUsersNorChangeRoles() throws Exception {
        mvc.perform(get("/api/users").with(as(2, "ROLE_MANAGER"))).andExpect(status().isForbidden());
        mvc.perform(put("/api/users/7/roles").with(as(2, "ROLE_MANAGER"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"roles\":[\"ADMIN\"]}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(accounts);
    }

    @Test
    void courierCannotListCreatedAccounts() throws Exception {
        mvc.perform(get("/api/users/created").with(as(7, "ROLE_COURIER"))).andExpect(status().isForbidden());
        verifyNoInteractions(accounts);
    }

    private static final String CSV = """
            name,email,password,roles
            Rita Nunes,rita@ua.test,a-password,TECHNICIAN
            """;

    private static MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "contas.csv", "text/csv", content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    /** SCRUM-1133: the administrator uploads a CSV and gets the accounts created. */
    @Test
    void adminImportsAccountsFromCsv() throws Exception {
        UserAccount rita = UserAccount.withId(20L, "Rita Nunes", "rita@ua.test", Set.of(Role.TECHNICIAN));
        when(importer.importUsers(1L, List.of(
                        new AccountCsv.Row(2, "Rita Nunes", "rita@ua.test", "a-password", "TECHNICIAN"))))
                .thenReturn(List.of(rita));

        mvc.perform(multipart("/api/users/import").file(csv(CSV)).with(as(1, "ROLE_ADMIN")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].email").value("rita@ua.test"));
    }

    @Test
    void importWithErrorsIs400ProblemDetailWithTheLines() throws Exception {
        when(importer.importUsers(org.mockito.ArgumentMatchers.eq(1L), any()))
                .thenThrow(new pt.ua.cantinago.accounts.AccountImportException(List.of(
                        new ImportError(2, ImportError.Code.EMAIL_TAKEN, "Email rita@ua.test is already in use"))));

        mvc.perform(multipart("/api/users/import").file(csv(CSV)).with(as(1, "ROLE_ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.errors[0].line").value(2))
                .andExpect(jsonPath("$.errors[0].code").value("EMAIL_TAKEN"));
    }

    /**
     * Two imports with the same email at the same time: both pass the check and the unique index
     * stops the second; it is a 409 problem detail, not a 500.
     */
    @Test
    void importLosingARaceOnTheEmailIs409ProblemDetail() throws Exception {
        when(importer.importUsers(org.mockito.ArgumentMatchers.eq(1L), any()))
                .thenThrow(new org.springframework.dao.DataIntegrityViolationException("uq_users_email"));

        mvc.perform(multipart("/api/users/import").file(csv(CSV)).with(as(1, "ROLE_ADMIN")))
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    /** A file that is not a CSV of accounts never reaches the import. */
    @Test
    void fileWithoutTheHeaderIs400() throws Exception {
        mvc.perform(multipart("/api/users/import").file(csv("Rita Nunes,rita@ua.test,a-password,STAFF\n"))
                        .with(as(1, "ROLE_ADMIN")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].code").value("HEADER"));
        verifyNoInteractions(importer);
    }

    /** SCRUM-1133: the bulk import is for the administrator only, not the manager. */
    @ParameterizedTest
    @ValueSource(strings = {"ROLE_MANAGER", "ROLE_OPERATOR", "ROLE_COURIER", "ROLE_CUSTOMER"})
    void onlyTheAdminImports(String role) throws Exception {
        mvc.perform(multipart("/api/users/import").file(csv(CSV)).with(as(2, role)))
                .andExpect(status().isForbidden());
        verifyNoInteractions(importer);
    }

    @Test
    void importWithoutTokenIs401() throws Exception {
        mvc.perform(multipart("/api/users/import").file(csv(CSV))).andExpect(status().isUnauthorized());
        verifyNoInteractions(importer);
    }

    private static RequestPostProcessor as(long userId, String authority) {
        return jwt().jwt(j -> j.subject(String.valueOf(userId))).authorities(new SimpleGrantedAuthority(authority));
    }

    private static String account(String role) {
        return account("Rita Nunes", "rita@ua.test", role);
    }

    private static String account(String name, String email, String role) {
        return """
                {"name":"%s","email":"%s","password":"a-password","roles":["%s"]}"""
                .formatted(name, email, role);
    }
}
