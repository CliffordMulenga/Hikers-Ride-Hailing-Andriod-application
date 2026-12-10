package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "recent_route_searches")
data class RecentRouteSearchEntity(
    @PrimaryKey val routeKey: String,
    val pickupId: String,
    val pickupName: String,
    val destinationId: String,
    val destinationName: String,
    val searchedAtMillis: Long
)

@Dao
interface RecentRouteSearchDao {
    @Query("SELECT * FROM recent_route_searches ORDER BY searchedAtMillis DESC LIMIT 6")
    fun observeRecentSearches(): Flow<List<RecentRouteSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: RecentRouteSearchEntity)

    @Query("DELETE FROM recent_route_searches")
    suspend fun clearAll()
}

@Database(entities = [RecentRouteSearchEntity::class], version = 1, exportSchema = false)
abstract class HikersDatabase : RoomDatabase() {
    abstract fun recentRouteSearchDao(): RecentRouteSearchDao

    companion object {
        @Volatile
        private var INSTANCE: HikersDatabase? = null

        fun getInstance(context: Context): HikersDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    HikersDatabase::class.java,
                    "hikers_local_cache.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
