
package com.agrilink.agriculturalmanagementservice.consumer;

import com.agrilink.agriculturalmanagementservice.config.RabbitMQConfig;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Service;

@Service
public class CertificationConsumer {

    @RabbitListener(queues = RabbitMQConfig.CERTIFICATION_QUEUE)
    public void recevoirNotification(String message) {
        System.out.println("===========================");
        System.out.println(" NOUVELLE CERTIFICATION ");
        System.out.println("===========================");
        System.out.println("Notification reçue de MS6 :");
        System.out.println(message);
        System.out.println("===========================");
    }
}
