package tn.agrilink.backend.qualitycertificationservice.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "controle_creation_mutex")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class ControleCreationMutex {
    @Id
    private Long id;
}
