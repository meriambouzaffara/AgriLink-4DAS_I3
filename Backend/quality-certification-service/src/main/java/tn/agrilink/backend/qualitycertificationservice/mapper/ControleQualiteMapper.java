package tn.agrilink.backend.qualitycertificationservice.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import tn.agrilink.backend.qualitycertificationservice.dto.ControleQualiteDTO;
import tn.agrilink.backend.qualitycertificationservice.entity.ControleQualite;

@Mapper(componentModel = "spring")
public interface ControleQualiteMapper {

    // Les noms sont fournis par MS1 après la conversion de l’entité.
    @Mapping(target = "responsableFirstName", ignore = true)
    @Mapping(target = "responsableLastName", ignore = true)
    ControleQualiteDTO toDTO(ControleQualite controle);

    @Mapping(target = "rapports", ignore = true)
    ControleQualite toEntity(ControleQualiteDTO dto);
}
