package tn.agrilink.backend.qualitycertificationservice.mapper;

import javax.annotation.processing.Generated;
import org.springframework.stereotype.Component;
import tn.agrilink.backend.qualitycertificationservice.dto.CertificationDTO;
import tn.agrilink.backend.qualitycertificationservice.entity.Certification;

@Generated(
    value = "org.mapstruct.ap.MappingProcessor",
    date = "2026-12-26T03:00:46+0100",
    comments = "version: 1.6.3, compiler: javac, environment: Java 23.0.2 (Oracle Corporation)"
)
@Component
public class CertificationMapperImpl implements CertificationMapper {

    @Override
    public CertificationDTO toDTO(Certification certification) {
        if ( certification == null ) {
            return null;
        }

        CertificationDTO certificationDTO = new CertificationDTO();

        certificationDTO.setIdCertification( certification.getIdCertification() );
        certificationDTO.setNomCertification( certification.getNomCertification() );
        certificationDTO.setNumeroCertification( certification.getNumeroCertification() );
        certificationDTO.setDateDelivrance( certification.getDateDelivrance() );
        certificationDTO.setDateExpiration( certification.getDateExpiration() );
        certificationDTO.setStatut( certification.getStatut() );
        certificationDTO.setDocumentCertificat( certification.getDocumentCertificat() );
        certificationDTO.setDocumentNomOriginal( certification.getDocumentNomOriginal() );
        certificationDTO.setDocumentTypeMime( certification.getDocumentTypeMime() );
        certificationDTO.setDocumentTailleOctets( certification.getDocumentTailleOctets() );
        certificationDTO.setRecolteId( certification.getRecolteId() );
        certificationDTO.setIdResponsable( certification.getIdResponsable() );

        certificationDTO.setDocumentTeleverse( certification.getDocumentCleStockage() != null );

        return certificationDTO;
    }

    @Override
    public Certification toEntity(CertificationDTO dto) {
        if ( dto == null ) {
            return null;
        }

        Certification certification = new Certification();

        certification.setIdCertification( dto.getIdCertification() );
        certification.setNomCertification( dto.getNomCertification() );
        certification.setNumeroCertification( dto.getNumeroCertification() );
        certification.setDateDelivrance( dto.getDateDelivrance() );
        certification.setDateExpiration( dto.getDateExpiration() );
        certification.setStatut( dto.getStatut() );
        certification.setDocumentCertificat( dto.getDocumentCertificat() );
        certification.setDocumentNomOriginal( dto.getDocumentNomOriginal() );
        certification.setDocumentTypeMime( dto.getDocumentTypeMime() );
        certification.setDocumentTailleOctets( dto.getDocumentTailleOctets() );
        certification.setRecolteId( dto.getRecolteId() );
        certification.setIdResponsable( dto.getIdResponsable() );

        return certification;
    }
}
