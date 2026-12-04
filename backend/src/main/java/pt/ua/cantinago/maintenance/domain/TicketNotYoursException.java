package pt.ua.cantinago.maintenance.domain;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** Only the technician the ticket is assigned to can close it. Rendered as 403. */
public class TicketNotYoursException extends ErrorResponseException {

    public TicketNotYoursException(Long ticketId) {
        super(HttpStatus.FORBIDDEN, ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN,
                "Ticket " + ticketId + " is not assigned to you"), null);
    }
}
