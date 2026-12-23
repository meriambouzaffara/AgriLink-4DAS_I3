package tn.agrilink.backend.qualitycertificationservice.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ResponsableRemoteDTO(Long id, String firstName, String lastName) {
}
