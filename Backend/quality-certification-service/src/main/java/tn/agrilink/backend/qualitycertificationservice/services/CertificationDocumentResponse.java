package tn.agrilink.backend.qualitycertificationservice.services;

import org.springframework.core.io.Resource;

public record CertificationDocumentResponse(
        Resource resource,
        String originalName,
        String contentType,
        long size,
        boolean download
) {}
