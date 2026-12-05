package pt.ua.cantinago.backoffice;

import java.time.YearMonth;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** US11.1/US11.3: there are no indicators for a month that has not started. Rendered as 400. */
public class FutureMonthException extends ErrorResponseException {

    public FutureMonthException(YearMonth month) {
        super(HttpStatus.BAD_REQUEST, ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "Month " + month + " is in the future"), null);
    }
}
