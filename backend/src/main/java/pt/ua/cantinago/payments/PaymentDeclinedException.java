package pt.ua.cantinago.payments;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** The gateway refused a charge that the operation needs (e.g. the BR4 deposit). Rendered as 402. */
public class PaymentDeclinedException extends ErrorResponseException {

    public PaymentDeclinedException(String reason) {
        super(HttpStatus.PAYMENT_REQUIRED,
                ProblemDetail.forStatusAndDetail(HttpStatus.PAYMENT_REQUIRED, "Payment declined: " + reason), null);
    }
}
