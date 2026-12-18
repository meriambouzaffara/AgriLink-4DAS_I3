package tn.agrilink.qualitycertificationservice;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import tn.agrilink.backend.qualitycertificationservice.QualityCertificationServiceApplication;

@SpringBootTest(
        classes = QualityCertificationServiceApplication.class,
        properties = {
                "spring.datasource.url=jdbc:h2:mem:ms6test;DB_CLOSE_DELAY=-1",
                "spring.rabbitmq.listener.simple.auto-startup=false",
                "eureka.client.enabled=false",
                "spring.cloud.discovery.enabled=false"
        }
)
class QualityCertificationServiceApplicationTests {

    @Test
    void contextLoads() {
    }

}
