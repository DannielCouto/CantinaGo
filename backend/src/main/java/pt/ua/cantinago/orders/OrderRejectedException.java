package pt.ua.cantinago.orders;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** The order breaks a business rule (BR10, BR15, BR16, sold out...). Rendered as 422. */
public class OrderRejectedException extends ErrorResponseException {

    public OrderRejectedException(String detail) {
        super(HttpStatus.UNPROCESSABLE_CONTENT, ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, detail),
                null);
    }

    @Override
    public String getMessage() {
        return getBody().getDetail();
    }
}
