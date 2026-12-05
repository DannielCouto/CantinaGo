package pt.ua.cantinago.orders;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;
import pt.ua.cantinago.orders.domain.PayoutPeriod;

/** US9.3: the payouts of a period are generated once. Rendered as 409. */
public class PeriodAlreadyPaidException extends ErrorResponseException {

    public PeriodAlreadyPaidException(PayoutPeriod period) {
        super(HttpStatus.CONFLICT, ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
                "The payouts for " + period.start() + " – " + period.end() + " were already generated"), null);
    }
}
