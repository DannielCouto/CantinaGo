package pt.ua.cantinago.catalog;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

public class NotStaffOfVendorException extends ErrorResponseException {

    public NotStaffOfVendorException(long vendorId) {
        super(HttpStatus.FORBIDDEN, ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, "You are not staff of point of sale " + vendorId), null);
    }
}
