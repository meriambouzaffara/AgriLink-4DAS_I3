package tn.agrilink.backend.qualitycertificationservice.producer;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import tn.agrilink.backend.qualitycertificationservice.configuration.RabbitMQConfig;

@Service
public class CertificationProducer {

    private final RabbitTemplate rabbitTemplate;

    public CertificationProducer(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void envoyerNotification(String message) {
        rabbitTemplate.convertAndSend(
                RabbitMQConfig.CERTIFICATION_QUEUE,
                message
        );

        System.out.println("Notification envoyée à RabbitMQ : " + message);
    }
}