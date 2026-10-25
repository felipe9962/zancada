package app.zancada.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A household member. [color] is a [app.zancada.ui.theme.ProfileColor] name; times are epoch millis. */
@Entity(tableName = "profiles")
data class Profile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val animal: String,
    val color: String,
    val maxKmh: Float?,
    val createdAt: Long,
)

/** One saved workout. A profile's total XP is the sum of its sessions' [xp]. */
@Entity(
    tableName = "sessions",
    foreignKeys = [
        ForeignKey(
            entity = Profile::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("profileId")],
)
data class Session(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: Long,
    val startedAt: Long,
    val endedAt: Long,
    val programId: String,
    val seconds: Int,
    val meters: Float,
    val estimated: Boolean,
    val ascentM: Float,
    val averageKmh: Float,
    val maxKmh: Float,
    val xp: Int,
)

@Entity(
    tableName = "samples",
    primaryKeys = ["sessionId", "second"],
    foreignKeys = [
        ForeignKey(
            entity = Session::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class SampleRow(val sessionId: Long, val second: Int, val kmh: Float, val incline: Float)
