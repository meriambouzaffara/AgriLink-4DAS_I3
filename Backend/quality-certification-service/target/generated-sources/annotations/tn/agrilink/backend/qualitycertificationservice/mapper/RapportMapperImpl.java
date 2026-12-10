package tn.agrilink.backend.qualitycertificationservice.mapper;

import javax.annotation.processing.Generated;
import org.springframework.stereotype.Component;
import tn.agrilink.backend.qualitycertificationservice.dto.RapportDTO;
import tn.agrilink.backend.qualitycertificationservice.entity.Rapport;

@Generated(
    value = "org.mapstruct.ap.MappingProcessor",
    date = "2026-12-10T14:56:26+0100",
    comments = "version: 1.6.3, compiler: javac, environment: Java 24.0.2 (Oracle Corporation)"
)
@Component
public class RapportMapperImpl implements RapportMapper {

    @Override
    public RapportDTO toDTO(Rapport rapport) {
        if ( rapport == null ) {
            return null;
        }

        RapportDTO rapportDTO = new RapportDTO();

        rapportDTO.setIdRapport( rapport.getIdRapport() );
        rapportDTO.setTypeRapport( rapport.getTypeRapport() );
        rapportDTO.setDateGeneration( rapport.getDateGeneration() );
        rapportDTO.setUrlRapport( rapport.getUrlRapport() );
        rapportDTO.setIdResponsable( rapport.getIdResponsable() );

        return rapportDTO;
    }

    @Override
    public Rapport toEntity(RapportDTO dto) {
        if ( dto == null ) {
            return null;
        }

        Rapport rapport = new Rapport();

        rapport.setIdRapport( dto.getIdRapport() );
        rapport.setTypeRapport( dto.getTypeRapport() );
        rapport.setDateGeneration( dto.getDateGeneration() );
        rapport.setUrlRapport( dto.getUrlRapport() );
        rapport.setIdResponsable( dto.getIdResponsable() );

        return rapport;
    }
}
