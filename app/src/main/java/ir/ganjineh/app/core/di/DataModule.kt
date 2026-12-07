package ir.ganjineh.app.core.di

import android.content.Context
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import ir.ganjineh.app.core.data.repository.DataStoreUserPreferencesRepository
import ir.ganjineh.app.core.data.repository.FavoritesRepository
import ir.ganjineh.app.core.data.repository.LocalPropertyRepository
import ir.ganjineh.app.core.data.repository.PropertyRepository
import ir.ganjineh.app.core.data.repository.RecentlyViewedRepository
import ir.ganjineh.app.core.data.repository.RemoteUserAccountRepository
import ir.ganjineh.app.core.data.repository.RoomFavoritesRepository
import ir.ganjineh.app.core.data.repository.RoomRecentlyViewedRepository
import ir.ganjineh.app.core.data.repository.RoomSavedSearchRepository
import ir.ganjineh.app.core.data.repository.SavedSearchRepository
import ir.ganjineh.app.core.data.repository.UserAccountRepository
import ir.ganjineh.app.core.data.repository.UserPreferencesRepository
import ir.ganjineh.app.core.datastore.AndroidKeystoreSessionCipher
import ir.ganjineh.app.core.datastore.SessionCipher
import ir.ganjineh.app.core.network.AiSearchDataSource
import ir.ganjineh.app.core.network.RetrofitAiDataSource
import ir.ganjineh.app.core.database.GanjinehDatabase
import ir.ganjineh.app.core.database.GanjinehDatabaseMigrations
import ir.ganjineh.app.core.database.dao.FavoriteDao
import ir.ganjineh.app.core.database.dao.PropertyDao
import ir.ganjineh.app.core.database.dao.RecentlyViewedDao
import ir.ganjineh.app.core.database.dao.SavedSearchDao
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideGanjinehDatabase(
        @ApplicationContext context: Context,
    ): GanjinehDatabase = Room.databaseBuilder(
        context,
        GanjinehDatabase::class.java,
        "ganjineh.db",
    )
        .addMigrations(*GanjinehDatabaseMigrations.ALL)
        .fallbackToDestructiveMigrationOnDowngrade()
        .build()

    @Provides
    fun providePropertyDao(db: GanjinehDatabase): PropertyDao = db.propertyDao()

    @Provides
    fun provideFavoriteDao(db: GanjinehDatabase): FavoriteDao = db.favoriteDao()

    @Provides
    fun provideRecentlyViewedDao(db: GanjinehDatabase): RecentlyViewedDao = db.recentlyViewedDao()

    @Provides
    fun provideSavedSearchDao(db: GanjinehDatabase): SavedSearchDao = db.savedSearchDao()

    @Provides
    @DefaultDispatcher
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindPropertyRepository(impl: LocalPropertyRepository): PropertyRepository

    @Binds
    @Singleton
    abstract fun bindFavoritesRepository(impl: RoomFavoritesRepository): FavoritesRepository

    @Binds
    @Singleton
    abstract fun bindRecentlyViewedRepository(impl: RoomRecentlyViewedRepository): RecentlyViewedRepository

    @Binds
    @Singleton
    abstract fun bindSavedSearchRepository(impl: RoomSavedSearchRepository): SavedSearchRepository

    @Binds
    @Singleton
    abstract fun bindUserPreferencesRepository(impl: DataStoreUserPreferencesRepository): UserPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindAiSearchDataSource(impl: RetrofitAiDataSource): AiSearchDataSource

    @Binds
    @Singleton
    abstract fun bindUserAccountRepository(impl: RemoteUserAccountRepository): UserAccountRepository

    @Binds
    @Singleton
    abstract fun bindSessionCipher(impl: AndroidKeystoreSessionCipher): SessionCipher
}
