package pt.ua.cantinago.rentals;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

public class ReservationNotFoundException extends ErrorResponseException {

    public ReservationNotFoundException(long id) {
        super(HttpStatus.NOT_FOUND,
                ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Reservation " + id + " not found"), null);
    }
}
