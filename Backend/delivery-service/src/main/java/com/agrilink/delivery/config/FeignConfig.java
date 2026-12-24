package com.agrilink.delivery.config;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

/**
 * Active OpenFeign pour les appels synchrones MS4 -> MS1 (validation des transporteurs).
 * Isolé de la classe principale afin de ne pas perturber les slices {@code @WebMvcTest}.
 */
@Configuration
@EnableFeignClients(basePackages = "com.agrilink.delivery.client")
public class FeignConfig {
}
