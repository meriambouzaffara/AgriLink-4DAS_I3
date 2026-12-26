package com.agrilink.usermanagementservice.controller;

import com.agrilink.usermanagementservice.dto.response.UserSummaryResponse;
import com.agrilink.usermanagementservice.service.UserService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ms1/users")
@Tag(name = "Internal User Management", description = "Communication interne entre microservices AgriLink")
public class InternalUserController {

    private final UserService service;

    public InternalUserController(UserService service) {
        this.service = service;
    }

    /**
     * Endpoint reserve aux microservices internes qui ont le role ADMIN.
     * Permet de recuperer le resume d'un profil utilisateur a partir de son keycloakId.
     * NE PAS exposer aux utilisateurs finaux.
     */
    @Operation(
            summary = "Recuperer un profil par keycloakId (usage interne)",
            description = "Reserve aux microservices internes authentifies avec le role ADMIN. "
                    + "Retourne le resume du profil utilisateur identifie par son keycloakId Keycloak.",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profil trouve"),
            @ApiResponse(responseCode = "401", description = "Non authentifie",
                    content = @Content(schema = @Schema(hidden = true))),
            @ApiResponse(responseCode = "403", description = "Role ADMIN requis",
                    content = @Content(schema = @Schema(hidden = true))),
            @ApiResponse(responseCode = "404", description = "Profil introuvable",
                    content = @Content(schema = @Schema(hidden = true)))
    })
    @GetMapping("/keycloak/{keycloakId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'RESPONSABLE_QUALITE')")
    public UserSummaryResponse getSummary(
            @Parameter(description = "Identifiant Keycloak de l'utilisateur", required = true)
            @PathVariable String keycloakId
    ) {
        return service.getSummary(keycloakId);
    }
}
