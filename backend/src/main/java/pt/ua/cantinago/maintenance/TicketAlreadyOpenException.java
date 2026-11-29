package pt.ua.cantinago.maintenance;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

public class TicketAlreadyOpenException extends ErrorResponseException {

    public TicketAlreadyOpenException(String code) {
        super(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "E-bike " + code + " already has an open ticket"), null);
    }
}
