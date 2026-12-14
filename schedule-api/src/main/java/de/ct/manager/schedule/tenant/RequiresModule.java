package de.ct.manager.schedule.tenant;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The endpoint belongs to a module: in a club without it everybody gets {@code 404}, before any right is checked
 * ({@link ModuleInterceptor}). With several modules one of them is enough. On a method it applies in addition to the one
 * of the controller, so an endpoint that connects two modules needs both.
 */
@Documented
@Target({ ElementType.TYPE, ElementType.METHOD })
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresModule {

    ClubModule[] value();
}
