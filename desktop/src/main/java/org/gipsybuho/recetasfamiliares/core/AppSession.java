package org.gipsybuho.recetasfamiliares.core;

import org.gipsybuho.recetasfamiliares.api.ApiException;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Objects;
import java.util.prefs.Preferences;

/**
 * In-memory session with optional persistence via java.util.prefs.
 *
 * SECURITY (SEC-2): access y refresh token se cifran con Windows DPAPI
 * (TokenVault) antes de persistirse en prefs. Valores legado en texto plano se
 * migran a formato cifrado en el primer arranque. En plataformas sin DPAPI
 * (Linux/macOS dev) se conserva el comportamiento previo en texto plano.
 */
public class AppSession {

    private static final String PREF_NODE        = "recetas-familiares";
    private static final String KEY_ACCESS       = "accessToken";
    private static final String KEY_REFRESH      = "refreshToken";
    private static final String KEY_USER_ID      = "userId";
    private static final String KEY_FAMILY_ID    = "familyId";
    private static final String KEY_LAST_SYNC    = "lastSyncTime";
    private static final String KEY_LAST_SYNC_PREFIX = "lastSyncTime.";
    private static final String KEY_DISPLAY_NAME = "displayName";
    private static final String KEY_EMAIL        = "email";
    private static final String KEY_FAMILY_ROLE  = "familyRole";
    private static final String KEY_AVATAR_URL   = "avatarUrl";

    /** Con qué cuenta y familia se empezó algo: si tarda, no puede acabar en las de después. */
    public record Scope(Object login, String familyId) {
        public String requireFamily() {
            if (login == null) { // al caducar la sesión se vacía también la familia
                throw new ApiException(401, "Se ha cerrado la sesión");
            }
            if (familyId == null || familyId.isBlank()) {
                throw new IllegalStateException("No hay familia en la sesión");
            }
            return familyId;
        }
    }

    private final Preferences prefs;
    /** Quién está dentro: uno nuevo cada vez que se entra, y null si no hay nadie. */
    private Object login;
    /** El último intento de entrar, hasta que llega su respuesta. */
    private Entry entry;

    // Se leen desde varios hilos; para usar juntos la cuenta y su token, scope() y accessTokenOf()
    private volatile String accessToken;
    private volatile String refreshToken;
    private volatile String userId;
    private volatile String familyId;
    private volatile String lastSyncTime;
    private volatile String displayName;
    private volatile String email;
    private volatile FamilyRole familyRole;
    private volatile String avatarUrl;

    public AppSession() {
        this(Preferences.userRoot().node(PREF_NODE));
    }

    /** Visible para tests: permite inyectar un nodo de Preferences aislado. */
    public AppSession(Preferences prefs) {
        this.prefs = prefs;
        this.accessToken  = readToken(KEY_ACCESS);
        this.refreshToken = readToken(KEY_REFRESH);
        this.userId       = prefs.get(KEY_USER_ID,       null);
        this.familyId     = prefs.get(KEY_FAMILY_ID,     null);
        this.displayName  = prefs.get(KEY_DISPLAY_NAME,  null);
        this.email        = prefs.get(KEY_EMAIL,         null);
        this.avatarUrl    = prefs.get(KEY_AVATAR_URL,    null);
        String roleStr    = prefs.get(KEY_FAMILY_ROLE,   null);
        this.familyRole   = parseFamilyRole(roleStr);
        this.lastSyncTime = readLastSyncTime(this.familyId, true);
        this.login        = isLoggedIn() ? new Object() : null;
    }

    public boolean isLoggedIn() {
        return accessToken != null && !accessToken.isBlank();
    }

    public String getAccessToken()  { return accessToken; }
    public String getRefreshToken() { return refreshToken; }
    public String getUserId()       { return userId; }
    public String getFamilyId()     { return familyId; }
    public String getLastSyncTime() { return lastSyncTime; }

    /** Cuándo se sincronizó esta familia por última vez, o null si no se sabe. */
    public Instant getLastSync() {
        try {
            return lastSyncTime == null ? null : Instant.parse(lastSyncTime);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
    public String getDisplayName()  { return displayName; }
    public String getEmail()        { return email; }
    public String getAvatarUrl()    { return avatarUrl; }
    public FamilyRole getFamilyRole() { return familyRole; }

    /** Returns true when the user has OWNER or ADMIN role in their family. */
    public boolean isAdmin() {
        return familyRole != null && familyRole.isAdminOrAbove();
    }

    public synchronized Scope scope() {
        return new Scope(login, familyId);
    }

    /** Si sigue dentro la misma persona, aunque haya cambiado de familia. Lo empezado sin nadie dentro no es de nadie. */
    public synchronized boolean isCurrent(Scope scope) {
        return login != null && scope.login() == login;
    }

    /** Null si ya ha salido la persona que empezó. */
    public synchronized String accessTokenOf(Scope scope) {
        return isCurrent(scope) ? accessToken : null;
    }

    public synchronized String refreshTokenOf(Scope scope) {
        return isCurrent(scope) ? refreshToken : null;
    }

    /** Renueva los tokens, salvo que ya haya salido. */
    public synchronized boolean renewTokens(Scope scope, String accessToken, String refreshToken) {
        if (!isCurrent(scope)) {
            return false;
        }
        setTokens(accessToken, refreshToken);
        return true;
    }

    /** Cambia de familia, salvo que ya haya salido quien lo pidió. */
    public synchronized boolean switchFamily(Scope scope, String familyId, FamilyRole role) {
        if (!isCurrent(scope)) {
            return false;
        }
        setFamilyId(familyId);
        setFamilyRole(role);
        return true;
    }

    /** Guarda quién es la persona, salvo que ya haya salido. */
    public synchronized void setProfile(Scope scope, String userId, String displayName, String email, String avatarUrl) {
        if (isCurrent(scope)) {
            setUserId(userId);
            setUserInfo(displayName, email);
            setAvatarUrl(avatarUrl);
        }
    }

    /** Guarda el rol que ha dado el servidor, salvo que ya haya salido o cambiado de familia. */
    public synchronized void setDetectedRole(Scope scope, String familyId, FamilyRole role) {
        if (isCurrent(scope) && Objects.equals(scope.familyId(), this.familyId)) {
            if (!Objects.equals(familyId, this.familyId)) {
                setFamilyId(familyId);
            }
            setFamilyRole(role);
        }
    }

    /** Sin saber el rol, el que menos permite. */
    public synchronized void setRoleIfUnknown(Scope scope) {
        if (isCurrent(scope) && familyRole == null) {
            setFamilyRole(FamilyRole.MEMBER);
        }
    }

    /** Cierra la sesión, salvo que ya sea la de otra persona. */
    public synchronized void clear(Scope scope) {
        if (isCurrent(scope)) {
            clear();
        }
    }

    /** Un intento de entrar. */
    public static final class Entry {
        private Entry() {
        }
    }

    /** Alguien va a entrar. Hay que pedirlo antes de elegir el servidor: cierra lo que hubiera y anula el intento anterior. */
    public synchronized Entry startEntry() {
        clear();
        entry = new Entry();
        return entry;
    }

    /**
     * Entra alguien: no hereda nada de quien estuviera antes, ni lo que aquel dejara a medias. Null, sin tocar nada, si ese
     * intento se ha sustituido por otro: su servidor puede no ser ya el elegido.
     */
    public synchronized Scope open(Entry attempt, String accessToken, String refreshToken, String familyId) {
        if (attempt == null || attempt != entry) {
            return null;
        }
        clear();
        setTokens(accessToken, refreshToken);
        setFamilyId(familyId);
        return scope();
    }

    public synchronized void setTokens(String accessToken, String refreshToken) {
        this.accessToken  = accessToken;
        this.refreshToken = refreshToken;
        if (login == null && isLoggedIn()) {
            login = new Object();
        }
        persistToken(KEY_ACCESS,  accessToken);
        persistToken(KEY_REFRESH, refreshToken);
    }

    /** Persiste un token cifrado. Si DPAPI falla en Windows, no lo guarda en claro. */
    private void persistToken(String key, String value) {
        if (value == null) {
            prefs.remove(key);
            return;
        }
        String stored = TokenVault.protect(value);
        if (stored == null) {
            prefs.remove(key);
            System.err.println("WARN: DPAPI no disponible; la sesion solo durara mientras la app este abierta");
            return;
        }
        prefs.put(key, stored);
    }

    /** Lee un token persistido, descifrandolo y migrando valores legado en texto plano. */
    private String readToken(String key) {
        String stored = prefs.get(key, null);
        if (stored == null) {
            return null;
        }
        String plain = TokenVault.unprotect(stored);
        if (plain == null) {
            // Cifrado no recuperable (otro usuario/maquina): limpiar y pedir login
            prefs.remove(key);
            return null;
        }
        if (!TokenVault.isProtected(stored)) {
            // Migracion: re-persistir cifrado el valor legado en texto plano
            persistToken(key, plain);
        }
        return plain;
    }

    public synchronized void setUserId(String userId) {
        this.userId = userId;
        if (userId != null) prefs.put(KEY_USER_ID, userId);
        else prefs.remove(KEY_USER_ID);
    }

    public synchronized void setFamilyId(String familyId) {
        this.familyId = familyId;
        if (familyId != null) prefs.put(KEY_FAMILY_ID, familyId);
        else prefs.remove(KEY_FAMILY_ID);
        this.lastSyncTime = readLastSyncTime(familyId, false);
    }

    public synchronized void setLastSyncTime(String lastSyncTime) {
        this.lastSyncTime = lastSyncTime;
        String key = lastSyncKeyForFamily(familyId);
        if (key == null) {
            if (lastSyncTime != null) prefs.put(KEY_LAST_SYNC, lastSyncTime);
            else prefs.remove(KEY_LAST_SYNC);
            return;
        }
        if (lastSyncTime != null) prefs.put(key, lastSyncTime);
        else prefs.remove(key);
    }

    public synchronized void setUserInfo(String displayName, String email) {
        this.displayName = displayName;
        this.email       = email;
        if (displayName != null) prefs.put(KEY_DISPLAY_NAME, displayName); else prefs.remove(KEY_DISPLAY_NAME);
        if (email       != null) prefs.put(KEY_EMAIL,        email);       else prefs.remove(KEY_EMAIL);
    }

    public synchronized void setFamilyRole(FamilyRole role) {
        this.familyRole = role;
        if (role != null) prefs.put(KEY_FAMILY_ROLE, role.name());
        else prefs.remove(KEY_FAMILY_ROLE);
    }

    public synchronized void setAvatarUrl(String avatarUrl) {
        this.avatarUrl = avatarUrl;
        if (avatarUrl != null) prefs.put(KEY_AVATAR_URL, avatarUrl);
        else prefs.remove(KEY_AVATAR_URL);
    }

    public synchronized void clear() {
        login        = null;
        entry        = null;
        accessToken  = null;
        refreshToken = null;
        userId       = null;
        familyId     = null;
        lastSyncTime = null;
        displayName  = null;
        email        = null;
        familyRole   = null;
        avatarUrl    = null;
        prefs.remove(KEY_ACCESS);
        prefs.remove(KEY_REFRESH);
        prefs.remove(KEY_USER_ID);
        prefs.remove(KEY_FAMILY_ID);
        prefs.remove(KEY_LAST_SYNC);
        prefs.remove(KEY_DISPLAY_NAME);
        prefs.remove(KEY_EMAIL);
        prefs.remove(KEY_FAMILY_ROLE);
        prefs.remove(KEY_AVATAR_URL);
        removeFamilySyncKeys();
    }

    private static FamilyRole parseFamilyRole(String str) {
        if (str == null || str.isBlank()) return null;
        try { return FamilyRole.valueOf(str); } catch (IllegalArgumentException e) { return FamilyRole.MEMBER; }
    }

    private String readLastSyncTime(String familyId, boolean allowLegacyFallback) {
        String key = lastSyncKeyForFamily(familyId);
        if (key == null) {
            return allowLegacyFallback ? prefs.get(KEY_LAST_SYNC, null) : null;
        }
        String value = prefs.get(key, null);
        if (value == null && allowLegacyFallback) {
            value = prefs.get(KEY_LAST_SYNC, null);
        }
        return value;
    }

    private String lastSyncKeyForFamily(String familyId) {
        if (familyId == null || familyId.isBlank()) {
            return null;
        }
        return KEY_LAST_SYNC_PREFIX + familyId;
    }

    private void removeFamilySyncKeys() {
        prefs.remove(KEY_LAST_SYNC);
        try {
            for (String key : prefs.keys()) {
                if (key.startsWith(KEY_LAST_SYNC_PREFIX)) {
                    prefs.remove(key);
                }
            }
        } catch (java.util.prefs.BackingStoreException ignored) {
            // Best-effort cleanup; session fields have already been cleared.
        }
    }
}
