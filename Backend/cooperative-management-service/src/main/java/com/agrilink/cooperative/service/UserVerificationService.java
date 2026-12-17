package com.agrilink.cooperative.service;

import com.agrilink.cooperative.dto.external.UserRemoteDto;
import com.agrilink.cooperative.exception.BusinessException;
import com.agrilink.cooperative.exception.ForbiddenException;
import com.agrilink.cooperative.exception.RemoteServiceUnavailableException;
import com.agrilink.cooperative.exception.ResourceNotFoundException;
import com.agrilink.cooperative.exception.UnauthorizedException;
import com.agrilink.cooperative.openfeign.UserManagementClient;
import feign.FeignException;
import feign.RetryableException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class UserVerificationService {

    private final UserManagementClient userManagementClient;

    public UserRemoteDto getVerifiedActiveUser() {
        return getVerifiedActiveUser(null);
    }

    public UserRemoteDto getVerifiedActiveUser(String requiredRole) {
        UserRemoteDto user;
        try {
            user = userManagementClient.getCurrentUser();
        } catch (FeignException.Unauthorized ex) {
            throw new UnauthorizedException("Jeton Keycloak invalide ou expire.");
        } catch (FeignException.Forbidden ex) {
            throw new ForbiddenException("Acces refuse par MS1.");
        } catch (FeignException.NotFound ex) {
            throw new ResourceNotFoundException("Profil utilisateur introuvable dans MS1.");
        } catch (RetryableException ex) {
            throw new RemoteServiceUnavailableException("MS1 est indisponible.", ex);
        } catch (FeignException ex) {
            if (ex.status() >= 500 || ex.status() == 0 || ex.status() == 429) {
                throw new RemoteServiceUnavailableException("MS1 est indisponible.", ex);
            }
            throw new BusinessException("MS1 a refuse la verification de l'utilisateur.");
        }

        if (user == null || user.id() == null) {
            throw new ResourceNotFoundException("Utilisateur introuvable dans MS1.");
        }
        if (!"ACTIVE".equalsIgnoreCase(user.status())) {
            throw new UnauthorizedException("Le compte utilisateur n'est pas actif dans MS1.");
        }
        if (requiredRole != null && !requiredRole.equalsIgnoreCase(user.userRole())) {
            throw new ForbiddenException("Le role " + requiredRole + " est requis.");
        }
        return user;
    }
}
