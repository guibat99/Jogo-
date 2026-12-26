package com.zonadecapa.data

import android.content.Context
import androidx.annotation.Keep
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import com.zonadecapa.R
import com.zonadecapa.game.PlayerProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val nickname: String = "CapaBR",
    val level: Long = 1L,
    val xp: Long = 0L,
    val gold: Long = 180L,
    val unlockedSkinIds: List<String> = listOf("classic"),
    val equippedSkinId: String = "classic",
    val totalBooyahs: Long = 0L,
    val bestKills: Long = 0L,
    val bestCapaStreak: Long = 0L,
    val totalMatches: Long = 0L,
    val brRankPoints: Long = 0L,
    val csRankPoints: Long = 0L,
    val csWins: Long = 0L,
    val x1Wins: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toPlayerProfile(): PlayerProfile {
        val skins = unlockedSkinIds.filter { it.isNotBlank() }.toSet().ifEmpty { setOf("classic") }
        val cleanNick = nickname.trim().take(16).ifBlank { "CapaBR" }
        return PlayerProfile(
            nickname = cleanNick,
            level = level.toInt().coerceIn(1, 999),
            xp = xp.toInt().coerceAtLeast(0),
            gold = gold.toInt().coerceAtLeast(0),
            unlockedSkinIds = skins,
            equippedSkinId = if (equippedSkinId in skins) equippedSkinId else "classic",
            totalBooyahs = totalBooyahs.toInt().coerceAtLeast(0),
            bestKills = bestKills.toInt().coerceAtLeast(0),
            bestCapaStreak = bestCapaStreak.toInt().coerceAtLeast(0),
            totalMatches = totalMatches.toInt().coerceAtLeast(0),
            brRankPoints = brRankPoints.toInt().coerceIn(0, 50000),
            csRankPoints = csRankPoints.toInt().coerceIn(0, 50000),
            csWins = csWins.toInt().coerceAtLeast(0),
            x1Wins = x1Wins.toInt().coerceAtLeast(0)
        )
    }
}

class CloudProfileRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Usuário precisa estar logado com Google para sincronizar.")
        }
        return uid
    }

    fun observeProfile(uid: String): Flow<PlayerProfile?> = flow {
        if (uid.isBlank() || auth.currentUser?.uid != uid) {
            emit(null)
            return@flow
        }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        null
                    } else {
                        snapshot.toObject(
                            UserProfileDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )?.toPlayerProfile()
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveProfile(profile: PlayerProfile): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path

            val safeNick = profile.nickname.trim().take(20).let {
                if (it.length >= 2) it else "CapaBR"
            }
            val safeSkins = profile.unlockedSkinIds
                .filter { it.isNotBlank() && it.length <= 40 }
                .take(32)
                .ifEmpty { listOf("classic") }
            val safeEquipped = profile.equippedSkinId.take(40).let {
                if (it in safeSkins) it else safeSkins.first()
            }

            val existing = docRef.get().await()
            if (!existing.exists()) {
                val createPayload = mapOf(
                    "userId" to uid,
                    "nickname" to safeNick,
                    "level" to profile.level.coerceIn(1, 999).toLong(),
                    "xp" to profile.xp.coerceIn(0, 10_000_000).toLong(),
                    "gold" to profile.gold.coerceIn(0, 100_000_000).toLong(),
                    "unlockedSkinIds" to safeSkins,
                    "equippedSkinId" to safeEquipped,
                    "totalBooyahs" to profile.totalBooyahs.coerceIn(0, 1_000_000).toLong(),
                    "bestKills" to profile.bestKills.coerceIn(0, 1_000).toLong(),
                    "bestCapaStreak" to profile.bestCapaStreak.coerceIn(0, 1_000).toLong(),
                    "totalMatches" to profile.totalMatches.coerceIn(0, 1_000_000).toLong(),
                    "brRankPoints" to profile.brRankPoints.coerceIn(0, 50_000).toLong(),
                    "csRankPoints" to profile.csRankPoints.coerceIn(0, 50_000).toLong(),
                    "csWins" to profile.csWins.coerceIn(0, 1_000_000).toLong(),
                    "x1Wins" to profile.x1Wins.coerceIn(0, 1_000_000).toLong(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mapOf(
                    "nickname" to safeNick,
                    "level" to profile.level.coerceIn(1, 999).toLong(),
                    "xp" to profile.xp.coerceIn(0, 10_000_000).toLong(),
                    "gold" to profile.gold.coerceIn(0, 100_000_000).toLong(),
                    "unlockedSkinIds" to safeSkins,
                    "equippedSkinId" to safeEquipped,
                    "totalBooyahs" to profile.totalBooyahs.coerceIn(0, 1_000_000).toLong(),
                    "bestKills" to profile.bestKills.coerceIn(0, 1_000).toLong(),
                    "bestCapaStreak" to profile.bestCapaStreak.coerceIn(0, 1_000).toLong(),
                    "totalMatches" to profile.totalMatches.coerceIn(0, 1_000_000).toLong(),
                    "brRankPoints" to profile.brRankPoints.coerceIn(0, 50_000).toLong(),
                    "csRankPoints" to profile.csRankPoints.coerceIn(0, 50_000).toLong(),
                    "csWins" to profile.csWins.coerceIn(0, 1_000_000).toLong(),
                    "x1Wins" to profile.x1Wins.coerceIn(0, 1_000_000).toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun loadOnce(uid: String): Result<PlayerProfile?> {
        val path = "users/$uid"
        return try {
            val activeUid = requireUserId()
            if (activeUid != uid) {
                return Result.failure(IllegalStateException("Sessão divergente."))
            }
            val snap = db.collection("users").document(uid).get().await()
            val profile = if (!snap.exists()) {
                null
            } else {
                snap.toObject(
                    UserProfileDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )?.toPlayerProfile()
            }
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }
}
