package pt.ua.cantinago.accounts;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** Rendered as a 404 problem. */
public class CourierApplicationNotFoundException extends ErrorResponseException {

    public CourierApplicationNotFoundException(long id) {
        super(HttpStatus.NOT_FOUND, ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Courier application " + id + " not found"), null);
    }
}
