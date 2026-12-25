package tn.agrilink.backend.qualitycertificationservice.services;


import feign.FeignException;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import tn.agrilink.backend.qualitycertificationservice.dto.CertificationDTO;
import tn.agrilink.backend.qualitycertificationservice.dto.RecolteRemoteDTO;
import tn.agrilink.backend.qualitycertificationservice.entity.Certification;
import tn.agrilink.backend.qualitycertificationservice.enums.StatutCertification;
import tn.agrilink.backend.qualitycertificationservice.exception.BusinessException;
import tn.agrilink.backend.qualitycertificationservice.exception.ResourceNotFoundException;
import tn.agrilink.backend.qualitycertificationservice.exception.ServiceUnavailableException;
import tn.agrilink.backend.qualitycertificationservice.mapper.CertificationMapper;
import tn.agrilink.backend.qualitycertificationservice.openfeign.RecolteClient;
import tn.agrilink.backend.qualitycertificationservice.repository.CertificationRepository;
//import du producer
import tn.agrilink.backend.qualitycertificationservice.producer.CertificationProducer;
import java.time.LocalDate;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

@Service
@AllArgsConstructor
@Slf4j
public class CertificationService implements ICertificationService {

    private final CertificationRepository repo;
    private final CertificationMapper mapper;
    private final CertificationProducer certificationProducer;
    private final UserVerificationService userVerificationService;
    private final RecolteClient recolteClient;
    private final CertificationDocumentStorage documentStorage;


    @Override
    @Transactional
    public CertificationDTO add(CertificationDTO dto, MultipartFile document) {

        if (dto == null || dto.getNomCertification() == null || dto.getNomCertification().isBlank()
                || dto.getNumeroCertification() == null || dto.getNumeroCertification().isBlank()
                || dto.getRecolteId() == null) {
            throw new BusinessException("Le nom, le numéro et la récolte sont obligatoires.");
        }

        if (dto.getDateDelivrance() == null
                || dto.getDateExpiration() == null
                || dto.getDateExpiration().isBefore(dto.getDateDelivrance())) {

            throw new BusinessException(
                    "La date d'expiration doit être postérieure ou égale à la date de délivrance."
            );
        }

        if (dto.getStatut() == StatutCertification.ARCHIVEE) {
            throw new BusinessException(
                    "Une certification ne peut pas être créée directement avec le statut ARCHIVEE."
            );
        }

        boolean estExpiree = dto.getDateExpiration().isBefore(LocalDate.now());
        if (estExpiree && dto.getStatut() == StatutCertification.VALIDEE) {
            throw new BusinessException(
                    "Impossible de créer une certification avec le statut VALIDEE lorsque la date d'expiration est dépassée."
            );
        }
        if (!estExpiree && dto.getStatut() == StatutCertification.EXPIREE) {
            throw new BusinessException(
                    "Impossible de créer une certification avec le statut EXPIREE lorsque la date d'expiration n'est pas dépassée."
            );
        }

        if (repo.existsByNumeroCertification(dto.getNumeroCertification().trim())) {
            throw new BusinessException(
                    "Ce numéro de certification existe déjà."
            );
        }

        verifierRecolteDansMs2(dto.getRecolteId());
        Long responsableId = userVerificationService.getVerifiedResponsableId();
        StoredCertificationDocument stored = storeDocument(document);

        // 1. Création de l'entité
        Certification certification = mapper.toEntity(dto);
        certification.setIdCertification(null);
        certification.setNomCertification(dto.getNomCertification().trim());
        certification.setNumeroCertification(dto.getNumeroCertification().trim());
        // L'auteur vient du profil MS1 validé, pas d'un identifiant fourni par Angular.
        certification.setIdResponsable(responsableId);
        applyStoredDocument(certification, stored);

        // 2. Définition du statut cohérent avec la date d'expiration
        certification.setStatut(estExpiree ? StatutCertification.EXPIREE : StatutCertification.VALIDEE);

        // 3. Sauvegarde en base de données
        Certification saved;
        try {
            saved = repo.save(certification);
        } catch (RuntimeException ex) {
            deleteQuietly(stored.storageKey());
            throw ex;
        }
        scheduleDocumentCleanup(stored.storageKey(), null);

        // 4. Construction du message
        String message = "Nouvelle certification créée : "
                + saved.getNomCertification()
                + " | Numéro : "
                + saved.getNumeroCertification()
                + " | Récolte : "
                + saved.getRecolteId();

        // 5. Publication asynchrone dans RabbitMQ
        certificationProducer.envoyerNotification(message);

        // 6. Retour de la réponse REST habituelle
        return mapper.toDTO(saved);
    }


    @Override
    @Transactional
    public CertificationDTO update(Long id, CertificationDTO dto, MultipartFile document) {

        Certification existing = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Certification introuvable avec ID : " + id
                ));

        // Une certification archivée ne peut pas être modifiée
        if (existing.getStatut() == StatutCertification.ARCHIVEE) {
            throw new BusinessException(
                    "Impossible de modifier une certification archivée."
            );
        }

        // Vérifier les champs obligatoires
        if (dto == null
                || dto.getNomCertification() == null
                || dto.getNomCertification().isBlank()
                || dto.getNumeroCertification() == null
                || dto.getNumeroCertification().isBlank()
                || dto.getRecolteId() == null) {

            throw new BusinessException(
                    "Le nom, le numéro de certification et la récolte sont obligatoires."
            );
        }

        // Vérifier les dates
        if (dto.getDateDelivrance() == null
                || dto.getDateExpiration() == null
                || dto.getDateExpiration().isBefore(dto.getDateDelivrance())) {

            throw new BusinessException(
                    "Les dates de la certification sont invalides."
            );
        }

        // Vérifier l'unicité du numéro
        String numeroNormalise = dto.getNumeroCertification().trim();
        if (repo.existsByNumeroCertificationAndIdCertificationNot(numeroNormalise, id)) {

            throw new BusinessException(
                    "Ce numéro de certification est déjà utilisé."
            );
        }

        verifierRecolteDansMs2(dto.getRecolteId());

        StoredCertificationDocument stored = document == null ? null : storeDocument(document);
        String oldStorageKey = existing.getDocumentCleStockage();

        // Modifier les informations
        existing.setNomCertification(dto.getNomCertification().trim());
        existing.setNumeroCertification(numeroNormalise);
        existing.setDateDelivrance(dto.getDateDelivrance());
        existing.setDateExpiration(dto.getDateExpiration());
        existing.setRecolteId(dto.getRecolteId());
        if (stored != null) {
            applyStoredDocument(existing, stored);
        }

        // Synchroniser le statut avec la date d'expiration
        if (dto.getDateExpiration().isBefore(LocalDate.now())) {
            existing.setStatut(StatutCertification.EXPIREE);
        } else {
            existing.setStatut(StatutCertification.VALIDEE);
        }

        Certification saved;
        try {
            saved = repo.save(existing);
        } catch (RuntimeException ex) {
            if (stored != null) deleteQuietly(stored.storageKey());
            throw ex;
        }
        if (stored != null) scheduleDocumentCleanup(stored.storageKey(), oldStorageKey);

        return mapper.toDTO(saved);
    }

    /**
     * Passe automatiquement au statut EXPIREE les certifications VALIDEE dont la date d'expiration est dépassée.
     */
    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "${agrilink.certifications.expiration-cron:0 0 0 * * *}")
    @Transactional
    public int expirerCertificationsDepassees() {
        List<Certification> expirees = repo.findByStatutAndDateExpirationBefore(
                StatutCertification.VALIDEE,
                LocalDate.now()
        );
        if (expirees.isEmpty()) {
            return 0;
        }
        expirees.forEach(cert -> cert.setStatut(StatutCertification.EXPIREE));
        repo.saveAll(expirees);
        log.info("[MS6] {} certification(s) expirée(s) mise(s) à jour automatiquement.", expirees.size());
        return expirees.size();
    }



    @Override
    public CertificationDTO retrieve(Long id) {

        Certification certification = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Certification introuvable avec ID : " + id
                ));

        return mapper.toDTO(certification);
    }

    @Override
    public List<CertificationDTO> retrieveAll() {

        return repo.findAll()
                .stream()
                .map(mapper::toDTO)
                .toList();
    }


    @Override
    @Transactional
    public void archive(Long id) {

        Certification certification = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Certification introuvable avec ID : " + id
                ));

        // Vérifier si la certification est déjà archivée
        if (certification.getStatut() == StatutCertification.ARCHIVEE) {
            throw new BusinessException(
                    "Cette certification est déjà archivée."
            );
        }

        // Archivage sans suppression de la base
        certification.setStatut(StatutCertification.ARCHIVEE);

        repo.save(certification);
    }



    @Override
    @Transactional
    public CertificationDTO changerStatut(
            Long id,
            StatutCertification statut) {

        Certification certification = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Certification introuvable avec ID : " + id
                ));

        if (statut == null) {
            throw new BusinessException("Le statut est obligatoire.");
        }

        // Une certification archivée est définitive
        if (certification.getStatut() == StatutCertification.ARCHIVEE) {
            throw new BusinessException(
                    "Impossible de modifier une certification archivée."
            );
        }

        // L'archivage possède son propre endpoint
        if (statut == StatutCertification.ARCHIVEE) {
            throw new BusinessException(
                    "Utilisez l'endpoint d'archivage pour archiver une certification."
            );
        }

        if (certification.getDateExpiration() == null) {
            throw new BusinessException(
                    "La date d'expiration de la certification est obligatoire."
            );
        }

        // Vérifier si la date d'expiration est dépassée
        boolean estExpiree = certification.getDateExpiration()
                .isBefore(java.time.LocalDate.now());

        // Une certification ne peut pas expirer avant sa date
        if (statut == StatutCertification.EXPIREE && !estExpiree) {
            throw new BusinessException(
                    "Impossible d'expirer une certification dont la date d'expiration n'est pas dépassée."
            );
        }

        // Une certification déjà expirée ne peut pas être réactivée manuellement
        if (statut == StatutCertification.VALIDEE && estExpiree) {
            throw new BusinessException(
                    "Impossible de valider une certification dont la date d'expiration est dépassée."
            );
        }

        certification.setStatut(statut);

        return mapper.toDTO(repo.save(certification));
    }


    @Override
    public List<CertificationDTO> rechercherParNom(String nom) {

        return repo.findByNomCertificationContainingIgnoreCase(nom)
                .stream()
                .map(mapper::toDTO)
                .toList();
    }

    @Override
    public List<CertificationDTO> rechercherParRecolte(UUID recolteId) {

        return repo.findByRecolteId(recolteId)
                .stream()
                .map(mapper::toDTO)
                .toList();
    }

    @Override
    public List<RecolteRemoteDTO> getRecoltesPourCertification() {
        final List<RecolteRemoteDTO> recoltes;
        try {
            recoltes = recolteClient.getAllRecoltes();
        } catch (FeignException ex) {
            if (ex.status() == 404) {
                throw new ServiceUnavailableException("MS2 n'a pas pu fournir la liste des récoltes (endpoint introuvable).");
            }
            throw traduireErreurMs2(ex, "La récupération des récoltes depuis MS2 a échoué.");
        } catch (RuntimeException ex) {
            throw new ServiceUnavailableException("Le service MS2 est indisponible. Réessayez plus tard.");
        }
        if (recoltes == null) {
            throw new ServiceUnavailableException("MS2 n'a pas renvoyé de réponse exploitable pour les récoltes.");
        }
        return recoltes.stream()
                .filter(recolte -> recolte != null && recolte.getId() != null)
                .toList();
    }

    public CertificationDocumentResponse getDocument(Long id, boolean download) {
        userVerificationService.verifyResponsableQualite();
        Certification certification = repo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Certification introuvable avec ID : " + id));
        String key = certification.getDocumentCleStockage();
        if (key == null || key.isBlank()) {
            throw new ResourceNotFoundException("Aucun document téléversé n'est associé à cette certification.");
        }
        Path path = documentStorage.resolve(key);
        if (!Files.isRegularFile(path)) {
            throw new ResourceNotFoundException("Le fichier du certificat est introuvable dans le stockage.");
        }
        try {
            return new CertificationDocumentResponse(new FileSystemResource(path), certification.getDocumentNomOriginal(),
                    certification.getDocumentTypeMime(), Files.size(path), download);
        } catch (IOException ex) {
            throw new BusinessException("Impossible de lire le document du certificat.");
        }
    }

    private StoredCertificationDocument storeDocument(MultipartFile document) {
        try {
            return documentStorage.store(document);
        } catch (IOException ex) {
            throw new BusinessException("Le téléversement du document a échoué. Réessayez.");
        }
    }

    private void applyStoredDocument(Certification certification, StoredCertificationDocument stored) {
        certification.setDocumentCertificat(null);
        certification.setDocumentCleStockage(stored.storageKey());
        certification.setDocumentNomOriginal(stored.originalName());
        certification.setDocumentTypeMime(stored.contentType());
        certification.setDocumentTailleOctets(stored.size());
    }

    private void scheduleDocumentCleanup(String newKey, String oldKey) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_COMMITTED) {
                    if (oldKey != null && !oldKey.equals(newKey)) deleteQuietly(oldKey);
                } else {
                    deleteQuietly(newKey);
                }
            }
        });
    }

    private void deleteQuietly(String key) {
        try {
            documentStorage.delete(key);
        } catch (IOException ex) {
            log.warn("[MS6] Impossible de nettoyer le document de certification {}", key, ex);
        }
    }

    private void verifierRecolteDansMs2(UUID recolteId) {
        if (recolteId == null) {
            throw new BusinessException("L'identifiant de la récolte est obligatoire et doit être un UUID valide.");
        }
        final RecolteRemoteDTO recolte;
        try {
            recolte = recolteClient.getRecolteById(recolteId);
        } catch (FeignException ex) {
            throw traduireErreurMs2(ex, "La vérification de la récolte dans MS2 a échoué.");
        } catch (RuntimeException ex) {
            throw new ServiceUnavailableException("Le service MS2 est indisponible. Réessayez plus tard.");
        }
        if (recolte == null || recolte.getId() == null || !recolteId.equals(recolte.getId())) {
            throw new ResourceNotFoundException("Récolte introuvable dans MS2 avec ID : " + recolteId);
        }
    }

    private RuntimeException traduireErreurMs2(FeignException ex, String messageEchec) {
        if (ex.status() == 404) {
            return new ResourceNotFoundException("Récolte introuvable dans MS2.");
        }
        if (ex.status() >= 500 || ex.status() == -1) {
            return new ServiceUnavailableException("Le service MS2 est indisponible. Réessayez plus tard.");
        }
        return new BusinessException(messageEchec);
    }
}
