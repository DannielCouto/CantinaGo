package pt.ua.cantinago.accounts;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** SCRUM-1133: the accounts file has errors, so no account was created (400, with the lines). */
public class AccountImportException extends ErrorResponseException {

    private final transient List<ImportError> errors;

    public AccountImportException(List<ImportError> errors) {
        super(HttpStatus.BAD_REQUEST, problem(errors), null);
        this.errors = List.copyOf(errors);
    }

    public List<ImportError> errors() {
        return errors;
    }

    private static ProblemDetail problem(List<ImportError> errors) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "The accounts file has " + errors.size() + " error(s); no account was created");
        problem.setTitle("Invalid accounts file");
        problem.setProperty("errors", errors);
        return problem;
    }
}
