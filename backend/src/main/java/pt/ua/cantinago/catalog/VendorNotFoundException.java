package pt.ua.cantinago.catalog;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

public class VendorNotFoundException extends ErrorResponseException {

    public VendorNotFoundException(long id) {
        super(HttpStatus.NOT_FOUND, ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Point of sale " + id + " not found"), null);
    }
}
