package tn.agrilink.backend.qualitycertificationservice.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class UserRemoteDTO {

    private Long id;
    private String keycloakId;
    private String firstName;
    private String lastName;
    private String phone;
    private String address;
    private String userRole;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
