package pt.ua.cantinago.fleet.domain;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** The e-bike's state or battery does not allow the operation (BR1, lifecycle 3.3). Rendered as 409. */
public class EBikeNotAvailableException extends ErrorResponseException {

    public EBikeNotAvailableException(String code, String reason) {
        super(HttpStatus.CONFLICT,
                ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "E-bike " + code + " " + reason), null);
    }
}
