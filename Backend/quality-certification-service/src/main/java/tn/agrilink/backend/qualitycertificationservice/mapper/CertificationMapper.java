package tn.agrilink.backend.qualitycertificationservice.mapper;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import tn.agrilink.backend.qualitycertificationservice.dto.CertificationDTO;
import tn.agrilink.backend.qualitycertificationservice.entity.Certification;

@Mapper(componentModel = "spring")
public interface CertificationMapper {

    @Mapping(target = "documentTeleverse", expression = "java(certification.getDocumentCleStockage() != null)")
    CertificationDTO toDTO(Certification certification);

    @Mapping(target = "rapports", ignore = true)
    @Mapping(target = "documentCleStockage", ignore = true)
    Certification toEntity(CertificationDTO dto);
}
