package com.agrilink.agriculturalmanagementservice.repository;

import com.agrilink.agriculturalmanagementservice.entity.ReceptionRecolteEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ReceptionRecolteEventRepository extends JpaRepository<ReceptionRecolteEvent, UUID> {
}
