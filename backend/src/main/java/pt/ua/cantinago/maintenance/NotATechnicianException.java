package pt.ua.cantinago.maintenance;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

public class NotATechnicianException extends ErrorResponseException {

    public NotATechnicianException(long userId) {
        super(HttpStatus.BAD_REQUEST, ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "User " + userId + " is not a technician"), null);
    }
}
