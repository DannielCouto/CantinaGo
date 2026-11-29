package pt.ua.cantinago.rentals;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

public class RentalNotFoundException extends ErrorResponseException {

    public RentalNotFoundException(long id) {
        super(HttpStatus.NOT_FOUND,
                ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Active rental " + id + " not found"), null);
    }
}
