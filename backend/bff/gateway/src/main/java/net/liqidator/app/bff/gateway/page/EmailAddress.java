package net.liqidator.app.bff.gateway.page;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * An address as the contract and the core accept it. Deliberately looser than Jakarta's
 * {@code @Email}, which would reject addresses the core takes.
 */
@Documented
@Constraint(validatedBy = {})
@ReportAsSingleViolation
@Size(max = 254)
@Pattern(regexp = "[^@\\s]+@[^@\\s]+")
@Target({ ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT })
@Retention(RetentionPolicy.RUNTIME)
public @interface EmailAddress {

	String message() default "must be an email address";

	Class<?>[] groups() default {};

	Class<? extends Payload>[] payload() default {};

}
