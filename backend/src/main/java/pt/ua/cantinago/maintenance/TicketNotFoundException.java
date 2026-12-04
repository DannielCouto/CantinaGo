package pt.ua.cantinago.maintenance;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

public class TicketNotFoundException extends ErrorResponseException {

    public TicketNotFoundException(long id) {
        super(HttpStatus.NOT_FOUND, ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Ticket " + id + " not found"), null);
    }
}
