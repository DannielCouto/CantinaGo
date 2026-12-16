package pt.ua.cantinago;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * SCRUM-1260: the roles that may call an endpoint whose access is enforced outside the controller
 * (the URL rules in {@code SecurityConfig}), so that the API documentation can show them. Documentation
 * only: it grants and denies nothing. Endpoints guarded by {@code @PreAuthorize} need it not; their roles
 * are read from that. {@code ApiDocsIT} checks both against the real access rules.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface ApiRoles {

    /** Role names without the {@code ROLE_} prefix, e.g. {@code ADMIN}. */
    String[] value();
}
