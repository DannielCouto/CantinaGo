package pt.ua.cantinago.accounts;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** A refresh asked after the maximum session age: the user must log in again. Rendered as a 401 problem. */
public class SessionTooOldException extends ErrorResponseException {

    public SessionTooOldException() {
        super(HttpStatus.UNAUTHORIZED,
                ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, "Session too old, log in again"), null);
    }
}
