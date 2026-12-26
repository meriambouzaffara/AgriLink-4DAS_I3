package tn.agrilink.backend.qualitycertificationservice.configuration;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final ResponsableQualiteInterceptor responsableQualiteInterceptor;

    public WebMvcConfig(@Lazy ResponsableQualiteInterceptor responsableQualiteInterceptor) {
        this.responsableQualiteInterceptor = responsableQualiteInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(responsableQualiteInterceptor)
                .addPathPatterns("/api/qualite-agricole/**")
                .excludePathPatterns("/api/qualite-agricole/public/**");
    }
}
