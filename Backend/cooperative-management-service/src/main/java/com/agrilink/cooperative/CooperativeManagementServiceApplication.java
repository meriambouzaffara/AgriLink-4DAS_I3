package com.agrilink.cooperative;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableDiscoveryClient
@EnableFeignClients
public class CooperativeManagementServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CooperativeManagementServiceApplication.class, args);
    }
}
