package tn.agrilink.backend.qualitycertificationservice.configuration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.amqp.core.Queue;

@Configuration
public class RabbitMQConfig {

    public static final String CERTIFICATION_QUEUE = "certificationQueue";

    @Bean
    public Queue certificationQueue() {
        return new Queue(CERTIFICATION_QUEUE, true);
    }
}