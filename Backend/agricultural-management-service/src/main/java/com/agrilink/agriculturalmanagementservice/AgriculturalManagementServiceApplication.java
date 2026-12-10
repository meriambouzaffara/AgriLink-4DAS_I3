package com.agrilink.agriculturalmanagementservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
public class AgriculturalManagementServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(AgriculturalManagementServiceApplication.class, args);
    }

}
