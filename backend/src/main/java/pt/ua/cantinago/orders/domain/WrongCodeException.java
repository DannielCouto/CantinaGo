package pt.ua.cantinago.orders.domain;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** A pickup QR (US4.3) or delivery code (US3.7) that does not match the order. Rendered as 422. */
public class WrongCodeException extends ErrorResponseException {

    public WrongCodeException(String detail) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, detail),
                null);
    }
}
