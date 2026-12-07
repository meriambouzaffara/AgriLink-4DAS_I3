package com.agrilink.usermanagementservice.dto.request;

import com.agrilink.usermanagementservice.enumeration.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Donnees d'inscription publique d'un utilisateur AgriLink")
public record PublicRegisterRequest(

        @Schema(description = "Nom d'utilisateur unique dans Keycloak", example = "yosr_agri")
        @NotBlank(message = "Username is required")
        @Size(max = 100)
        String username,

        @Schema(description = "Adresse email de l'utilisateur", example = "yosr@agrilink.tn")
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be valid")
        @Size(max = 150)
        String email,

        @Schema(description = "Mot de passe du compte (8 caracteres minimum)", example = "Password123!")
        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 100, message = "Password must be between 8 and 100 characters")
        String password,

        @Schema(description = "Prenom", example = "Yosr")
        @NotBlank(message = "First name is required")
        @Size(max = 100)
        String firstName,

        @Schema(description = "Nom", example = "Ben Ammar")
        @NotBlank(message = "Last name is required")
        @Size(max = 100)
        String lastName,

        @Schema(description = "Numero de telephone", example = "22123456")
        @Size(max = 20)
        String phone,

        @Schema(description = "Adresse", example = "Nabeul")
        @Size(max = 255)
        String address,

        @Schema(
                description = "Role choisi a l'inscription (CLIENT, AGRICULTEUR ou TRANSPORTEUR uniquement)",
                example = "AGRICULTEUR",
                allowableValues = {"CLIENT", "AGRICULTEUR", "TRANSPORTEUR"}
        )
        @NotNull(message = "User role is required")
        UserRole userRole
) {
    @Override
    public String toString() {
        return "PublicRegisterRequest[username=" + username
                + ", userRole=" + userRole + "]";
    }
}
