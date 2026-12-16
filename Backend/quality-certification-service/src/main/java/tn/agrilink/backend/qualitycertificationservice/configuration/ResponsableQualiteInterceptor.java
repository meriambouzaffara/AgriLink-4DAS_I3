package tn.agrilink.backend.qualitycertificationservice.configuration;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import tn.agrilink.backend.qualitycertificationservice.services.UserVerificationService;

/**
 * Intercepteur MVC centralisant la verification synchrone aupres de MS1
 * avant l'execution des endpoints metier de MS6.
 */
@Component
@RequiredArgsConstructor
public class ResponsableQualiteInterceptor implements HandlerInterceptor {

    private final UserVerificationService userVerificationService;

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler) {

        if (!(handler instanceof HandlerMethod)) {
            return true;
        }

        userVerificationService.verifyResponsableQualite();
        return true;
    }
}
