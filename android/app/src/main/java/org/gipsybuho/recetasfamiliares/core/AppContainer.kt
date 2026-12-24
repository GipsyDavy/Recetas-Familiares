package org.gipsybuho.recetasfamiliares.core

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.gipsybuho.recetasfamiliares.BuildConfig
import org.gipsybuho.recetasfamiliares.data.local.RecetasDatabase
import org.gipsybuho.recetasfamiliares.data.local.wipe
import org.gipsybuho.recetasfamiliares.data.remote.AuthInterceptor
import org.gipsybuho.recetasfamiliares.data.remote.DynamicBaseUrlInterceptor
import org.gipsybuho.recetasfamiliares.data.remote.RecetasApi
import org.gipsybuho.recetasfamiliares.data.remote.SessionCallFactory
import org.gipsybuho.recetasfamiliares.data.remote.TokenRefreshAuthenticator
import org.gipsybuho.recetasfamiliares.data.repository.LEGACY_SYNC_VERSION
import org.gipsybuho.recetasfamiliares.data.repository.UNRESOLVED_SYNC_VERSION
import org.gipsybuho.recetasfamiliares.data.repository.AuthRepository
import org.gipsybuho.recetasfamiliares.data.repository.RoomTransactor
import org.gipsybuho.recetasfamiliares.data.repository.ChatRepository
import org.gipsybuho.recetasfamiliares.data.repository.FamilyMemberRepository
import org.gipsybuho.recetasfamiliares.data.repository.PrivateChatRepository
import org.gipsybuho.recetasfamiliares.data.repository.FamilyNoteRepository
import org.gipsybuho.recetasfamiliares.data.repository.MenuItemRepository
import org.gipsybuho.recetasfamiliares.data.repository.FavoriteRepository
import org.gipsybuho.recetasfamiliares.data.repository.RecipePhotoRepository
import org.gipsybuho.recetasfamiliares.data.repository.RecipeRatingRepository
import org.gipsybuho.recetasfamiliares.data.repository.RecipeRepository
import org.gipsybuho.recetasfamiliares.data.repository.ShoppingListRepository
import org.gipsybuho.recetasfamiliares.data.repository.StockRepository
import org.gipsybuho.recetasfamiliares.data.repository.SyncRepository
import org.gipsybuho.recetasfamiliares.data.repository.UpdateRepository
import org.gipsybuho.recetasfamiliares.data.repository.UserRepository
import org.gipsybuho.recetasfamiliares.ui.theme.ThemePreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

class AppContainer(context: Context) {

    val sessionStore = SessionStore(context)
    val serverUrlStore = ServerUrlStore(context)

    val database: RecetasDatabase = openDatabase(context)

    private val retrofitBaseUrl = serverUrlStore.baseUrl
    private val baseUrlProvider: () -> String = { serverUrlStore.baseUrl }

    // Expuesto para que Coil cargue imagenes de /uploads/** con Authorization (SEC-3)
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .addInterceptor(DynamicBaseUrlInterceptor(retrofitBaseUrl, baseUrlProvider))
        .addInterceptor(AuthInterceptor(sessionStore, baseUrlProvider))
        .authenticator(TokenRefreshAuthenticator(sessionStore, baseUrlProvider))
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = if (BuildConfig.DEBUG) {
                    HttpLoggingInterceptor.Level.BASIC
                } else {
                    HttpLoggingInterceptor.Level.NONE
                }
            }
        )
        .build()

    private val api: RecetasApi = Retrofit.Builder()
        .baseUrl(retrofitBaseUrl)
        .callFactory(SessionCallFactory(httpClient, sessionStore))
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(RecetasApi::class.java)

    val authRepository = AuthRepository(api, sessionStore, { database.pendingSyncDao().hasAny() }) {
        // Cambio de usuario en el mismo dispositivo: la cache local es del
        // usuario anterior; los datos maestros viven en el servidor.
        withContext(Dispatchers.IO) { database.wipe() }
    }
    private val transactor = RoomTransactor(database)
    val recipeRepository = RecipeRepository(api, database, sessionStore, transactor)
    val stockRepository = StockRepository(api, database, sessionStore, transactor)
    val syncRepository = SyncRepository(api, database, sessionStore, transactor)
    val shoppingListRepository = ShoppingListRepository(database, sessionStore, transactor, api)
    val favoriteRepository = FavoriteRepository(database, sessionStore, transactor)
    val familyNoteRepository = FamilyNoteRepository(database, sessionStore, transactor)
    val recipePhotoRepository = RecipePhotoRepository(api, database, sessionStore, transactor)
    val menuItemRepository = MenuItemRepository(api, database, sessionStore, transactor)
    val recipeRatingRepository = RecipeRatingRepository(api, sessionStore)
    val userRepository = UserRepository(api, sessionStore)
    val updateRepository = UpdateRepository(api)
    val familyMemberRepository = FamilyMemberRepository(api, sessionStore)
    val chatRepository = ChatRepository(api, httpClient, sessionStore, baseUrlProvider)
    val privateChatRepository = PrivateChatRepository(api, baseUrlProvider)
    val themePreference = ThemePreference(context)
    val onboardingPreference = OnboardingPreference(context)

    companion object {
        /** La aplicación y los widgets abren la misma base: cualquiera puede ser el primero tras actualizar. */
        fun openDatabase(context: Context): RecetasDatabase =
            Room.databaseBuilder(context.applicationContext, RecetasDatabase::class.java, "recetas-familiares.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build()

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // No schema changes between v1 and v2
            }
        }

        /**
         * Hasta la versión 3, las listas copiadas del servidor llegaban con syncVersion 0, que ahora
         * significa «creada aquí y sin subir». No se sabe qué versión tienen allí, así que pasan a
         * [LEGACY_SYNC_VERSION]: cuentan como sincronizadas y sus cambios suben sin versión base.
         * En el resto de secciones ese 0 podía ser una copia sin tocar, una edición sobre ella o un alta
         * sin subir: pasan a [UNRESOLVED_SYNC_VERSION] y la primera sincronización las distingue.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("UPDATE shopping_lists SET syncVersion = $LEGACY_SYNC_VERSION WHERE syncVersion = 0")
                db.execSQL("UPDATE shopping_list_items SET syncVersion = $LEGACY_SYNC_VERSION WHERE syncVersion = 0")
                listOf("recipes", "recipe_ingredients", "recipe_steps", "stock_items", "favorite_recipes", "family_notes").forEach {
                    db.execSQL("UPDATE $it SET syncVersion = $UNRESOLVED_SYNC_VERSION WHERE syncVersion = 0")
                }
            }
        }

        /** Cambios enviados sin respuesta: ver SentChangeEntity. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS sent_changes (id TEXT NOT NULL, resultVersion INTEGER NOT NULL, content TEXT NOT NULL, familyId TEXT NOT NULL, PRIMARY KEY(id, resultVersion, content))")
            }
        }

        /** Avisos de cambios descartados: ver DiscardedChangeEntity. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS discarded_changes (id TEXT NOT NULL, familyId TEXT NOT NULL, kind TEXT NOT NULL, name TEXT NOT NULL, `change` TEXT NOT NULL, occurrence TEXT NOT NULL, PRIMARY KEY(id))")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE recipes ADD COLUMN createdByUserId TEXT")
                db.execSQL("ALTER TABLE recipes ADD COLUMN createdByDisplayName TEXT")
            }
        }
    }
}
