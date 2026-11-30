package pt.ua.cantinago.fleet;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** US7.7: station names and e-bike codes are unique. Rendered as 409. */
public class AlreadyRegisteredException extends ErrorResponseException {

    public AlreadyRegisteredException(String what) {
        super(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, what + " is already registered"),
                null);
    }
}
