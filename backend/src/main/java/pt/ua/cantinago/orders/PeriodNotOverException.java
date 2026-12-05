package pt.ua.cantinago.orders;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;
import pt.ua.cantinago.orders.domain.PayoutPeriod;

/** US9.3: a period still running cannot be paid. Rendered as 400. */
public class PeriodNotOverException extends ErrorResponseException {

    public PeriodNotOverException(PayoutPeriod period) {
        super(HttpStatus.BAD_REQUEST, ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "The period " + period.start() + " – " + period.end() + " is not over yet"), null);
    }
}
