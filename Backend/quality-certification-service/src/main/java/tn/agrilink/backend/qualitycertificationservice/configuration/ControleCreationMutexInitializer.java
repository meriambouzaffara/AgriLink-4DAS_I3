package tn.agrilink.backend.qualitycertificationservice.configuration;

import lombok.AllArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tn.agrilink.backend.qualitycertificationservice.entity.ControleCreationMutex;
import tn.agrilink.backend.qualitycertificationservice.repository.ControleCreationMutexRepository;

@Component
@AllArgsConstructor
public class ControleCreationMutexInitializer implements ApplicationRunner {
    private final ControleCreationMutexRepository repository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!repository.existsById(1L)) {
            repository.save(new ControleCreationMutex(1L));
        }
    }
}
