package com.agrilink.cooperative.openfeign;

import feign.Retryer;
import org.springframework.context.annotation.Bean;

public class FeignRetryConfig {

    @Bean
    Retryer feignRetryer() {
        return new Retryer.Default(200, 1000, 2);
    }
}
