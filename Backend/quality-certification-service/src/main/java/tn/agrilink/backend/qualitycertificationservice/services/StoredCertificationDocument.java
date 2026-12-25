package tn.agrilink.backend.qualitycertificationservice.services;

public record StoredCertificationDocument(
        String storageKey,
        String originalName,
        String contentType,
        long size
) {}
