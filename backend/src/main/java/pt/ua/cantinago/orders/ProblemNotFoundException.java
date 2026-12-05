package pt.ua.cantinago.orders;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

public class ProblemNotFoundException extends ErrorResponseException {

    public ProblemNotFoundException(long id) {
        super(HttpStatus.NOT_FOUND, ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND,
                "Problem report " + id + " not found"), null);
    }
}
