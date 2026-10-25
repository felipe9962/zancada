package app.zancada.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY createdAt, id")
    fun observeAll(): Flow<List<Profile>>

    @Query("SELECT * FROM profiles ORDER BY createdAt, id")
    suspend fun all(): List<Profile>

    @Query("SELECT * FROM profiles WHERE id = :id")
    suspend fun get(id: Long): Profile?

    @Insert
    suspend fun insert(profile: Profile): Long

    @Update
    suspend fun update(profile: Profile)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM sessions")
    suspend fun all(): List<Session>

    @Query("SELECT COUNT(*) FROM sessions WHERE profileId = :profileId")
    suspend fun count(profileId: Long): Int

    @Query("SELECT * FROM sessions WHERE profileId = :profileId ORDER BY startedAt DESC, id DESC")
    fun observeHistory(profileId: Long): Flow<List<Session>>

    @Query("SELECT * FROM samples WHERE sessionId = :sessionId ORDER BY second")
    suspend fun samples(sessionId: Long): List<SampleRow>

    @Insert
    suspend fun insert(session: Session): Long

    @Insert
    suspend fun insertSamples(samples: List<SampleRow>)

    /** Saves a session and its samples together; the samples' sessionId is filled in here. */
    @Transaction
    suspend fun insertWithSamples(session: Session, samples: List<SampleRow>): Long {
        val sessionId = insert(session)
        insertSamples(samples.map { it.copy(sessionId = sessionId) })
        return sessionId
    }
}
