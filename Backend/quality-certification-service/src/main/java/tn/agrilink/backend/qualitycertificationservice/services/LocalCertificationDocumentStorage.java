package tn.agrilink.backend.qualitycertificationservice.services;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;
import tn.agrilink.backend.qualitycertificationservice.exception.BusinessException;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.UUID;

@Component
public class LocalCertificationDocumentStorage implements CertificationDocumentStorage {
    private final Path root;
    private final long maxFileSize;

    public LocalCertificationDocumentStorage(
            @Value("${app.certification.storage.upload-dir:${user.home}/agrilink/ms6/certifications}") String uploadDir,
            @Value("${app.certification.storage.max-file-size:10MB}") DataSize maxFileSize) {
        this.root = Path.of(uploadDir).toAbsolutePath().normalize();
        this.maxFileSize = maxFileSize.toBytes();
    }

    @Override
    public StoredCertificationDocument store(MultipartFile file) throws IOException {
        validate(file);
        String originalName = safeOriginalName(file.getOriginalFilename());
        String extension = extension(originalName);
        String contentType = acceptedContentType(extension);
        String key = UUID.randomUUID() + extension;
        Files.createDirectories(root);
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root)) throw new BusinessException("Chemin de stockage du document invalide.");

        boolean created = false;
        try (InputStream input = file.getInputStream();
             OutputStream output = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
            created = true;
            input.transferTo(output);
        } catch (IOException ex) {
            if (created) Files.deleteIfExists(target);
            throw ex;
        }
        return new StoredCertificationDocument(key, originalName, contentType, file.getSize());
    }

    private void validate(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BusinessException("Le document officiel est obligatoire et ne peut pas être vide.");
        }
        if (file.getSize() > maxFileSize) {
            throw new BusinessException("Le document dépasse la taille maximale autorisée de " + DataSize.ofBytes(maxFileSize).toMegabytes() + " Mo.");
        }
        String originalName = safeOriginalName(file.getOriginalFilename());
        String extension = extension(originalName);
        String expectedType = acceptedContentType(extension);
        String declaredType = file.getContentType();
        if (declaredType == null || !expectedType.equalsIgnoreCase(declaredType.trim())) {
            throw new BusinessException("Le type MIME ne correspond pas au format autorisé du document.");
        }

        byte[] signature = new byte[8];
        int read;
        try (InputStream input = file.getInputStream()) {
            read = input.read(signature);
        }
        boolean valid = switch (expectedType) {
            case "application/pdf" -> read >= 5 && signature[0] == '%' && signature[1] == 'P'
                    && signature[2] == 'D' && signature[3] == 'F' && signature[4] == '-';
            case "image/jpeg" -> read >= 3 && (signature[0] & 0xff) == 0xff
                    && (signature[1] & 0xff) == 0xd8 && (signature[2] & 0xff) == 0xff;
            case "image/png" -> read >= 8 && (signature[0] & 0xff) == 0x89 && signature[1] == 'P'
                    && signature[2] == 'N' && signature[3] == 'G' && (signature[4] & 0xff) == 0x0d
                    && (signature[5] & 0xff) == 0x0a && (signature[6] & 0xff) == 0x1a
                    && (signature[7] & 0xff) == 0x0a;
            default -> false;
        };
        if (!valid) throw new BusinessException("Le contenu du fichier ne correspond pas à son extension PDF, JPEG ou PNG.");
    }

    private String acceptedContentType(String extension) {
        return switch (extension) {
            case ".pdf" -> "application/pdf";
            case ".jpg", ".jpeg" -> "image/jpeg";
            case ".png" -> "image/png";
            default -> throw new BusinessException("Format de document interdit. Formats acceptés : PDF, JPG, JPEG et PNG.");
        };
    }

    private String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String extension = dot < 0 ? "" : fileName.substring(dot).toLowerCase(Locale.ROOT);
        acceptedContentType(extension);
        return extension;
    }

    private String safeOriginalName(String suppliedName) {
        if (suppliedName == null || suppliedName.isBlank()) throw new BusinessException("Le nom du document est obligatoire.");
        String normalized = suppliedName.replace('\\', '/');
        String name = normalized.substring(normalized.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "_");
        if (name.isBlank() || name.length() > 255) throw new BusinessException("Le nom du document est invalide.");
        return name;
    }

    @Override
    public Path resolve(String storageKey) {
        if (storageKey == null || !storageKey.matches("[0-9a-fA-F-]{36}\\.(pdf|jpg|jpeg|png)")) {
            throw new BusinessException("Clé de document invalide.");
        }
        Path path = root.resolve(storageKey).normalize();
        if (!path.startsWith(root)) throw new BusinessException("Chemin de document invalide.");
        return path;
    }

    @Override
    public void delete(String storageKey) throws IOException {
        if (storageKey != null) Files.deleteIfExists(resolve(storageKey));
    }
}
