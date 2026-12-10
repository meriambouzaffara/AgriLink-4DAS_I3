package tn.agrilink.backend.qualitycertificationservice.mapper;

import javax.annotation.processing.Generated;
import org.springframework.stereotype.Component;
import tn.agrilink.backend.qualitycertificationservice.dto.ControleQualiteDTO;
import tn.agrilink.backend.qualitycertificationservice.entity.ControleQualite;

@Generated(
    value = "org.mapstruct.ap.MappingProcessor",
    date = "2026-12-10T14:56:26+0100",
    comments = "version: 1.6.3, compiler: javac, environment: Java 24.0.2 (Oracle Corporation)"
)
@Component
public class ControleQualiteMapperImpl implements ControleQualiteMapper {

    @Override
    public ControleQualiteDTO toDTO(ControleQualite controle) {
        if ( controle == null ) {
            return null;
        }

        ControleQualiteDTO controleQualiteDTO = new ControleQualiteDTO();

        controleQualiteDTO.setIdControle( controle.getIdControle() );
        controleQualiteDTO.setDateControle( controle.getDateControle() );
        controleQualiteDTO.setTypeControle( controle.getTypeControle() );
        controleQualiteDTO.setDecision( controle.getDecision() );
        controleQualiteDTO.setObservations( controle.getObservations() );
        controleQualiteDTO.setStatut( controle.getStatut() );
        controleQualiteDTO.setRecolteId( controle.getRecolteId() );
        controleQualiteDTO.setIdResponsable( controle.getIdResponsable() );

        return controleQualiteDTO;
    }

    @Override
    public ControleQualite toEntity(ControleQualiteDTO dto) {
        if ( dto == null ) {
            return null;
        }

        ControleQualite controleQualite = new ControleQualite();

        controleQualite.setIdControle( dto.getIdControle() );
        controleQualite.setDateControle( dto.getDateControle() );
        controleQualite.setTypeControle( dto.getTypeControle() );
        controleQualite.setDecision( dto.getDecision() );
        controleQualite.setObservations( dto.getObservations() );
        controleQualite.setStatut( dto.getStatut() );
        controleQualite.setRecolteId( dto.getRecolteId() );
        controleQualite.setIdResponsable( dto.getIdResponsable() );

        return controleQualite;
    }
}
