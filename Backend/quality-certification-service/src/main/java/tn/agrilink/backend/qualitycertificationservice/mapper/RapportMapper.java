package tn.agrilink.backend.qualitycertificationservice.mapper;


import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import tn.agrilink.backend.qualitycertificationservice.dto.RapportDTO;
import tn.agrilink.backend.qualitycertificationservice.entity.Rapport;

@Mapper(componentModel = "spring")
public interface RapportMapper {

    RapportDTO toDTO(Rapport rapport);

    @Mapping(target = "controles", ignore = true)
    @Mapping(target = "certifications", ignore = true)
    Rapport toEntity(RapportDTO dto);
}
