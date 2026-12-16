package de.ct.manager.schedule.tenant;

import java.util.Arrays;
import java.util.Set;

import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Closes the endpoints of the modules the club does not use, see {@link RequiresModule}. */
@Component
public class ModuleInterceptor implements HandlerInterceptor, WebMvcConfigurer {

    private final ModuleAccess modules;

    public ModuleInterceptor(ModuleAccess modules) {
        this.modules = modules;
    }

    @Override
    public void addInterceptors(@NonNull InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }

    @Override
    public boolean preHandle(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response, @NonNull Object handler) {
        // the end of a live channel comes by again, by then without the club; it was checked when the channel was opened
        if (request.getDispatcherType() != DispatcherType.ASYNC && handler instanceof HandlerMethod method) {
            RequiresModule ofController = AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(), RequiresModule.class);
            RequiresModule ofMethod = method.getMethodAnnotation(RequiresModule.class);
            if (ofController != null || ofMethod != null) {
                Set<ClubModule> active = modules.active();
                if (!fulfilled(ofController, active) || !fulfilled(ofMethod, active)) {
                    throw new ResponseStatusException(HttpStatus.NOT_FOUND, "The club does not use this module");
                }
            }
        }
        return true;
    }

    private static boolean fulfilled(RequiresModule required, Set<ClubModule> active) {
        return required == null || Arrays.stream(required.value()).anyMatch(active::contains);
    }
}
