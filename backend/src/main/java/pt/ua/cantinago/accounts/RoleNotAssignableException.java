package pt.ua.cantinago.accounts;

import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;
import pt.ua.cantinago.accounts.domain.Role;

/** SCRUM-1133: the creator's role does not allow giving these roles (403). */
public class RoleNotAssignableException extends ErrorResponseException {

    public RoleNotAssignableException(Set<Role> refused) {
        super(HttpStatus.FORBIDDEN, ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN,
                "Your role cannot give the roles " + refused.stream().map(Enum::name).sorted()
                        .collect(Collectors.joining(", "))), null);
    }
}
