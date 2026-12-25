package tn.agrilink.backend.qualitycertificationservice.services;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Path;

public interface CertificationDocumentStorage {
    StoredCertificationDocument store(MultipartFile file) throws IOException;

    Path resolve(String storageKey);

    void delete(String storageKey) throws IOException;
}
