package tn.agrilink.backend.qualitycertificationservice.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import tn.agrilink.backend.qualitycertificationservice.entity.ControleCreationMutex;

public interface ControleCreationMutexRepository extends JpaRepository<ControleCreationMutex, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select mutex from ControleCreationMutex mutex where mutex.id = 1")
    ControleCreationMutex verrouillerCreation();
}
