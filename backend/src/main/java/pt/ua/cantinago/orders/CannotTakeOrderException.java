package pt.ua.cantinago.orders;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** BR8/BR17: the courier cannot take this order now. Rendered as 409. */
public class CannotTakeOrderException extends ErrorResponseException {

    public CannotTakeOrderException(String detail) {
        super(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail), null);
    }
}
