package pt.ua.cantinago.rentals;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** BR7: the courier already has an active reservation or rental. Rendered as 409. */
public class CourierBusyException extends ErrorResponseException {

    public CourierBusyException(String detail) {
        super(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail), null);
    }
}
