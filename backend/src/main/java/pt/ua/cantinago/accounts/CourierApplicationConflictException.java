package pt.ua.cantinago.accounts;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** The courier application cannot be created or decided in its current state. Rendered as a 409 problem. */
public class CourierApplicationConflictException extends ErrorResponseException {

    public CourierApplicationConflictException(String detail) {
        super(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail), null);
    }
}
