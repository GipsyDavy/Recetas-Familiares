package org.gipsybuho.recetasfamiliares.data.repository;

import org.gipsybuho.recetasfamiliares.api.ApiClient;
import org.gipsybuho.recetasfamiliares.api.ApiException;
import org.gipsybuho.recetasfamiliares.api.dto.UserDtos;
import org.gipsybuho.recetasfamiliares.core.AppSession;

public class UserRepository {

    private final ApiClient api;
    private final AppSession session;

    public UserRepository(ApiClient api, AppSession session) {
        this.api = api;
        this.session = session;
    }

    /**
     * Consulta el perfil propio y refresca la sesion. Sirve para rellenar el
     * userId en sesiones persistidas antes de que se guardara (chat familiar).
     */
    public UserDtos.UserResponse fetchMe() throws ApiException {
        AppSession.Scope who = session.scope();
        return remember(who, api.as(who).get("api/v1/users/me", UserDtos.UserResponse.class));
    }

    public UserDtos.UserResponse updateDisplayName(String newName) throws ApiException {
        AppSession.Scope who = session.scope();
        return remember(who, api.as(who).put("api/v1/users/me",
                new UserDtos.UpdateDisplayNameRequest(newName.trim()),
                UserDtos.UserResponse.class));
    }

    public UserDtos.UserResponse uploadAvatar(java.io.File file) throws ApiException {
        AppSession.Scope who = session.scope();
        return remember(who, api.as(who).postMultipart(
                "api/v1/users/me/avatar", file, "file", UserDtos.UserResponse.class));
    }

    /** Si entretanto ha salido, la respuesta ya no cambia la sesión: puede ser la de otra persona. */
    private UserDtos.UserResponse remember(AppSession.Scope who, UserDtos.UserResponse me) {
        session.setProfile(who, me.id(), me.displayName(), me.email(), me.avatarUrl());
        return me;
    }
}
