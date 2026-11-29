package pt.ua.cantinago.fleet;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** BR3: the station has no free dock. Rendered as 409 so the courier picks another station. */
public class StationFullException extends ErrorResponseException {

    public StationFullException(String station) {
        super(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "Station " + station + " has no free dock; return the e-bike at another station"), null);
    }
}
