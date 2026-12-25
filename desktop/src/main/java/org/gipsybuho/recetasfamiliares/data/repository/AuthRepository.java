package org.gipsybuho.recetasfamiliares.data.repository;

import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.api.dto.AuthDtos;
import org.gipsybuho.recetasfamiliares.core.AppSession;

public class AuthRepository {

    private final ApiClient api;
    private final AppSession session;

    public AuthRepository(ApiClient api, AppSession session) {
        this.api = api;
        this.session = session;
    }

    /** Authenticates and stores tokens in session. Throws ApiException on failure. */
    public AppSession.Scope login(AppSession.Entry entry, String email, String password) throws ApiException {
        var request = new AuthDtos.LoginRequest(email, password);
        AuthDtos.AuthResponse response = api.postAuth("api/v1/auth/login", request, AuthDtos.AuthResponse.class);
        return applyAuthResponse(entry, response);
    }

    /** Registers a new owner family account and stores tokens in session. */
    public AppSession.Scope register(AppSession.Entry entry, String email, String displayName, String password, String familyName) throws ApiException {
        var request = new AuthDtos.RegisterRequest(email, displayName, password, familyName);
        AuthDtos.AuthResponse response = api.postAuth("api/v1/auth/register", request, AuthDtos.AuthResponse.class);
        return applyAuthResponse(entry, response);
    }

    private AppSession.Scope applyAuthResponse(AppSession.Entry entry, AuthDtos.AuthResponse response) {
        // prefer nested family.id; fall back to legacy flat familyId field
        String fid = (response.family() != null) ? response.family().id() : response.familyId();
        AppSession.Scope who = session.open(entry, response.accessToken(), response.refreshToken(), fid);
        if (who == null) {
            throw new ApiException(401, "Este intento de entrar se ha sustituido por otro");
        }
        if (response.user() != null) {
            session.setProfile(who, response.user().id(), response.user().displayName(), response.user().email(), null);
        }
        return who;
    }

    /**
     * Solicita el email de recuperacion. El backend responde 202 exista o no la
     * cuenta (anti-enumeracion), asi que el exito aqui solo significa "aceptado".
     */
    public void requestPasswordReset(String email) throws ApiException {
        api.postAuth("api/v1/auth/password-reset/request",
                new AuthDtos.PasswordResetRequest(email.trim()), Void.class);
    }

    /** Cambia la password con el token recibido por email. Revoca las sesiones activas. */
    public void confirmPasswordReset(String token, String newPassword) throws ApiException {
        api.postAuth("api/v1/auth/password-reset/confirm",
                new AuthDtos.ConfirmPasswordResetRequest(token.trim(), newPassword), Void.class);
    }

    public void requestEmailVerification(String email) throws ApiException {
        api.postAuth("api/v1/auth/email-verification/request",
                new AuthDtos.EmailVerificationRequest(email.trim()), Void.class);
    }

    public void confirmEmailVerification(String token) throws ApiException {
        api.postAuth("api/v1/auth/email-verification/confirm",
                new AuthDtos.ConfirmEmailVerificationRequest(token.trim()), Void.class);
    }

    /**
     * Borra (anonimiza) la cuenta autenticada. Exige la password actual.
     * Si el backend acepta, limpia la sesion local; el llamador vuelve al login.
     */
    public void deleteAccount(AppSession.Scope who, String password) throws ApiException {
        api.as(who).deleteWithBody("api/v1/auth/account", new AuthDtos.DeleteAccountRequest(password));
        session.clear(who);
    }

    public void logout(AppSession.Scope who) {
        try {
            api.as(who).post("api/v1/auth/logout", "{}", Void.class);
        } catch (RuntimeException ignored) {
            // Se sale igual, conteste lo que conteste el servidor: también algo que no se entienda.
        } finally {
            session.clear(who);
        }
    }
}
