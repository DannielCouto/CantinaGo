package pt.ua.cantinago.accounts;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponseException;

/** US1.3: the usage rules require the safety training before approval. Rendered as a 422 problem. */
public class SafetyTrainingRequiredException extends ErrorResponseException {

    public SafetyTrainingRequiredException() {
        super(HttpStatus.UNPROCESSABLE_CONTENT, ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, "Safety training must be completed before approval"), null);
    }
}
