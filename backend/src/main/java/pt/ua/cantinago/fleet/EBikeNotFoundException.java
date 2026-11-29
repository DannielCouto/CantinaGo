package pt.ua.cantinago.fleet;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

public class EBikeNotFoundException extends ErrorResponseException {

    public EBikeNotFoundException(String code) {
        super(HttpStatus.NOT_FOUND,
                ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "E-bike " + code + " not found"), null);
    }
}
