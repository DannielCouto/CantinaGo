package pt.ua.cantinago.accounts;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** BR11: the student number is not 5 or 6 digits. Rendered as a 400 problem. */
public class InvalidStudentNumberException extends ErrorResponseException {

    public InvalidStudentNumberException() {
        super(HttpStatus.BAD_REQUEST, ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Student number must have 5 or 6 digits"), null);
    }
}
