package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.example.R
import com.example.model.ActivityActionType
import com.example.model.ActivityComment
import com.example.model.ActivityFeedItem
import com.example.model.ActivityLikeUser
import com.example.model.ArtistFanPost
import com.example.model.ArtistSummary
import com.example.model.BlockedUser
import com.example.model.ChatPrivacy
import com.example.model.DirectChatMessage
import com.example.model.DirectChatThread
import com.example.model.DirectMessageType
import com.example.model.FanPostTag
import com.example.model.FollowConnection
import com.example.model.FollowRequest
import com.example.model.FollowedArtist
import com.example.model.MessageRequest
import com.example.model.MusicStoryItem
import com.example.model.MusicTrack
import com.example.model.NotificationType
import com.example.model.Playlist
import com.example.model.PlaylistCoverStyle
import com.example.model.PublicProfile
import com.example.model.RecentTrackSummary
import com.example.model.ReportReason
import com.example.model.RequestStatus
import com.example.model.SavedTrack
import com.example.model.StoryCardTheme
import com.example.model.StoryLikeUser
import com.example.model.UserNotification
import com.example.model.UserProfile
import com.example.model.buildDirectChatId
import com.example.model.sanitizeFirestoreId
import com.example.notifications.FcmWorkerWakeHelper
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

class VizyonFirestoreRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String =
    auth.currentUser?.uid
      ?: throw IllegalStateException("Google ile giriş yapılmalıdır.")

  fun currentUserIdOrNull(): String? = auth.currentUser?.uid

  private val validBase64DataUrlRegex =
    Regex("^data:image/(jpeg|jpg|png|webp);base64,[A-Za-z0-9+/=]+$")

  private fun safeAvatarUrl(raw: String?): String {
    val clean = raw?.trim().orEmpty()
    return when {
      clean.startsWith("http://") || clean.startsWith("https://") -> clean.take(500)
      clean.startsWith("data:image/") -> {
        val compact = clean.replace(Regex("\\s+"), "").take(24000)
        if (validBase64DataUrlRegex.matches(compact)) compact else ""
      }
      else -> ""
    }
  }

  private fun normalizeHandle(raw: String, fallbackName: String = "vizyon"): String {
    val cleaned =
      raw.trim()
        .ifBlank { fallbackName.lowercase().replace(Regex("[^a-z0-9]"), "") }
        .replace(Regex("\\s+"), "")
        .replace(Regex("[^a-zA-Z0-9_@]"), "")
    val withAt = if (cleaned.startsWith("@")) cleaned else "@$cleaned"
    return if (withAt.length >= 2) withAt.take(30) else "@vizyon"
  }

  private fun <T> Flow<T>.wrapFirestoreErrors(
    uid: String,
    op: OperationType,
    path: String
  ): Flow<T> = catch { error ->
    val firestoreError =
      generateSequence(error) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    if (firestoreError == null && error is CancellationException) throw error
    val toLog = firestoreError ?: (error as? Exception)
    if (toLog != null && auth.currentUser?.uid == uid) {
      handleFirestoreError(toLog, op, path)
    }
    throw error
  }

  // --- User Profile, Cloud Vault Backup & Public Profile ---

  suspend fun fetchUserProfileOnce(uid: String): Result<UserProfile?> {
    val path = "users/$uid"
    return try {
      val currentUid = requireUserId()
      check(currentUid == uid)
      val snap = db.collection("users").document(uid).get().await()
      val profile =
        if (snap.exists()) {
          snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } else null
      Result.success(profile)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path)
      Result.failure(e)
    }
  }

  suspend fun ensureUserProfileExists(
    uid: String,
    displayName: String,
    photoUrl: String,
    handle: String = "",
    bio: String = "",
    favoriteGenres: List<String> = emptyList(),
    shareActivity: Boolean = true,
    requireFollowApproval: Boolean = false,
    chatPrivacy: ChatPrivacy = ChatPrivacy.PUBLIC,
    defaultStoryTheme: StoryCardTheme = StoryCardTheme.NEON_WAVE,
    securityPasscodeHash: String = "",
    securityPasscodeSalt: String = "",
    rememberMe: Boolean = true,
    lockOnLaunch: Boolean = false,
    preferredThemeMode: String = "",
    preferredAccentPalette: String = "",
    preferredCornerDensity: String = "",
    preferredLanguage: String = "",
    onboardingCompleted: Boolean = false,
    recentTracks: List<RecentTrackSummary> = emptyList(),
    fcmToken: String = "",
    fcmPushEnabled: Boolean = true
  ): Result<Unit> {
    val path = "users/$uid"
    return try {
      val currentUid = requireUserId()
      check(currentUid == uid)
      val userRef = db.collection("users").document(uid)
      val publicRef = db.collection("public_profiles").document(uid)
      val (existing, publicSnap) =
        coroutineScope {
          val uDeferred = async { userRef.get().await() }
          val pDeferred = async { publicRef.get().await() }
          uDeferred.await() to pDeferred.await()
        }
      val safeName = displayName.trim().ifBlank { "Vizyon Dinleyicisi" }.take(50)
      val safeHandle = normalizeHandle(handle, safeName)
      val safePhoto = safeAvatarUrl(photoUrl)
      val safeBio = bio.trim().ifBlank { "Vizyon Music ile keşfediyor." }.take(200)
      val safeGenres = favoriteGenres.take(8).ifEmpty { listOf("Türkçe Pop", "Anadolu Rock") }

      coroutineScope {
        val userJob =
          async {
            if (!existing.exists()) {
              val privatePayload =
                mutableMapOf<String, Any>(
                  "userId" to uid,
                  "displayName" to safeName,
                  "handle" to safeHandle,
                  "bio" to safeBio,
                  "photoUrl" to safePhoto,
                  "favoriteGenres" to safeGenres,
                  "shareActivity" to shareActivity,
                  "requireFollowApproval" to requireFollowApproval,
                  "chatPrivacy" to chatPrivacy.name,
                  "defaultStoryTheme" to defaultStoryTheme.name,
                  "rememberMe" to rememberMe,
                  "lockOnLaunch" to lockOnLaunch,
                  "onboardingCompleted" to onboardingCompleted,
                  "createdAt" to FieldValue.serverTimestamp(),
                  "updatedAt" to FieldValue.serverTimestamp()
                )
              if (securityPasscodeHash.isNotBlank() && securityPasscodeSalt.isNotBlank()) {
                privatePayload["securityPasscodeHash"] = securityPasscodeHash.take(128)
                privatePayload["securityPasscodeSalt"] = securityPasscodeSalt.take(64)
              }
              if (preferredThemeMode.isNotBlank()) privatePayload["preferredThemeMode"] = preferredThemeMode.take(32)
              if (preferredAccentPalette.isNotBlank()) privatePayload["preferredAccentPalette"] = preferredAccentPalette.take(32)
              if (preferredCornerDensity.isNotBlank()) privatePayload["preferredCornerDensity"] = preferredCornerDensity.take(32)
              if (preferredLanguage.isNotBlank()) privatePayload["preferredLanguage"] = preferredLanguage.take(32)
              if (recentTracks.isNotEmpty()) {
                privatePayload["recentTracks"] = recentTracks.take(5).map { it.toFirestoreMap() }
              }
              if (fcmToken.isNotBlank()) {
                privatePayload["fcmToken"] = fcmToken.take(512)
                privatePayload["fcmPushEnabled"] = fcmPushEnabled
                privatePayload["fcmUpdatedAtMillis"] = System.currentTimeMillis()
              }
              userRef.set(privatePayload).await()
            } else if (onboardingCompleted && existing.getBoolean("onboardingCompleted") != true) {
              val userUpdates = mutableMapOf<String, Any>(
                "onboardingCompleted" to true,
                "updatedAt" to FieldValue.serverTimestamp()
              )
              if (existing.getString("displayName").isNullOrBlank()) userUpdates["displayName"] = safeName
              if (existing.getString("handle").isNullOrBlank()) userUpdates["handle"] = safeHandle
              if (existing.getString("photoUrl").isNullOrBlank() && safePhoto.isNotBlank()) userUpdates["photoUrl"] = safePhoto
              runCatching { userRef.update(userUpdates).await() }
            }
          }

        val publicJob =
          async {
            if (!publicSnap.exists()) {
              val publicPayload =
                mapOf(
                  "userId" to uid,
                  "displayName" to safeName,
                  "handle" to safeHandle,
                  "bio" to safeBio.take(160),
                  "photoUrl" to safePhoto,
                  "discoverable" to true,
                  "shareActivity" to shareActivity,
                  "requireFollowApproval" to requireFollowApproval,
                  "chatPrivacy" to chatPrivacy.name,
                  "defaultStoryTheme" to defaultStoryTheme.name,
                  "followerCount" to 0L,
                  "followingCount" to 0L,
                  "createdAt" to FieldValue.serverTimestamp(),
                  "updatedAt" to FieldValue.serverTimestamp()
                )
              publicRef.set(publicPayload).await()
            } else {
              val updates = mutableMapOf<String, Any>(
                "discoverable" to true,
                "shareActivity" to shareActivity,
                "updatedAt" to FieldValue.serverTimestamp()
              )
              if (publicSnap.getString("displayName").isNullOrBlank()) updates["displayName"] = safeName
              if (publicSnap.getString("handle").isNullOrBlank()) updates["handle"] = safeHandle
              if (publicSnap.getString("photoUrl").isNullOrBlank() && safePhoto.isNotBlank()) updates["photoUrl"] = safePhoto
              runCatching { publicRef.update(updates).await() }
            }
          }

        userJob.await()
        publicJob.await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
    val path = "users/$userId"
    emitAll(
      db.collection("users").document(userId)
        .snapshots()
        .map { it.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        .wrapFirestoreErrors(userId, OperationType.GET, path)
    )
  }

  suspend fun updateUserProfile(
    userId: String,
    displayName: String,
    handle: String,
    bio: String,
    shareActivity: Boolean,
    requireFollowApproval: Boolean? = null,
    favoriteGenres: List<String>? = null,
    photoUrl: String? = null,
    chatPrivacy: ChatPrivacy? = null,
    defaultStoryTheme: StoryCardTheme? = null,
    securityPasscodeHash: String? = null,
    securityPasscodeSalt: String? = null,
    rememberMe: Boolean? = null,
    lockOnLaunch: Boolean? = null,
    preferredThemeMode: String? = null,
    preferredAccentPalette: String? = null,
    preferredCornerDensity: String? = null,
    preferredLanguage: String? = null,
    onboardingCompleted: Boolean? = null,
    recentTracks: List<RecentTrackSummary>? = null
  ): Result<Unit> {
    val path = "users/$userId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val cleanName = displayName.trim().ifBlank { "Vizyon Dinleyicisi" }.take(50)
      val cleanHandle = normalizeHandle(handle, cleanName)
      val cleanBio = bio.trim().take(200)

      val userUpdates =
        mutableMapOf<String, Any>(
          "displayName" to cleanName,
          "handle" to cleanHandle,
          "bio" to cleanBio,
          "shareActivity" to shareActivity,
          "updatedAt" to FieldValue.serverTimestamp()
        )
      if (requireFollowApproval != null) userUpdates["requireFollowApproval"] = requireFollowApproval
      if (favoriteGenres != null) userUpdates["favoriteGenres"] = favoriteGenres.take(8)
      val safePhoto = photoUrl?.let(::safeAvatarUrl)
      if (!safePhoto.isNullOrBlank()) userUpdates["photoUrl"] = safePhoto
      if (chatPrivacy != null) userUpdates["chatPrivacy"] = chatPrivacy.name
      if (defaultStoryTheme != null) userUpdates["defaultStoryTheme"] = defaultStoryTheme.name
      if (!securityPasscodeHash.isNullOrBlank() && !securityPasscodeSalt.isNullOrBlank()) {
        userUpdates["securityPasscodeHash"] = securityPasscodeHash.take(128)
        userUpdates["securityPasscodeSalt"] = securityPasscodeSalt.take(64)
      }
      if (rememberMe != null) userUpdates["rememberMe"] = rememberMe
      if (lockOnLaunch != null) userUpdates["lockOnLaunch"] = lockOnLaunch
      if (!preferredThemeMode.isNullOrBlank()) userUpdates["preferredThemeMode"] = preferredThemeMode.take(32)
      if (!preferredAccentPalette.isNullOrBlank()) userUpdates["preferredAccentPalette"] = preferredAccentPalette.take(32)
      if (!preferredCornerDensity.isNullOrBlank()) userUpdates["preferredCornerDensity"] = preferredCornerDensity.take(32)
      if (!preferredLanguage.isNullOrBlank()) userUpdates["preferredLanguage"] = preferredLanguage.take(32)
      if (onboardingCompleted != null) userUpdates["onboardingCompleted"] = onboardingCompleted
      if (recentTracks != null) userUpdates["recentTracks"] = recentTracks.take(5).map { it.toFirestoreMap() }

      db.collection("users").document(userId).update(userUpdates).await()

      val publicUpdates =
        mutableMapOf<String, Any>(
          "displayName" to cleanName,
          "handle" to cleanHandle,
          "bio" to cleanBio.take(160),
          "discoverable" to true,
          "shareActivity" to shareActivity,
          "updatedAt" to FieldValue.serverTimestamp()
        )
      if (requireFollowApproval != null) publicUpdates["requireFollowApproval"] = requireFollowApproval
      if (!safePhoto.isNullOrBlank()) publicUpdates["photoUrl"] = safePhoto
      if (chatPrivacy != null) publicUpdates["chatPrivacy"] = chatPrivacy.name
      if (defaultStoryTheme != null) publicUpdates["defaultStoryTheme"] = defaultStoryTheme.name
      if (!shareActivity) {
        publicUpdates.putAll(clearedPublicTrackFields())
      }

      db.collection("public_profiles").document(userId)
        .update(publicUpdates)
        .await()

      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  private fun clearedPublicTrackFields(): Map<String, Any> =
    mapOf(
      "currentTrackTitle" to "",
      "currentArtistName" to "",
      "lastTrackId" to "",
      "lastTrackTitle" to "",
      "lastArtistId" to "",
      "lastArtistName" to "",
      "lastTrackArtworkUrl" to "",
      "lastTrackYoutubeId" to "",
      "lastPlayedAtMillis" to 0L,
      "recentTracks" to emptyList<Map<String, Any>>()
    )

  suspend fun clearPublicListeningStatus(userId: String): Result<Unit> {
    val path = "public_profiles/$userId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val updates = clearedPublicTrackFields().toMutableMap().apply {
        put("discoverable", true)
        put("shareActivity", false)
        put("updatedAt", FieldValue.serverTimestamp())
      }
      db.collection("public_profiles").document(userId).update(updates).await()
      runCatching {
        db.collection("users").document(userId).update(
          mapOf("shareActivity" to false, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateCloudBackupFields(
    userId: String,
    updates: Map<String, Any>
  ): Result<Unit> {
    if (updates.isEmpty()) return Result.success(Unit)
    val path = "users/$userId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val payload = updates.toMutableMap().apply { put("updatedAt", FieldValue.serverTimestamp()) }
      db.collection("users").document(userId).update(payload).await()
      val publicUpdates = mutableMapOf<String, Any>()
      (updates["chatPrivacy"] as? String)?.let { publicUpdates["chatPrivacy"] = it }
      (updates["defaultStoryTheme"] as? String)?.let { publicUpdates["defaultStoryTheme"] = it }
      (updates["requireFollowApproval"] as? Boolean)?.let { publicUpdates["requireFollowApproval"] = it }
      (updates["shareActivity"] as? Boolean)?.let { share ->
        publicUpdates["shareActivity"] = share
        publicUpdates["discoverable"] = true
        if (!share) publicUpdates.putAll(clearedPublicTrackFields())
      }
      (updates["photoUrl"] as? String)?.let { safeAvatarUrl(it) }?.takeIf { it.isNotBlank() }?.let {
        publicUpdates["photoUrl"] = it
      }
      if (publicUpdates.isNotEmpty()) {
        publicUpdates["updatedAt"] = FieldValue.serverTimestamp()
        runCatching { db.collection("public_profiles").document(userId).update(publicUpdates).await() }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateLiveListeningStatus(
    userId: String,
    track: MusicTrack,
    recentTracks: List<RecentTrackSummary> = emptyList(),
    syncPrivateUserRecentTracks: Boolean = false
  ): Result<Unit> {
    val path = "public_profiles/$userId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val payload =
        mutableMapOf<String, Any>(
          "currentTrackTitle" to track.title.take(140),
          "currentArtistName" to track.artistName.take(100),
          "lastTrackId" to sanitizeFirestoreId(track.trackId).take(128),
          "lastTrackTitle" to track.title.take(160),
          "lastArtistId" to sanitizeFirestoreId(track.artistId).take(128),
          "lastArtistName" to track.artistName.take(120),
          "lastTrackArtworkUrl" to track.artworkUrl.take(500),
          "lastTrackYoutubeId" to track.youtubeVideoId.take(64),
          "lastPlayedAtMillis" to System.currentTimeMillis(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
      if (recentTracks.isNotEmpty()) {
        val recentPayload = recentTracks.take(5).map { it.toFirestoreMap() }
        payload["recentTracks"] = recentPayload
        if (syncPrivateUserRecentTracks) {
          runCatching {
            db.collection("users").document(userId).update(
              mapOf(
                "recentTracks" to recentPayload,
                "updatedAt" to FieldValue.serverTimestamp()
              )
            ).await()
          }
        }
      }
      db.collection("public_profiles").document(userId)
        .update(payload)
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  private suspend fun deleteQueryInBatches(
    query: Query,
    batchSize: Int = 350
  ) {
    while (true) {
      val snap = query.limit(batchSize.toLong()).get().await()
      if (snap.isEmpty) break
      val batch = db.batch()
      snap.documents.forEach { batch.delete(it.reference) }
      batch.commit().await()
      if (snap.size() < batchSize) break
    }
  }

  private suspend fun adjustPublicProfileCount(
    targetUserId: String,
    field: String,
    delta: Long
  ) {
    val safeId = sanitizeFirestoreId(targetUserId)
    if (safeId.isBlank() || delta == 0L) return
    val ref = db.collection("public_profiles").document(safeId)
    db.runTransaction { tx ->
      val snap = tx.get(ref)
      if (!snap.exists()) return@runTransaction
      val cur = (snap.getLong(field) ?: 0L).coerceAtLeast(0L)
      val next = (cur + delta).coerceAtLeast(0L)
      if (next != cur) {
        tx.update(
          ref,
          mapOf(
            field to next,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
      }
    }.await()
  }

  suspend fun deleteAllUserDataAndAccount(userId: String): Result<Unit> {
    val path = "users/$userId"
    return try {
      val currentUser = auth.currentUser ?: throw IllegalStateException("Aktif oturum bulunamadı.")
      check(currentUser.uid == userId)

      val userDoc = db.collection("users").document(userId)

      coroutineScope {
        // Step 1: Immediately remove public profile so user is instantly invisible in search/feed/community
        val deletePublicProfileJob = async {
          runCatching { db.collection("public_profiles").document(userId).delete().await() }
        }

        // Step 2: Fetch peer relations, outgoing requests, chats, activities, stories, playlists in parallel
        val followingDeferred = async { runCatching { userDoc.collection("following").get().await() }.getOrNull() }
        val followersDeferred = async { runCatching { userDoc.collection("followers").get().await() }.getOrNull() }
        val outgoingDeferred = async { runCatching { userDoc.collection("outgoing_requests").get().await() }.getOrNull() }
        val chatsDeferred = async {
          runCatching {
            db.collection("chats")
              .whereArrayContains("participantIds", userId)
              .limit(50)
              .get()
              .await()
          }.getOrNull()
        }
        val activitiesDeferred = async {
          runCatching {
            db.collection("activity_feed").whereEqualTo("userId", userId).get().await()
          }.getOrNull()
        }
        val storiesDeferred = async {
          runCatching {
            db.collection("stories").whereEqualTo("userId", userId).get().await()
          }.getOrNull()
        }
        val playlistsDeferred = async {
          runCatching { userDoc.collection("playlists").get().await() }.getOrNull()
        }

        // Step 3: Delete user's personal subcollections in parallel
        val subcollections = listOf(
          "favorites",
          "following",
          "followers",
          "followed_artists",
          "downloads",
          "notifications",
          "blocked_users",
          "follow_requests",
          "message_requests",
          "outgoing_requests"
        )
        val deleteSubcollectionsJob = async {
          subcollections.map { col ->
            async { deleteQueryInBatches(userDoc.collection(col)) }
          }.awaitAll()
        }

        // Step 4: Clean cross-user follow edges & peer counters in parallel
        val deletePeerEdgesJob = async {
          val followingSnap = followingDeferred.await()
          val followedTargetIds = followingSnap?.documents
            ?.map { sanitizeFirestoreId(it.getString("targetUserId").orEmpty().ifBlank { it.id }) }
            ?.filter { it.isNotBlank() && it != userId }
            ?.distinct()
            .orEmpty()

          val followersSnap = followersDeferred.await()
          val followerIds = followersSnap?.documents
            ?.map { sanitizeFirestoreId(it.getString("targetUserId").orEmpty().ifBlank { it.id }) }
            ?.filter { it.isNotBlank() && it != userId }
            ?.distinct()
            .orEmpty()

          val outgoingSnap = outgoingDeferred.await()
          val outgoingPairs = outgoingSnap?.documents?.mapNotNull { doc ->
            val recipientId = sanitizeFirestoreId(doc.getString("recipientId").orEmpty())
            val requestType = doc.getString("requestType").orEmpty()
            if (recipientId.isBlank() || recipientId == userId) null else requestType to recipientId
          }.orEmpty()

          val peerTasks = mutableListOf<Deferred<Unit>>()

          for (targetId in followedTargetIds) {
            peerTasks += async {
              runCatching {
                db.collection("users").document(targetId).collection("followers").document(userId).delete().await()
              }
              runCatching { adjustPublicProfileCount(targetId, "followerCount", -1L) }
              runCatching {
                db.collection("users").document(targetId).collection("notifications")
                  .document("follow_${userId}_${targetId}").delete().await()
              }
              Unit
            }
          }

          for (followerId in followerIds) {
            peerTasks += async {
              runCatching {
                db.collection("users").document(followerId).collection("following").document(userId).delete().await()
              }
              runCatching { adjustPublicProfileCount(followerId, "followingCount", -1L) }
              Unit
            }
          }

          for ((reqType, recipientId) in outgoingPairs) {
            peerTasks += async {
              if (reqType == "FOLLOW") {
                runCatching {
                  db.collection("users").document(recipientId).collection("follow_requests").document(userId).delete().await()
                }
                runCatching {
                  db.collection("users").document(recipientId).collection("notifications")
                    .document("follow_req_${userId}_${recipientId}").delete().await()
                }
              } else if (reqType == "MESSAGE") {
                runCatching {
                  db.collection("users").document(recipientId).collection("message_requests").document(userId).delete().await()
                }
                runCatching {
                  db.collection("users").document(recipientId).collection("notifications")
                    .document("msg_req_${userId}_${recipientId}").delete().await()
                }
              }
              Unit
            }
          }

          peerTasks.awaitAll()
        }

        // Step 5: Delete all 2-sided direct chat threads & batched messages in parallel
        val deleteChatsJob = async {
          val chatsSnap = chatsDeferred.await()
          chatsSnap?.documents?.map { chatDoc ->
            async {
              deleteQueryInBatches(
                chatDoc.reference.collection("messages").whereArrayContains("participantIds", userId)
              )
              runCatching { chatDoc.reference.delete().await() }
              Unit
            }
          }?.awaitAll()
        }

        // Step 6: Delete own activities and stories (with subcollections) in parallel
        val deleteActivitiesAndStoriesJob = async {
          val actsSnap = activitiesDeferred.await()
          val actTasks = actsSnap?.documents?.map { actDoc ->
            async {
              deleteQueryInBatches(
                actDoc.reference.collection("comments").whereEqualTo("activityId", actDoc.id)
              )
              deleteQueryInBatches(actDoc.reference.collection("likes"))
              runCatching { actDoc.reference.delete().await() }
              Unit
            }
          }.orEmpty()

          val stSnap = storiesDeferred.await()
          val storyTasks = stSnap?.documents?.map { storyDoc ->
            async {
              deleteQueryInBatches(storyDoc.reference.collection("likes"))
              runCatching { storyDoc.reference.delete().await() }
              Unit
            }
          }.orEmpty()

          (actTasks + storyTasks).awaitAll()
        }

        // Step 7: Delete playlists in parallel
        val deletePlaylistsJob = async {
          val playlistsSnap = playlistsDeferred.await()
          playlistsSnap?.documents?.map { pl ->
            async {
              deleteQueryInBatches(pl.reference.collection("tracks"))
              runCatching { pl.reference.delete().await() }
              Unit
            }
          }?.awaitAll()
        }

        // Step 8: Best-effort cleanup of user likes/comments on other users' recent posts/stories
        // Bound to a strict 1.2s budget and executed concurrently with core steps
        val secondaryCleanupJob = async {
          withTimeoutOrNull(1200L) {
            runCatching {
              val recentActivities = db.collection("activity_feed").limit(20).get().await()
              val actCleanups = recentActivities.documents.mapNotNull { actDoc ->
                if (actDoc.getString("userId") == userId) return@mapNotNull null
                async {
                  val likeRef = actDoc.reference.collection("likes").document(userId)
                  val likeSnap = runCatching { likeRef.get().await() }.getOrNull()
                  if (likeSnap != null && likeSnap.exists()) {
                    runCatching { likeRef.delete().await() }
                    runCatching {
                      db.runTransaction { tx ->
                        val snap = tx.get(actDoc.reference)
                        val cur = (snap.getLong("likesCount") ?: 0L).coerceAtLeast(0L)
                        if (cur > 0L) {
                          tx.update(
                            actDoc.reference,
                            mapOf("likesCount" to (cur - 1L), "updatedAt" to FieldValue.serverTimestamp())
                          )
                        }
                      }.await()
                    }
                  }
                  val userCommentsSnap = runCatching {
                    actDoc.reference.collection("comments")
                      .whereEqualTo("activityId", actDoc.id)
                      .whereEqualTo("userId", userId)
                      .get()
                      .await()
                  }.getOrNull()
                  userCommentsSnap?.documents?.forEach { runCatching { it.reference.delete().await() } }
                }
              }
              val recentStories = db.collection("stories").limit(15).get().await()
              val storyCleanups = recentStories.documents.mapNotNull { storyDoc ->
                if (storyDoc.getString("userId") == userId) return@mapNotNull null
                async {
                  val likeRef = storyDoc.reference.collection("likes").document(userId)
                  val likeSnap = runCatching { likeRef.get().await() }.getOrNull()
                  if (likeSnap != null && likeSnap.exists()) {
                    runCatching { likeRef.delete().await() }
                  }
                }
              }
              (actCleanups + storyCleanups).awaitAll()
            }
          }
        }

        // Await core parallel jobs
        deletePublicProfileJob.await()
        deleteSubcollectionsJob.await()
        deletePeerEdgesJob.await()
        deleteChatsJob.await()
        deleteActivitiesAndStoriesJob.await()
        deletePlaylistsJob.await()
        secondaryCleanupJob.await()

        // Delete root user document
        userDoc.delete().await()
      }

      // 9. Delete Firebase Authentication account last
      currentUser.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException) {
      Result.failure(e)
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  // --- Discoverable Listeners, Following & Followers ---

  fun observePublicListeners(userId: String): Flow<List<PublicProfile>> = flow {
    val path = "public_profiles"
    fun mapPublicProfiles(snap: com.google.firebase.firestore.QuerySnapshot): List<PublicProfile> =
      snap.documents.mapNotNull { doc ->
        runCatching {
          val item = doc.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          if (item != null) {
            val effectiveId = item.userId.ifBlank { doc.id }
            item.copy(
              id = doc.id,
              userId = effectiveId,
              displayName = item.displayName.ifBlank { doc.getString("displayName") ?: "Vizyon Dinleyicisi" },
              handle = item.handle.ifBlank { doc.getString("handle") ?: "@vizyon" }
            )
          } else null
        }.getOrNull()
      }.filter { it.discoverable }

    val primaryFlow =
      db.collection("public_profiles")
        .orderBy("updatedAt", Query.Direction.DESCENDING)
        .limit(60)
        .snapshots()
        .map(::mapPublicProfiles)
        .catch { err ->
          val fsErr = err as? FirebaseFirestoreException
          if (fsErr?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
            emitAll(
              db.collection("public_profiles")
                .limit(60)
                .snapshots()
                .map(::mapPublicProfiles)
            )
          } else {
            throw err
          }
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)

    emitAll(primaryFlow)
  }

  suspend fun fetchPublicProfileOnce(userId: String): Result<PublicProfile?> {
    val safeId = sanitizeFirestoreId(userId)
    if (safeId.isBlank()) return Result.success(null)
    val path = "public_profiles/$safeId"
    return try {
      val snap = db.collection("public_profiles").document(safeId).get().await()
      Result.success(snap.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, path)
      Result.failure(e)
    }
  }

  fun observeFollowing(userId: String): Flow<List<FollowConnection>> = flow {
    val path = "users/$userId/following"
    emitAll(
      db.collection("users").document(userId).collection("following")
        .snapshots()
        .map { snap ->
          snap.toObjects(FollowConnection::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  fun observeFollowers(userId: String): Flow<List<FollowConnection>> = flow {
    val path = "users/$userId/followers"
    emitAll(
      db.collection("users").document(userId).collection("followers")
        .snapshots()
        .map { snap ->
          snap.toObjects(FollowConnection::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  suspend fun toggleFollowListener(
    userId: String,
    followerName: String,
    followerHandle: String,
    followerAvatarUrl: String,
    target: PublicProfile,
    currentlyFollowing: Boolean
  ): Result<Unit> {
    val targetId = sanitizeFirestoreId(target.userId.ifBlank { target.id })
    val path = "users/$userId/following/$targetId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val followingRef = db.collection("users").document(userId).collection("following").document(targetId)
      val followerRef = db.collection("users").document(targetId).collection("followers").document(userId)

      if (currentlyFollowing) {
        followingRef.delete().await()
        runCatching { followerRef.delete().await() }
        runCatching { adjustPublicProfileCount(targetId, "followerCount", -1L) }
        runCatching { adjustPublicProfileCount(userId, "followingCount", -1L) }
        runCatching {
          db.collection("users").document(targetId).collection("notifications")
            .document("follow_${userId}_${targetId}").delete().await()
        }
      } else {
        if (isBlockedByPeer(uid, targetId, preferCacheOnly = true)) {
          return Result.failure(IllegalStateException("Bu kişi tarafından engellendiniz."))
        }
        followingRef.set(
          mapOf(
            "targetUserId" to targetId,
            "displayName" to target.displayName.ifBlank { "Dinleyici" }.take(50),
            "handle" to normalizeHandle(target.handle, target.displayName),
            "photoUrl" to safeAvatarUrl(target.photoUrl),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
        runCatching {
          followerRef.set(
            mapOf(
              "targetUserId" to userId,
              "displayName" to followerName.ifBlank { "Dinleyici" }.take(50),
              "handle" to normalizeHandle(followerHandle, followerName),
              "photoUrl" to safeAvatarUrl(followerAvatarUrl),
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp()
            )
          ).await()
        }
        runCatching { adjustPublicProfileCount(targetId, "followerCount", 1L) }
        runCatching { adjustPublicProfileCount(userId, "followingCount", 1L) }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun removeFollower(
    userId: String,
    followerUserId: String
  ): Result<Unit> {
    val safeFollowerId = sanitizeFirestoreId(followerUserId)
    if (safeFollowerId.isBlank() || safeFollowerId == userId) {
      return Result.failure(IllegalArgumentException("Geçersiz takipçi."))
    }
    val path = "users/$userId/followers/$safeFollowerId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val myFollowerRef = db.collection("users").document(uid).collection("followers").document(safeFollowerId)
      val peerFollowingRef = db.collection("users").document(safeFollowerId).collection("following").document(uid)

      val batch = db.batch()
      batch.delete(myFollowerRef)
      batch.delete(peerFollowingRef)
      batch.commit().await()

      runCatching { adjustPublicProfileCount(uid, "followerCount", -1L) }
      runCatching { adjustPublicProfileCount(safeFollowerId, "followingCount", -1L) }
      runCatching {
        db.collection("users").document(uid).collection("notifications")
          .document("follow_${safeFollowerId}_${uid}").delete().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  // --- Blocking & Reporting ---

  fun observeBlockedUsers(userId: String): Flow<List<BlockedUser>> = flow {
    val path = "users/$userId/blocked_users"
    emitAll(
      db.collection("users").document(userId).collection("blocked_users")
        .snapshots()
        .map { snap ->
          snap.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  fun observeIsBlockedByPeer(currentUserId: String, peerUserId: String): Flow<Boolean> {
    val safePeer = sanitizeFirestoreId(peerUserId)
    val safeMe = sanitizeFirestoreId(currentUserId)
    if (safePeer.isBlank() || safeMe.isBlank() || safePeer == safeMe) return flow { emit(false) }
    return db.collection("users").document(safePeer).collection("blocked_users").document(safeMe)
      .snapshots()
      .map { it.exists() }
      .catch { emit(false) }
  }

  suspend fun isBlockedByPeer(
    currentUserId: String,
    peerUserId: String,
    preferCacheOnly: Boolean = false
  ): Boolean {
    val safePeer = sanitizeFirestoreId(peerUserId)
    val safeMe = sanitizeFirestoreId(currentUserId)
    if (safePeer.isBlank() || safeMe.isBlank() || safePeer == safeMe) return false
    val peerBlockDoc = db.collection("users").document(safePeer).collection("blocked_users").document(safeMe)
    val myBlockDoc = db.collection("users").document(safeMe).collection("blocked_users").document(safePeer)
    if (runCatching { peerBlockDoc.get(Source.CACHE).await().exists() }.getOrDefault(false)) return true
    if (runCatching { myBlockDoc.get(Source.CACHE).await().exists() }.getOrDefault(false)) return true
    if (preferCacheOnly) return false
    val blockedByPeer = runCatching { peerBlockDoc.get().await().exists() }.getOrDefault(false)
    if (blockedByPeer) return true
    return runCatching { myBlockDoc.get().await().exists() }.getOrDefault(false)
  }

  suspend fun blockUser(
    userId: String,
    targetUserId: String,
    targetName: String,
    targetHandle: String,
    targetAvatarUrl: String = ""
  ): Result<Unit> {
    val safeTarget = sanitizeFirestoreId(targetUserId)
    val path = "users/$userId/blocked_users/$safeTarget"
    return try {
      val uid = requireUserId()
      check(uid == userId && safeTarget != uid)
      db.collection("users").document(uid).collection("blocked_users").document(safeTarget)
        .set(
          mapOf(
            "blockedUserId" to safeTarget,
            "displayName" to targetName.ifBlank { "Dinleyici" }.take(50),
            "handle" to normalizeHandle(targetHandle, targetName),
            "photoUrl" to safeAvatarUrl(targetAvatarUrl),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
        .await()
      // Clean up active request docs if any
      runCatching { db.collection("users").document(uid).collection("follow_requests").document(safeTarget).delete().await() }
      runCatching { db.collection("users").document(uid).collection("message_requests").document(safeTarget).delete().await() }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun unblockUser(userId: String, blockedUserId: String): Result<Unit> {
    val safeTarget = sanitizeFirestoreId(blockedUserId)
    val path = "users/$userId/blocked_users/$safeTarget"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      db.collection("users").document(uid).collection("blocked_users").document(safeTarget).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteDirectMessageForEveryone(
    userId: String,
    chatId: String,
    messageId: String
  ): Result<Unit> {
    val safeChatId = sanitizeFirestoreId(chatId)
    val safeMsgId = sanitizeFirestoreId(messageId)
    val path = "chats/$safeChatId/messages/$safeMsgId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val chatRef = db.collection("chats").document(safeChatId)
      val msgRef = chatRef.collection("messages").document(safeMsgId)
      val nowMs = System.currentTimeMillis()
      val tombstoneText = "Bu mesaj herkes için silindi"
      msgRef.update(
        mapOf(
          "deletedForEveryone" to true,
          "deletedAtMillis" to nowMs,
          "text" to tombstoneText,
          "messageType" to DirectMessageType.TEXT.name,
          "audioBase64" to "",
          "audioDurationMs" to 0L,
          "trackId" to "",
          "trackTitle" to "",
          "artistName" to "",
          "albumArtUrl" to "",
          "youtubeVideoId" to "",
          "updatedAt" to FieldValue.serverTimestamp()
        )
      ).await()

      runCatching {
        val chatSnap = chatRef.get().await()
        val lastSender = chatSnap.getString("lastSenderId").orEmpty()
        if (lastSender == uid) {
          val remainingSnap =
            chatRef.collection("messages")
              .whereArrayContains("participantIds", uid)
              .limit(40)
              .get()
              .await()
          val remainingMsgs =
            remainingSnap.toObjects(DirectChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          val newest = remainingMsgs.maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }
          if (newest == null || newest.id == safeMsgId) {
            chatRef.update(
              mapOf(
                "lastMessageText" to tombstoneText,
                "lastSenderId" to uid,
                "lastTrackTitle" to "",
                "updatedAt" to FieldValue.serverTimestamp()
              )
            ).await()
          }
        }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun submitUserReport(
    reporterId: String,
    targetUserId: String,
    targetType: String,
    targetId: String,
    reason: ReportReason,
    details: String = ""
  ): Result<Unit> {
    val reportId = sanitizeFirestoreId("rep_${UUID.randomUUID().toString().take(12)}")
    val path = "user_reports/$reportId"
    return try {
      val uid = requireUserId()
      check(uid == reporterId)
      val safeTargetUser = sanitizeFirestoreId(targetUserId)
      val safeTargetDoc = sanitizeFirestoreId(targetId.ifBlank { safeTargetUser })
      db.collection("user_reports").document(reportId)
        .set(
          mapOf(
            "reporterId" to uid,
            "targetUserId" to safeTargetUser,
            "targetType" to targetType.ifBlank { "USER" }.take(32),
            "targetId" to safeTargetDoc,
            "reason" to reason.name,
            "details" to details.trim().take(300),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  // --- Follow Requests & Message Requests ---

  fun observeIncomingFollowRequests(userId: String): Flow<List<FollowRequest>> = flow {
    val path = "users/$userId/follow_requests"
    emitAll(
      db.collection("users").document(userId).collection("follow_requests")
        .whereEqualTo("status", RequestStatus.PENDING.name)
        .snapshots()
        .map { snap ->
          snap.toObjects(FollowRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  fun observeIncomingMessageRequests(userId: String): Flow<List<MessageRequest>> = flow {
    val path = "users/$userId/message_requests"
    emitAll(
      db.collection("users").document(userId).collection("message_requests")
        .whereEqualTo("status", RequestStatus.PENDING.name)
        .snapshots()
        .map { snap ->
          snap.toObjects(MessageRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  fun observeOutgoingRequestKeys(userId: String): Flow<Set<String>> = flow {
    val path = "users/$userId/outgoing_requests"
    emitAll(
      db.collection("users").document(userId).collection("outgoing_requests")
        .snapshots()
        .map { snap ->
          snap.documents.map { doc ->
            val st = doc.getString("status") ?: RequestStatus.PENDING.name
            "${doc.id}::$st"
          }.toSet()
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  suspend fun fetchPendingRequestsCount(userId: String): Pair<List<FollowRequest>, List<MessageRequest>> =
    runCatching {
      val uid = requireUserId()
      if (uid != userId) return emptyList<FollowRequest>() to emptyList()
      val followReqs =
        db.collection("users").document(userId).collection("follow_requests")
          .whereEqualTo("status", RequestStatus.PENDING.name)
          .get(com.google.firebase.firestore.Source.SERVER)
          .await()
          .toObjects(FollowRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      val msgReqs =
        db.collection("users").document(userId).collection("message_requests")
          .whereEqualTo("status", RequestStatus.PENDING.name)
          .get(com.google.firebase.firestore.Source.SERVER)
          .await()
          .toObjects(MessageRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
      followReqs to msgReqs
    }.getOrDefault(emptyList<FollowRequest>() to emptyList())

  suspend fun sendFollowRequest(
    requesterId: String,
    requesterName: String,
    requesterHandle: String,
    requesterAvatarUrl: String,
    recipientId: String
  ): Result<Unit> {
    val safeRecipient = sanitizeFirestoreId(recipientId)
    val path = "users/$safeRecipient/follow_requests/$requesterId"
    return try {
      val uid = requireUserId()
      check(uid == requesterId && safeRecipient != uid)
      if (isBlockedByPeer(uid, safeRecipient)) {
        return Result.failure(IllegalStateException("Bu kişi tarafından engellendiniz."))
      }
      val safeHandle = normalizeHandle(requesterHandle, requesterName)
      val safeAvatar = safeAvatarUrl(requesterAvatarUrl)
      db.collection("users").document(safeRecipient).collection("follow_requests").document(uid)
        .set(
          mapOf(
            "requesterId" to uid,
            "requesterName" to requesterName.ifBlank { "Dinleyici" }.take(50),
            "requesterHandle" to safeHandle,
            "requesterAvatarUrl" to safeAvatar,
            "recipientId" to safeRecipient,
            "status" to RequestStatus.PENDING.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
        .await()
      db.collection("users").document(uid).collection("outgoing_requests").document("follow_$safeRecipient")
        .set(
          mapOf(
            "requesterId" to uid,
            "recipientId" to safeRecipient,
            "requestType" to "FOLLOW",
            "status" to RequestStatus.PENDING.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun withdrawFollowRequest(
    requesterId: String,
    recipientId: String
  ): Result<Unit> {
    val safeRecipient = sanitizeFirestoreId(recipientId)
    val path = "users/$safeRecipient/follow_requests/$requesterId"
    return try {
      val uid = requireUserId()
      check(uid == requesterId && safeRecipient != uid)
      val reqRef = db.collection("users").document(safeRecipient).collection("follow_requests").document(uid)
      val outgoingRef = db.collection("users").document(uid).collection("outgoing_requests").document("follow_$safeRecipient")
      val notifRef =
        db.collection("users").document(safeRecipient).collection("notifications")
          .document("follow_req_${uid}_${safeRecipient}")

      val batch = db.batch()
      batch.delete(reqRef)
      batch.delete(outgoingRef)
      batch.commit().await()
      runCatching { notifRef.delete().await() }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun respondToFollowRequest(
    recipientId: String,
    request: FollowRequest,
    accept: Boolean,
    recipientName: String,
    recipientHandle: String,
    recipientAvatarUrl: String
  ): Result<Unit> {
    val requesterId = sanitizeFirestoreId(request.requesterId.ifBlank { request.id })
    val path = "users/$recipientId/follow_requests/$requesterId"
    return try {
      val uid = requireUserId()
      check(uid == recipientId)
      val reqRef = db.collection("users").document(uid).collection("follow_requests").document(requesterId)
      if (accept) {
        val followerRef = db.collection("users").document(uid).collection("followers").document(requesterId)
        val requesterFollowingRef = db.collection("users").document(requesterId).collection("following").document(uid)
        followerRef.set(
          mapOf(
            "targetUserId" to requesterId,
            "displayName" to request.requesterName.ifBlank { "Dinleyici" }.take(50),
            "handle" to normalizeHandle(request.requesterHandle, request.requesterName),
            "photoUrl" to safeAvatarUrl(request.requesterAvatarUrl),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
        requesterFollowingRef.set(
          mapOf(
            "targetUserId" to uid,
            "displayName" to recipientName.ifBlank { "Dinleyici" }.take(50),
            "handle" to normalizeHandle(recipientHandle, recipientName),
            "photoUrl" to safeAvatarUrl(recipientAvatarUrl),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
        runCatching { adjustPublicProfileCount(uid, "followerCount", 1L) }
        runCatching { adjustPublicProfileCount(requesterId, "followingCount", 1L) }
      }
      reqRef.delete().await()
      runCatching {
        db.collection("users").document(requesterId).collection("outgoing_requests").document("follow_$uid")
          .delete().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun sendMessageRequest(
    requesterId: String,
    requesterName: String,
    requesterHandle: String,
    requesterAvatarUrl: String,
    recipientId: String,
    previewText: String,
    messageType: DirectMessageType = DirectMessageType.TEXT,
    stickerId: String = "",
    audioBase64: String = "",
    audioDurationMs: Long = 0L
  ): Result<Unit> {
    val safeRecipient = sanitizeFirestoreId(recipientId)
    val path = "users/$safeRecipient/message_requests/$requesterId"
    return try {
      val uid = auth.currentUser?.uid ?: requesterId
      check(safeRecipient != uid)
      if (isBlockedByPeer(uid, safeRecipient, preferCacheOnly = true)) {
        return Result.failure(IllegalStateException("Bu kişi tarafından engellendiniz."))
      }
      val cleanPreview =
        previewText.trim().ifBlank {
          when (messageType) {
            DirectMessageType.VOICE -> {
              val sec = ((audioDurationMs + 500L) / 1000L).coerceIn(1L, 30L)
              "🎤 Sesli mesaj isteği (0:${sec.toString().padStart(2, '0')})"
            }
            DirectMessageType.STICKER -> "[Çıkartma İsteği]"
            else -> "Merhaba! Sana mesaj göndermek istiyorum."
          }
        }.take(240)
      val payload =
        mutableMapOf<String, Any>(
          "requesterId" to uid,
          "requesterName" to requesterName.ifBlank { "Dinleyici" }.take(50),
          "requesterHandle" to normalizeHandle(requesterHandle, requesterName),
          "requesterAvatarUrl" to safeAvatarUrl(requesterAvatarUrl),
          "recipientId" to safeRecipient,
          "previewText" to cleanPreview,
          "messageType" to messageType.name,
          "status" to RequestStatus.PENDING.name,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
      if (stickerId.isNotBlank()) {
        payload["stickerId"] = stickerId.take(64)
      }
      if (messageType == DirectMessageType.VOICE && audioBase64.isNotBlank()) {
        payload["audioBase64"] = audioBase64.take(220_000)
        payload["audioDurationMs"] = audioDurationMs.coerceIn(0L, 30_000L)
      }
      coroutineScope {
        val reqWrite =
          async {
            db.collection("users").document(safeRecipient).collection("message_requests").document(uid)
              .set(payload)
              .await()
          }
        val outWrite =
          async {
            db.collection("users").document(uid).collection("outgoing_requests").document("message_$safeRecipient")
              .set(
                mapOf(
                  "requesterId" to uid,
                  "recipientId" to safeRecipient,
                  "requestType" to "MESSAGE",
                  "status" to RequestStatus.PENDING.name,
                  "createdAt" to FieldValue.serverTimestamp(),
                  "updatedAt" to FieldValue.serverTimestamp()
                )
              )
              .await()
          }
        reqWrite.await()
        outWrite.await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (e is FirebaseFirestoreException &&
        e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED &&
        isBlockedByPeer(requesterId, safeRecipient)
      ) {
        return Result.failure(IllegalStateException("Bu kişi tarafından engellendiniz."))
      }
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun respondToMessageRequest(
    recipientId: String,
    request: MessageRequest,
    accept: Boolean,
    recipientName: String,
    recipientHandle: String,
    recipientAvatarUrl: String
  ): Result<String?> {
    val requesterId = sanitizeFirestoreId(request.requesterId.ifBlank { request.id })
    val path = "users/$recipientId/message_requests/$requesterId"
    return try {
      val uid = requireUserId()
      check(uid == recipientId)
      val reqRef = db.collection("users").document(uid).collection("message_requests").document(requesterId)
      var createdChatId: String? = null
      if (accept) {
        val chatId = buildDirectChatId(uid, requesterId)
        createdChatId = chatId
        val chatRef = db.collection("chats").document(chatId)
        val participants = listOf(uid, requesterId).sorted()
        val nowMs = System.currentTimeMillis()
        val cleanPreview = request.previewText.trim().ifBlank { "Sohbet isteği kabul edildi." }.take(600)
        val names = mapOf(
          uid to recipientName.ifBlank { "Dinleyici" }.take(50),
          requesterId to request.requesterName.ifBlank { "Dinleyici" }.take(50)
        )
        val handles = mapOf(
          uid to normalizeHandle(recipientHandle, recipientName),
          requesterId to normalizeHandle(request.requesterHandle, request.requesterName)
        )
        val avatars = mapOf(
          uid to safeAvatarUrl(recipientAvatarUrl),
          requesterId to safeAvatarUrl(request.requesterAvatarUrl)
        )
        val chatSnap = chatRef.get().await()
        if (!chatSnap.exists()) {
          chatRef.set(
            mapOf(
              "chatId" to chatId,
              "participantIds" to participants,
              "participantNames" to names,
              "participantHandles" to handles,
              "participantAvatars" to avatars,
              "lastMessageText" to cleanPreview,
              "lastSenderId" to uid,
              "lastTrackTitle" to "",
              "lastMessageAtMillis" to nowMs,
              "lastReadAtBy" to mapOf(uid to nowMs),
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp()
            )
          ).await()
        }
        val msgId = sanitizeFirestoreId("msg_req_${UUID.randomUUID().toString().take(10)}")
        val msgPayload =
          mutableMapOf<String, Any>(
            "chatId" to chatId,
            "participantIds" to participants,
            "senderId" to uid,
            "senderName" to recipientName.ifBlank { "Dinleyici" }.take(50),
            "senderHandle" to normalizeHandle(recipientHandle, recipientName),
            "text" to "Sohbet isteği kabul edildi • \"${cleanPreview.take(120)}\"",
            "messageType" to DirectMessageType.TEXT.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        val safeMyAvatar = safeAvatarUrl(recipientAvatarUrl)
        if (safeMyAvatar.isNotBlank()) msgPayload["senderAvatarUrl"] = safeMyAvatar
        chatRef.collection("messages").document(msgId).set(msgPayload).await()
      }
      reqRef.delete().await()
      runCatching {
        db.collection("users").document(requesterId).collection("outgoing_requests").document("message_$uid")
          .delete().await()
      }
      Result.success(createdChatId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  // --- Direct Messages (1-on-1 DM Chats) ---

  fun observeDirectChats(userId: String): Flow<List<DirectChatThread>> = flow {
    val path = "chats"
    val orderedFlow =
      db.collection("chats")
        .whereArrayContains("participantIds", userId)
        .orderBy("lastMessageAtMillis", Query.Direction.DESCENDING)
        .limit(40)
        .snapshots()
        .map { snap ->
          snap.toObjects(DirectChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.lastMessageAtMillis }
        }
    val fallbackFlow =
      db.collection("chats")
        .whereArrayContains("participantIds", userId)
        .limit(50)
        .snapshots()
        .map { snap ->
          snap.toObjects(DirectChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.lastMessageAtMillis }
        }
    emitAll(
      orderedFlow
        .catch { err ->
          val ffe = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
          if (ffe?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
            Log.w("VizyonFirestoreRepo", "chats composite index missing; using unordered fallback query", ffe)
            emitAll(fallbackFlow)
          } else {
            throw err
          }
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  fun observeDirectChatThread(chatId: String, userId: String): Flow<DirectChatThread?> = flow {
    val safeChatId = sanitizeFirestoreId(chatId)
    if (safeChatId.isBlank()) {
      emit(null)
      return@flow
    }
    val path = "chats/$safeChatId"
    emitAll(
      db.collection("chats").document(safeChatId)
        .snapshots()
        .map { snap ->
          if (snap.exists()) {
            snap.toObject(DirectChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          } else {
            null
          }
        }
        .wrapFirestoreErrors(userId, OperationType.GET, path)
    )
  }

  suspend fun markDirectChatRead(
    userId: String,
    peerId: String,
    readAtMillis: Long = System.currentTimeMillis()
  ): Result<Unit> {
    val safePeerId = sanitizeFirestoreId(peerId)
    if (safePeerId.isBlank() || safePeerId == userId) return Result.success(Unit)
    val chatId = buildDirectChatId(userId, safePeerId)
    val path = "chats/$chatId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      if (isBlockedByPeer(uid, safePeerId, preferCacheOnly = true)) return Result.success(Unit)
      val chatRef = db.collection("chats").document(chatId)
      val clampedTs = readAtMillis.coerceAtLeast(0L)
      val cachedSnap = runCatching { chatRef.get(Source.CACHE).await() }.getOrNull()
      if (cachedSnap != null && cachedSnap.exists()) {
        val existingReadAt =
          ((cachedSnap.get("lastReadAtBy") as? Map<*, *>)?.get(uid) as? Number)?.toLong() ?: 0L
        if (clampedTs <= existingReadAt) return Result.success(Unit)
      }
      runCatching {
        chatRef.update(
          mapOf(
            "lastReadAtBy.$uid" to clampedTs,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }.onFailure { err ->
        val fsEx = err as? FirebaseFirestoreException
        if (fsEx?.code != FirebaseFirestoreException.Code.NOT_FOUND &&
          fsEx?.code != FirebaseFirestoreException.Code.PERMISSION_DENIED
        ) {
          throw err
        }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      val ffe = e as? FirebaseFirestoreException
      if (ffe?.code == FirebaseFirestoreException.Code.NOT_FOUND) {
        Result.success(Unit)
      } else {
        handleFirestoreError(e, OperationType.UPDATE, path)
        Result.failure(e)
      }
    }
  }

  fun observeChatMessagesWithPending(
    chatId: String,
    userId: String
  ): Flow<Pair<List<DirectChatMessage>, Set<String>>> = flow {
    val safeChatId = sanitizeFirestoreId(chatId)
    val path = "chats/$safeChatId/messages"
    fun mapMessagesSnapshot(snap: com.google.firebase.firestore.QuerySnapshot): Pair<List<DirectChatMessage>, Set<String>> {
      val pendingIds = HashSet<String>()
      val messages =
        snap.documents.mapNotNull { doc ->
          if (doc.metadata.hasPendingWrites()) {
            pendingIds.add(doc.id)
          }
          doc.toObject(DirectChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?.let { if (it.id.isBlank()) it.copy(id = doc.id) else it }
        }.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
      return messages to pendingIds
    }

    val orderedFlow =
      db.collection("chats").document(safeChatId).collection("messages")
        .whereArrayContains("participantIds", userId)
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .limit(80)
        .snapshots(MetadataChanges.INCLUDE)
        .map(::mapMessagesSnapshot)
    val fallbackFlow =
      db.collection("chats").document(safeChatId).collection("messages")
        .whereArrayContains("participantIds", userId)
        .limit(120)
        .snapshots(MetadataChanges.INCLUDE)
        .map(::mapMessagesSnapshot)
    emitAll(
      orderedFlow
        .catch { err ->
          val ffe = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
          if (ffe?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
            Log.w("VizyonFirestoreRepo", "messages composite index missing; using unordered fallback query", ffe)
            emitAll(fallbackFlow)
          } else {
            throw err
          }
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  fun observeChatMessages(chatId: String, userId: String): Flow<List<DirectChatMessage>> =
    observeChatMessagesWithPending(chatId, userId).map { it.first }

  private fun generateChronologicalDocId(prefix: String): String {
    val ts = System.currentTimeMillis().toString().padStart(14, '0')
    val suffix = UUID.randomUUID().toString().replace("-", "").take(6)
    return sanitizeFirestoreId("${prefix}_${ts}_$suffix")
  }

  private fun generateChronologicalMessageId(): String = generateChronologicalDocId("msg")

  private fun ensureValidRuleId(raw: String, prefix: String, fallbackSeed: String): String {
    val sanitized = sanitizeFirestoreId(raw).take(128)
    if (sanitized.isNotBlank()) return sanitized
    val hash = kotlin.math.abs(fallbackSeed.hashCode()).toString()
    return sanitizeFirestoreId("${prefix}_$hash").ifBlank { "${prefix}_item" }.take(128)
  }

  suspend fun sendDirectMessage(
    senderId: String,
    senderName: String,
    senderHandle: String,
    senderAvatarUrl: String,
    peer: PublicProfile,
    text: String,
    attachedTrack: MusicTrack? = null,
    messageType: DirectMessageType = DirectMessageType.TEXT,
    audioBase64: String = "",
    audioDurationMs: Long = 0L,
    stickerId: String = "",
    storyId: String = "",
    storyOwnerId: String = "",
    storyOwnerName: String = "",
    storyTheme: String = "",
    storyNote: String = "",
    messageId: String = generateChronologicalMessageId()
  ): Result<String> {
    val peerId = sanitizeFirestoreId(peer.userId.ifBlank { peer.id })
    val chatId = buildDirectChatId(senderId, peerId)
    val resolvedMessageId =
      sanitizeFirestoreId(messageId).ifBlank {
        generateChronologicalMessageId()
      }
    val path = "chats/$chatId/messages/$resolvedMessageId"
    return try {
      val uid = auth.currentUser?.uid ?: senderId
      if (isBlockedByPeer(uid, peerId, preferCacheOnly = true)) {
        return Result.failure(IllegalStateException("Bu kişi tarafından engellendiniz."))
      }
      val resolvedType =
        when {
          messageType == DirectMessageType.STICKER || stickerId.isNotBlank() -> DirectMessageType.STICKER
          messageType == DirectMessageType.STORY_REPLY || storyId.isNotBlank() -> DirectMessageType.STORY_REPLY
          messageType == DirectMessageType.VOICE && audioBase64.isNotBlank() -> DirectMessageType.VOICE
          attachedTrack != null -> DirectMessageType.TRACK
          else -> DirectMessageType.TEXT
        }
      val voiceDurationSec = ((audioDurationMs + 500L) / 1000L).coerceIn(1L, 30L)
      val cleanText =
        text.trim().ifBlank {
          when (resolvedType) {
            DirectMessageType.STICKER -> "[Çıkartma]"
            DirectMessageType.STORY_REPLY -> "[Hikaye Yanıtı]"
            DirectMessageType.VOICE -> "🎤 Sesli mesaj (0:${voiceDurationSec.toString().padStart(2, '0')})"
            DirectMessageType.TRACK -> attachedTrack?.let { "♪ ${it.title} — ${it.artistName}" } ?: ""
            DirectMessageType.TEXT -> ""
          }
        }.take(600)
      require(cleanText.isNotEmpty()) { "Mesaj boş olamaz." }
      if (resolvedType == DirectMessageType.VOICE) {
        require(audioBase64.length <= 220_000) { "Sesli mesaj boyutu çok büyük (maks 30 sn)." }
      }

      val participants = listOf(uid, peerId).sorted()
      val safeSenderHandle = normalizeHandle(senderHandle, senderName)
      val safePeerHandle = normalizeHandle(peer.handle, peer.displayName)
      val safeSenderAvatar = safeAvatarUrl(senderAvatarUrl)
      val safePeerAvatar = safeAvatarUrl(peer.photoUrl)
      val nowMs = System.currentTimeMillis()

      val chatRef = db.collection("chats").document(chatId)
      val msgRef = chatRef.collection("messages").document(resolvedMessageId)
      val existingChatSnap = runCatching { chatRef.get(Source.CACHE).await() }.getOrNull()
      val threadNames =
        mapOf(
          uid to senderName.ifBlank { "Dinleyici" }.take(50),
          peerId to peer.displayName.ifBlank { "Dinleyici" }.take(50)
        )
      val threadHandles = mapOf(uid to safeSenderHandle, peerId to safePeerHandle)
      val threadAvatars = mapOf(uid to safeSenderAvatar, peerId to safePeerAvatar)

      val chatUpdatePayload =
        mapOf(
          "participantNames" to threadNames,
          "participantHandles" to threadHandles,
          "participantAvatars" to threadAvatars,
          "lastMessageText" to cleanText,
          "lastSenderId" to uid,
          "lastTrackTitle" to (attachedTrack?.title?.take(160) ?: ""),
          "lastMessageAtMillis" to nowMs,
          "lastReadAtBy.$uid" to nowMs,
          "updatedAt" to FieldValue.serverTimestamp()
        )
      val chatCreatePayload =
        mutableMapOf<String, Any>(
          "chatId" to chatId,
          "participantIds" to participants,
          "participantNames" to threadNames,
          "participantHandles" to threadHandles,
          "participantAvatars" to threadAvatars,
          "lastMessageText" to cleanText,
          "lastSenderId" to uid,
          "lastTrackTitle" to (attachedTrack?.title?.take(160) ?: ""),
          "lastMessageAtMillis" to nowMs,
          "lastReadAtBy" to mapOf(uid to nowMs),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )

      val msgPayload =
        mutableMapOf<String, Any>(
          "chatId" to chatId,
          "participantIds" to participants,
          "senderId" to uid,
          "senderName" to senderName.ifBlank { "Dinleyici" }.take(50),
          "senderHandle" to safeSenderHandle,
          "text" to cleanText,
          "messageType" to resolvedType.name,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
      if (safeSenderAvatar.isNotBlank()) msgPayload["senderAvatarUrl"] = safeSenderAvatar
      if (resolvedType == DirectMessageType.VOICE) {
        msgPayload["audioBase64"] = audioBase64.take(220_000)
        msgPayload["audioDurationMs"] = audioDurationMs.coerceIn(0L, 30_000L)
      }
      if (stickerId.isNotBlank()) {
        msgPayload["stickerId"] = stickerId.take(64)
      }
      if (storyId.isNotBlank()) {
        msgPayload["storyId"] = storyId.take(128)
      }
      if (storyOwnerId.isNotBlank()) {
        msgPayload["storyOwnerId"] = storyOwnerId.take(128)
      }
      if (storyOwnerName.isNotBlank()) {
        msgPayload["storyOwnerName"] = storyOwnerName.take(50)
      }
      if (storyTheme.isNotBlank()) {
        msgPayload["storyTheme"] = storyTheme.take(32)
      }
      if (storyNote.isNotBlank()) {
        msgPayload["storyNote"] = storyNote.take(140)
      }
      if (attachedTrack != null) {
        msgPayload["trackId"] = sanitizeFirestoreId(attachedTrack.trackId).take(128)
        msgPayload["trackTitle"] = attachedTrack.title.take(160)
        msgPayload["artistName"] = attachedTrack.artistName.take(120)
        msgPayload["albumArtUrl"] = attachedTrack.artworkUrl.take(500)
        msgPayload["youtubeVideoId"] = attachedTrack.youtubeVideoId.take(64)
        msgPayload["source"] = attachedTrack.source.name
      }

      withTimeout(8_500L) {
        if (existingChatSnap != null && existingChatSnap.exists()) {
          coroutineScope {
            val chatWriteJob =
              async {
                try {
                  chatRef.update(chatUpdatePayload).await()
                } catch (updateErr: FirebaseFirestoreException) {
                  if (updateErr.code == FirebaseFirestoreException.Code.NOT_FOUND) {
                    chatRef.set(chatCreatePayload).await()
                  } else {
                    throw updateErr
                  }
                }
              }
            val msgWriteJob =
              async {
                try {
                  msgRef.set(msgPayload).await()
                } catch (msgErr: FirebaseFirestoreException) {
                  if (msgErr.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    chatWriteJob.await()
                    msgRef.set(msgPayload).await()
                  } else {
                    throw msgErr
                  }
                }
              }
            chatWriteJob.await()
            msgWriteJob.await()
          }
        } else {
          try {
            chatRef.set(chatCreatePayload).await()
          } catch (createErr: FirebaseFirestoreException) {
            if (createErr.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
              // Race fallback: another client/device created the chat document concurrently
              val serverSnap = runCatching { chatRef.get(Source.SERVER).await() }.getOrNull()
              if (serverSnap != null && serverSnap.exists()) {
                chatRef.update(chatUpdatePayload).await()
              } else {
                throw createErr
              }
            } else {
              throw createErr
            }
          }
          msgRef.set(msgPayload).await()
        }
      }
      Result.success(chatId)
    } catch (e: TimeoutCancellationException) {
      val timeoutEx = IllegalStateException(
        "Mesaj sunucuya zamanında ulaşmadı (bağlantı veya bulut kotası gecikmesi). Tekrar dene.",
        e
      )
      handleFirestoreError(timeoutEx, OperationType.CREATE, path)
      Result.failure(timeoutEx)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (e is FirebaseFirestoreException &&
        e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED &&
        isBlockedByPeer(senderId, peerId)
      ) {
        return Result.failure(IllegalStateException("Bu kişi tarafından engellendiniz."))
      }
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteDirectChatThread(userId: String, chatId: String): Result<Unit> {
    val safeChatId = sanitizeFirestoreId(chatId)
    val path = "chats/$safeChatId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val chatRef = db.collection("chats").document(safeChatId)
      val msgsSnap =
        chatRef.collection("messages")
          .whereArrayContains("participantIds", uid)
          .limit(200)
          .get()
          .await()
      msgsSnap.documents.chunked(250).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { batch.delete(it.reference) }
        batch.commit().await()
      }
      chatRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteDirectMessage(
    userId: String,
    chatId: String,
    messageId: String
  ): Result<Unit> {
    val safeChatId = sanitizeFirestoreId(chatId)
    val safeMsgId = sanitizeFirestoreId(messageId)
    val path = "chats/$safeChatId/messages/$safeMsgId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val chatRef = db.collection("chats").document(safeChatId)
      chatRef.collection("messages").document(safeMsgId).delete().await()

      val remainingSnap =
        runCatching {
          chatRef.collection("messages")
            .whereArrayContains("participantIds", uid)
            .limit(40)
            .get()
            .await()
        }.getOrNull()

      if (remainingSnap != null) {
        val remainingMsgs =
          remainingSnap.toObjects(DirectChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        val newest = remainingMsgs.maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }
        runCatching {
          if (newest != null) {
            chatRef.update(
              mapOf(
                "lastMessageText" to newest.text.take(160),
                "lastSenderId" to newest.senderId,
                "lastTrackTitle" to newest.trackTitle.take(160),
                "lastMessageAtMillis" to (newest.createdAt?.toDate()?.time ?: System.currentTimeMillis()),
                "updatedAt" to FieldValue.serverTimestamp()
              )
            ).await()
          } else {
            chatRef.update(
              mapOf(
                "lastMessageText" to "",
                "lastSenderId" to "",
                "lastTrackTitle" to "",
                "updatedAt" to FieldValue.serverTimestamp()
              )
            ).await()
          }
        }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  // --- Favorites ---

  fun observeFavorites(userId: String): Flow<List<SavedTrack>> = flow {
    val path = "users/$userId/favorites"
    emitAll(
      db.collection("users").document(userId).collection("favorites")
        .snapshots()
        .map { snap ->
          snap.toObjects(SavedTrack::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  suspend fun toggleFavorite(
    userId: String,
    track: MusicTrack,
    currentlyFavorite: Boolean
  ): Result<Unit> {
    val safeTrackId = sanitizeFirestoreId(track.trackId)
    val path = "users/$userId/favorites/$safeTrackId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val ref = db.collection("users").document(userId).collection("favorites").document(safeTrackId)
      if (currentlyFavorite) {
        ref.delete().await()
      } else {
        ref.set(track.toFirestorePayload(safeTrackId)).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  // --- Customizable Playlists ---

  fun observePlaylists(userId: String): Flow<List<Playlist>> = flow {
    val path = "users/$userId/playlists"
    emitAll(
      db.collection("users").document(userId).collection("playlists")
        .snapshots()
        .map { snap ->
          snap.toObjects(Playlist::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  fun observePlaylistTracks(userId: String, playlistId: String): Flow<List<SavedTrack>> = flow {
    val safePlId = sanitizeFirestoreId(playlistId)
    val path = "users/$userId/playlists/$safePlId/tracks"
    emitAll(
      db.collection("users").document(userId).collection("playlists").document(safePlId)
        .collection("tracks")
        .snapshots()
        .map { snap ->
          snap.toObjects(SavedTrack::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  suspend fun createPlaylist(
    userId: String,
    title: String,
    description: String,
    accentColorHex: String,
    coverStyle: PlaylistCoverStyle,
    sharedPublic: Boolean
  ): Result<String> {
    val playlistId = sanitizeFirestoreId("pl_${UUID.randomUUID().toString().take(12)}")
    val path = "users/$userId/playlists/$playlistId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val cleanTitle = title.trim().ifBlank { "Yeni Çalma Listem" }.take(80)
      db.collection("users").document(userId).collection("playlists").document(playlistId)
        .set(
          mapOf(
            "userId" to userId,
            "title" to cleanTitle,
            "description" to description.trim().take(240),
            "accentColorHex" to accentColorHex.take(16).ifBlank { "#2979FF" },
            "coverStyle" to coverStyle.name,
            "sharedPublic" to sharedPublic,
            "trackCount" to 0L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
        .await()
      Result.success(playlistId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun addTrackToPlaylist(
    userId: String,
    playlistId: String,
    track: MusicTrack
  ): Result<Unit> {
    val safePlId = sanitizeFirestoreId(playlistId)
    val safeTrackId = sanitizeFirestoreId(track.trackId)
    val path = "users/$userId/playlists/$safePlId/tracks/$safeTrackId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val plRef = db.collection("users").document(userId).collection("playlists").document(safePlId)
      val trackRef = plRef.collection("tracks").document(safeTrackId)
      val alreadyExists = trackRef.get().await().exists()
      trackRef.set(track.toFirestorePayload(safeTrackId)).await()
      if (!alreadyExists) {
        plRef.update(
          mapOf(
            "trackCount" to FieldValue.increment(1L),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun removeTrackFromPlaylist(
    userId: String,
    playlistId: String,
    trackId: String
  ): Result<Unit> {
    val safePlId = sanitizeFirestoreId(playlistId)
    val safeTrackId = sanitizeFirestoreId(trackId)
    val path = "users/$userId/playlists/$safePlId/tracks/$safeTrackId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val plRef = db.collection("users").document(userId).collection("playlists").document(safePlId)
      val trackRef = plRef.collection("tracks").document(safeTrackId)
      val exists = trackRef.get().await().exists()
      trackRef.delete().await()
      if (exists) {
        val currentCount = plRef.get().await().getLong("trackCount") ?: 1L
        plRef.update(
          mapOf(
            "trackCount" to (currentCount - 1L).coerceAtLeast(0L),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun deletePlaylist(userId: String, playlistId: String): Result<Unit> {
    val safePlId = sanitizeFirestoreId(playlistId)
    val path = "users/$userId/playlists/$safePlId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val plRef = db.collection("users").document(userId).collection("playlists").document(safePlId)
      plRef.collection("tracks").get().await().documents.forEach { it.reference.delete().await() }
      plRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  // --- Followed Artists & Interactive Artist Fan Wall ---

  fun observeFollowedArtists(userId: String): Flow<List<FollowedArtist>> = flow {
    val path = "users/$userId/followed_artists"
    emitAll(
      db.collection("users").document(userId).collection("followed_artists")
        .snapshots()
        .map { snap ->
          snap.toObjects(FollowedArtist::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  suspend fun toggleFollowArtist(
    userId: String,
    artist: ArtistSummary,
    currentlyFollowing: Boolean
  ): Result<Unit> {
    val safeArtistId = sanitizeFirestoreId(artist.artistId)
    val path = "users/$userId/followed_artists/$safeArtistId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val ref = db.collection("users").document(userId).collection("followed_artists").document(safeArtistId)
      if (currentlyFollowing) {
        ref.delete().await()
      } else {
        ref.set(
          mapOf(
            "artistId" to safeArtistId,
            "name" to artist.name.ifBlank { "Sanatçı" }.take(120),
            "imageUrl" to artist.imageUrl.take(500),
            "genres" to artist.genres.take(6),
            "source" to artist.source.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  fun observeArtistFanPosts(userId: String, artistId: String): Flow<List<ArtistFanPost>> = flow {
    val safeArtistId = sanitizeFirestoreId(artistId)
    val path = "artists/$safeArtistId/fan_posts"
    emitAll(
      db.collection("artists").document(safeArtistId).collection("fan_posts")
        .whereEqualTo("artistId", safeArtistId)
        .snapshots()
        .map { snap ->
          snap.toObjects(ArtistFanPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  suspend fun postArtistFanMessage(
    userId: String,
    artistId: String,
    authorName: String,
    authorHandle: String,
    message: String,
    tag: FanPostTag
  ): Result<Unit> {
    val safeArtistId = sanitizeFirestoreId(artistId)
    val postId = sanitizeFirestoreId("post_${UUID.randomUUID().toString().take(12)}")
    val path = "artists/$safeArtistId/fan_posts/$postId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val cleanMsg = message.trim().take(280)
      require(cleanMsg.isNotEmpty()) { "Mesaj boş olamaz." }
      db.collection("artists").document(safeArtistId).collection("fan_posts").document(postId)
        .set(
          mapOf(
            "artistId" to safeArtistId,
            "userId" to userId,
            "authorName" to authorName.ifBlank { "Dinleyici" }.take(50),
            "authorHandle" to normalizeHandle(authorHandle, authorName),
            "message" to cleanMsg,
            "tag" to tag.name,
            "cheersCount" to 0L,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun cheerArtistFanPost(artistId: String, postId: String, currentCheers: Long): Result<Unit> {
    val safeArtistId = sanitizeFirestoreId(artistId)
    val safePostId = sanitizeFirestoreId(postId)
    val path = "artists/$safeArtistId/fan_posts/$safePostId"
    return try {
      requireUserId()
      db.collection("artists").document(safeArtistId).collection("fan_posts").document(safePostId)
        .update(
          mapOf(
            "cheersCount" to (currentCheers + 1L),
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  // --- Social Activity Feed ---

  fun observePublicActivityFeed(userId: String): Flow<List<ActivityFeedItem>> = flow {
    val path = "activity_feed"
    fun mapActivitySnapshot(snap: com.google.firebase.firestore.QuerySnapshot): List<ActivityFeedItem> =
      snap.documents.mapNotNull { doc ->
        runCatching {
          val item = doc.toObject(ActivityFeedItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          item?.copy(id = doc.id)
        }.getOrNull()
      }
        .filter { it.visibility.isBlank() || it.visibility == "PUBLIC" }
        .sortedByDescending { it.createdAt?.toDate()?.time ?: it.updatedAt?.toDate()?.time ?: 0L }

    val orderedFlow =
      db.collection("activity_feed")
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .limit(35)
        .snapshots(MetadataChanges.INCLUDE)
        .map(::mapActivitySnapshot)
    val fallbackFlow =
      db.collection("activity_feed")
        .limit(50)
        .snapshots(MetadataChanges.INCLUDE)
        .map(::mapActivitySnapshot)

    emitAll(
      orderedFlow
        .catch { err ->
          val ffe = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
          if (ffe?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
            Log.w("VizyonFirestoreRepo", "activity_feed ordered query precondition failed; using fallback query", ffe)
            emitAll(fallbackFlow)
          } else {
            throw err
          }
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  suspend fun publishActivity(
    userId: String,
    userName: String,
    userHandle: String,
    userAvatarUrl: String,
    actionType: ActivityActionType,
    track: MusicTrack,
    note: String,
    repostedFromName: String = "",
    repostedFromHandle: String = "",
    activityId: String = generateChronologicalDocId("act")
  ): Result<String> {
    val resolvedId = sanitizeFirestoreId(activityId).ifBlank { generateChronologicalDocId("act") }
    val path = "activity_feed/$resolvedId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val safeHandle = normalizeHandle(userHandle, userName)
      val safeTrackId = ensureValidRuleId(track.trackId, "trk", track.title)
      val safeArtistId = ensureValidRuleId(track.artistId, "art", track.artistName)
      val payload =
        mutableMapOf<String, Any>(
          "userId" to uid,
          "userName" to userName.ifBlank { "Vizyon Dinleyicisi" }.take(50),
          "userHandle" to safeHandle,
          "actionType" to actionType.name,
          "trackId" to safeTrackId,
          "trackTitle" to track.title.ifBlank { "Bilinmeyen Parça" }.take(160),
          "artistId" to safeArtistId,
          "artistName" to track.artistName.ifBlank { "Sanatçı" }.take(120),
          "albumArtUrl" to track.artworkUrl.take(500),
          "youtubeVideoId" to track.youtubeVideoId.take(64),
          "source" to track.source.name,
          "note" to note.trim().take(240),
          "visibility" to "PUBLIC",
          "likesCount" to 0L,
          "commentsCount" to 0L,
          "repostsCount" to 0L,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
      val safeAvatar = safeAvatarUrl(userAvatarUrl)
      if (safeAvatar.isNotBlank()) {
        payload["userAvatarUrl"] = safeAvatar
      }
      if (repostedFromName.isNotBlank()) {
        payload["repostedFromName"] = repostedFromName.take(50)
      }
      if (repostedFromHandle.isNotBlank()) {
        payload["repostedFromHandle"] = normalizeHandle(repostedFromHandle)
      }
      withTimeout(8_500L) {
        db.collection("activity_feed").document(resolvedId).set(payload).await()
      }
      Result.success(resolvedId)
    } catch (e: TimeoutCancellationException) {
      val timeoutEx = IllegalStateException(
        "Paylaşım sunucuya zamanında ulaşmadı. Bağlantını kontrol edip tekrar dene.",
        e
      )
      handleFirestoreError(timeoutEx, OperationType.CREATE, path)
      Result.failure(timeoutEx)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun toggleLikeActivityItem(
    activityId: String,
    userId: String,
    userName: String,
    userHandle: String,
    userAvatarUrl: String
  ): Result<Boolean> {
    val safeId = sanitizeFirestoreId(activityId)
    val path = "activity_feed/$safeId/likes/$userId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val safeHandle = normalizeHandle(userHandle, userName)
      val safeAvatar = safeAvatarUrl(userAvatarUrl)
      val parentRef = db.collection("activity_feed").document(safeId)
      val likeRef = parentRef.collection("likes").document(uid)

      val nowLiked =
        withTimeout(8_500L) {
          db.runTransaction { tx ->
            val parentSnap = tx.get(parentRef)
            val likeSnap = tx.get(likeRef)
            val curLikes = (parentSnap.getLong("likesCount") ?: 0L).coerceAtLeast(0L)
            if (likeSnap.exists()) {
              tx.delete(likeRef)
              if (parentSnap.exists()) {
                tx.update(
                  parentRef,
                  mapOf(
                    "likesCount" to (curLikes - 1L).coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                  )
                )
              }
              false
            } else {
              if (!parentSnap.exists()) {
                throw IllegalStateException("Bu paylaşım artık mevcut değil veya silinmiş.")
              }
              val likePayload =
                mutableMapOf<String, Any>(
                  "userId" to uid,
                  "displayName" to userName.ifBlank { "Vizyon Dinleyicisi" }.take(50),
                  "handle" to safeHandle,
                  "createdAt" to FieldValue.serverTimestamp(),
                  "updatedAt" to FieldValue.serverTimestamp()
                )
              if (safeAvatar.isNotBlank()) {
                likePayload["photoUrl"] = safeAvatar
              }
              tx.set(likeRef, likePayload)
              tx.update(
                parentRef,
                mapOf(
                  "likesCount" to (curLikes + 1L),
                  "updatedAt" to FieldValue.serverTimestamp()
                )
              )
              true
            }
          }.await()
        }

      Result.success(nowLiked)
    } catch (e: TimeoutCancellationException) {
      val timeoutEx = IllegalStateException("Beğeni işlemi zaman aşımına uğradı. Tekrar dene.", e)
      handleFirestoreError(timeoutEx, OperationType.WRITE, path)
      Result.failure(timeoutEx)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  fun observeActivityLikes(userId: String, activityId: String): Flow<List<ActivityLikeUser>> = flow {
    val safeId = sanitizeFirestoreId(activityId)
    val path = "activity_feed/$safeId/likes"
    emitAll(
      db.collection("activity_feed").document(safeId).collection("likes")
        .snapshots()
        .map { snap ->
          snap.toObjects(ActivityLikeUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  suspend fun fetchLikedActivityIds(userId: String, activityIds: List<String>): Set<String> =
    runCatching {
      val uid = requireUserId()
      if (uid != userId || activityIds.isEmpty()) return emptySet()
      val targets = activityIds.map(::sanitizeFirestoreId).filter { it.isNotBlank() }.distinct().take(35)
      coroutineScope {
        targets.map { actId ->
          async {
            val exists =
              runCatching {
                db.collection("activity_feed").document(actId)
                  .collection("likes").document(uid)
                  .get()
                  .await()
                  .exists()
              }.getOrDefault(false)
            if (exists) actId else null
          }
        }.awaitAll().filterNotNull().toSet()
      }
    }.getOrDefault(emptySet())

  fun observeActivityComments(userId: String, activityId: String): Flow<List<ActivityComment>> = flow {
    val safeId = sanitizeFirestoreId(activityId)
    val path = "activity_feed/$safeId/comments"
    emitAll(
      db.collection("activity_feed").document(safeId).collection("comments")
        .whereEqualTo("activityId", safeId)
        .snapshots()
        .map { snap ->
          snap.toObjects(ActivityComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedBy { it.createdAt ?: Timestamp(0, 0) }
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  suspend fun addActivityComment(
    activityId: String,
    userId: String,
    userName: String,
    userHandle: String,
    userAvatarUrl: String,
    text: String
  ): Result<Unit> {
    val safeActivityId = sanitizeFirestoreId(activityId)
    val commentId = generateChronologicalDocId("cmt")
    val path = "activity_feed/$safeActivityId/comments/$commentId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val cleanText = text.trim().take(280)
      require(cleanText.isNotEmpty()) { "Yorum boş olamaz." }
      val safeHandle = normalizeHandle(userHandle, userName)

      val parentRef = db.collection("activity_feed").document(safeActivityId)
      val commentRef = parentRef.collection("comments").document(commentId)
      val commentPayload =
        mutableMapOf<String, Any>(
          "activityId" to safeActivityId,
          "userId" to uid,
          "userName" to userName.ifBlank { "Vizyon Dinleyicisi" }.take(50),
          "userHandle" to safeHandle,
          "text" to cleanText,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
      val safeAvatar = safeAvatarUrl(userAvatarUrl)
      if (safeAvatar.isNotBlank()) {
        commentPayload["userAvatarUrl"] = safeAvatar
      }

      withTimeout(8_500L) {
        db.runTransaction { tx ->
          val snap = tx.get(parentRef)
          if (!snap.exists()) {
            throw IllegalStateException("Bu paylaşım artık mevcut değil veya silinmiş.")
          }
          val curCount = (snap.getLong("commentsCount") ?: 0L).coerceAtLeast(0L)
          tx.set(commentRef, commentPayload)
          tx.update(
            parentRef,
            mapOf(
              "commentsCount" to (curCount + 1L),
              "updatedAt" to FieldValue.serverTimestamp()
            )
          )
        }.await()
      }

      Result.success(Unit)
    } catch (e: TimeoutCancellationException) {
      val timeoutEx = IllegalStateException("Yorum zamanında gönderilemedi. Tekrar dene.", e)
      handleFirestoreError(timeoutEx, OperationType.CREATE, path)
      Result.failure(timeoutEx)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun repostActivityItem(
    original: ActivityFeedItem,
    userId: String,
    userName: String,
    userHandle: String,
    userAvatarUrl: String,
    quoteNote: String,
    activityId: String = generateChronologicalDocId("act")
  ): Result<String> {
    val safeOriginalId = sanitizeFirestoreId(original.id)
    val track =
      MusicTrack(
        trackId = original.trackId,
        title = original.trackTitle,
        artistId = original.artistId,
        artistName = original.artistName,
        artworkUrl = original.albumArtUrl,
        youtubeVideoId = original.youtubeVideoId,
        source = com.example.model.TrackSource.fromRaw(original.source),
        durationMs = 180_000L
      )
    val publishRes =
      publishActivity(
        userId = userId,
        userName = userName,
        userHandle = userHandle,
        userAvatarUrl = userAvatarUrl,
        actionType = ActivityActionType.REPOSTED_TRACK,
        track = track,
        note = quoteNote.trim().ifBlank { original.note },
        repostedFromName = original.userName.ifBlank { "Dinleyici" },
        repostedFromHandle = original.userHandle.ifBlank { "@vizyon" },
        activityId = activityId
      )
    val createdId = publishRes.getOrElse { return Result.failure(it) }

    val path = "activity_feed/$safeOriginalId"
    runCatching {
      withTimeout(5_000L) {
        val parentRef = db.collection("activity_feed").document(safeOriginalId)
        db.runTransaction { tx ->
          val snap = tx.get(parentRef)
          if (snap.exists()) {
            val curReposts = (snap.getLong("repostsCount") ?: 0L).coerceAtLeast(0L)
            tx.update(
              parentRef,
              mapOf(
                "repostsCount" to (curReposts + 1L),
                "updatedAt" to FieldValue.serverTimestamp()
              )
            )
          }
        }.await()
      }
    }.onFailure { err ->
      if (err is CancellationException && err !is TimeoutCancellationException) throw err
      Log.w("VizyonFirestoreRepo", "Repost counter increment failed for $path", err)
    }
    return Result.success(createdId)
  }

  suspend fun deleteActivityItem(userId: String, activityId: String): Result<Unit> {
    val safeId = sanitizeFirestoreId(activityId)
    val path = "activity_feed/$safeId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val docRef = db.collection("activity_feed").document(safeId)
      withTimeout(8_500L) {
        runCatching {
          deleteQueryInBatches(docRef.collection("comments").whereEqualTo("activityId", safeId))
        }
        runCatching {
          deleteQueryInBatches(docRef.collection("likes"))
        }
        docRef.delete().await()
      }
      Result.success(Unit)
    } catch (e: TimeoutCancellationException) {
      val timeoutEx = IllegalStateException("Silme işlemi zaman aşımına uğradı. Tekrar dene.", e)
      handleFirestoreError(timeoutEx, OperationType.DELETE, path)
      Result.failure(timeoutEx)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  // --- Public Music Stories (24h TTL) ---

  fun observePublicStories(userId: String): Flow<List<MusicStoryItem>> = flow {
    val path = "stories"
    fun mapStoriesSnapshot(snap: com.google.firebase.firestore.QuerySnapshot): List<MusicStoryItem> {
      val now = System.currentTimeMillis()
      return snap.documents.mapNotNull { doc ->
        runCatching {
          val item = doc.toObject(MusicStoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          item?.copy(id = doc.id)
        }.getOrNull()
      }
        .filter { it.visibility.isBlank() || it.visibility == "PUBLIC" }
        .filter { it.expiresAtMillis == 0L || it.expiresAtMillis > now }
        .sortedByDescending { it.createdAt?.toDate()?.time ?: it.updatedAt?.toDate()?.time ?: 0L }
    }

    val orderedFlow =
      db.collection("stories")
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .limit(35)
        .snapshots(MetadataChanges.INCLUDE)
        .map(::mapStoriesSnapshot)
    val fallbackFlow =
      db.collection("stories")
        .limit(50)
        .snapshots(MetadataChanges.INCLUDE)
        .map(::mapStoriesSnapshot)

    emitAll(
      orderedFlow
        .catch { err ->
          val ffe = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
          if (ffe?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
            Log.w("VizyonFirestoreRepo", "stories ordered query precondition failed; using fallback query", ffe)
            emitAll(fallbackFlow)
          } else {
            throw err
          }
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  suspend fun publishStory(
    userId: String,
    userName: String,
    userHandle: String,
    userAvatarUrl: String,
    track: MusicTrack,
    note: String,
    cardTheme: StoryCardTheme,
    storyId: String = generateChronologicalDocId("story")
  ): Result<String> {
    val resolvedId = sanitizeFirestoreId(storyId).ifBlank { generateChronologicalDocId("story") }
    val path = "stories/$resolvedId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val safeHandle = normalizeHandle(userHandle, userName)
      val safeTrackId = ensureValidRuleId(track.trackId, "trk", track.title)
      val safeArtistId = ensureValidRuleId(track.artistId, "art", track.artistName)
      val now = System.currentTimeMillis()
      val payload =
        mutableMapOf<String, Any>(
          "userId" to uid,
          "userName" to userName.ifBlank { "Vizyon Dinleyicisi" }.take(50),
          "userHandle" to safeHandle,
          "trackId" to safeTrackId,
          "trackTitle" to track.title.ifBlank { "Parça" }.take(160),
          "artistId" to safeArtistId,
          "artistName" to track.artistName.ifBlank { "Sanatçı" }.take(120),
          "albumArtUrl" to track.artworkUrl.take(500),
          "youtubeVideoId" to track.youtubeVideoId.take(64),
          "source" to track.source.name,
          "note" to note.trim().take(140),
          "cardTheme" to cardTheme.name,
          "visibility" to "PUBLIC",
          "expiresAtMillis" to (now + 86_400_000L),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
      val safeAvatar = safeAvatarUrl(userAvatarUrl)
      if (safeAvatar.isNotBlank()) {
        payload["userAvatarUrl"] = safeAvatar
      }
      withTimeout(8_500L) {
        db.collection("stories").document(resolvedId).set(payload).await()
      }

      // Asynchronously notify followers about the new music story
      db.collection("users").document(uid).collection("followers").limit(50).get()
        .addOnSuccessListener { followersSnap ->
          followersSnap.documents.forEach { doc ->
            val followerId = doc.id
            if (followerId.isNotBlank() && followerId != uid) {
              val notifId = sanitizeFirestoreId("notif_${UUID.randomUUID().toString().take(12)}")
              val notifPayload = mutableMapOf<String, Any>(
                "recipientId" to followerId,
                "senderId" to uid,
                "senderName" to userName.ifBlank { "Vizyon Dinleyicisi" }.take(50),
                "senderHandle" to safeHandle,
                "type" to NotificationType.STORY.name,
                "message" to "$userName yeni bir müzik hikayesi paylaştı",
                "trackId" to safeTrackId,
                "trackTitle" to track.title.ifBlank { "Parça" }.take(160),
                "targetType" to "STORY",
                "targetId" to resolvedId,
                "read" to false,
                "sent" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
              )
              if (safeAvatar.isNotBlank()) notifPayload["senderAvatarUrl"] = safeAvatar
              db.collection("users").document(followerId).collection("notifications").document(notifId)
                .set(notifPayload)
            }
          }
          FcmWorkerWakeHelper.pingWakeAsync()
        }

      Result.success(resolvedId)
    } catch (e: TimeoutCancellationException) {
      val timeoutEx = IllegalStateException("Hikaye zamanında gönderilemedi. Tekrar dene.", e)
      handleFirestoreError(timeoutEx, OperationType.CREATE, path)
      Result.failure(timeoutEx)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteStory(userId: String, storyId: String): Result<Unit> {
    val safeId = sanitizeFirestoreId(storyId)
    val path = "stories/$safeId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      withTimeout(8_500L) {
        db.collection("stories").document(safeId).delete().await()
      }
      Result.success(Unit)
    } catch (e: TimeoutCancellationException) {
      val timeoutEx = IllegalStateException("Hikaye silme zaman aşımına uğradı. Tekrar dene.", e)
      handleFirestoreError(timeoutEx, OperationType.DELETE, path)
      Result.failure(timeoutEx)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun toggleStoryLike(story: MusicStoryItem, userProfile: PublicProfile): Result<Boolean> {
    val safeStoryId = sanitizeFirestoreId(story.id)
    val path = "stories/$safeStoryId"
    return try {
      val uid = requireUserId()
      val storyRef = db.collection("stories").document(safeStoryId)
      val likeRef = storyRef.collection("likes").document(uid)
      val safeHandle = normalizeHandle(userProfile.handle, userProfile.displayName)
      val safeName = userProfile.displayName.ifBlank { "Vizyon Dinleyicisi" }.take(50)
      val safeAvatar = safeAvatarUrl(userProfile.photoUrl)

      val newLiked =
        db.runTransaction { tx ->
          val storySnap = tx.get(storyRef)
          val likeSnap = tx.get(likeRef)
          val curLikes = (storySnap.getLong("likesCount") ?: 0L).coerceAtLeast(0L)
          if (likeSnap.exists()) {
            tx.delete(likeRef)
            if (storySnap.exists()) {
              tx.update(
                storyRef,
                mapOf(
                  "likesCount" to (curLikes - 1L).coerceAtLeast(0L),
                  "updatedAt" to FieldValue.serverTimestamp()
                )
              )
            }
            false
          } else {
            val likeData = mutableMapOf<String, Any>(
              "userId" to uid,
              "displayName" to safeName,
              "handle" to safeHandle,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp()
            )
            if (safeAvatar.isNotBlank()) likeData["photoUrl"] = safeAvatar
            tx.set(likeRef, likeData)
            if (storySnap.exists()) {
              tx.update(
                storyRef,
                mapOf(
                  "likesCount" to (curLikes + 1L),
                  "updatedAt" to FieldValue.serverTimestamp()
                )
              )
            }
            true
          }
        }.await()

      if (newLiked && story.userId.isNotBlank() && story.userId != uid) {
        sendNotification(
          recipientUserId = story.userId,
          senderId = uid,
          senderName = safeName,
          senderHandle = safeHandle,
          senderAvatarUrl = safeAvatar,
          type = NotificationType.STORY_LIKE,
          message = "Müzik hikayeni beğendi ❤️",
          trackId = story.trackId,
          trackTitle = story.trackTitle,
          targetType = "STORY",
          targetId = safeStoryId
        )
      }
      Result.success(newLiked)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun fetchLikedStoryIds(userId: String, storyIds: List<String>): Set<String> =
    runCatching {
      val uid = requireUserId()
      if (uid != userId || storyIds.isEmpty()) return emptySet()
      val targets = storyIds.map(::sanitizeFirestoreId).filter { it.isNotBlank() }.distinct().take(35)
      coroutineScope {
        targets.map { sId ->
          async {
            val exists =
              runCatching {
                db.collection("stories").document(sId)
                  .collection("likes").document(uid)
                  .get()
                  .await()
                  .exists()
              }.getOrDefault(false)
            if (exists) sId else null
          }
        }.awaitAll().filterNotNull().toSet()
      }
    }.getOrDefault(emptySet())

  fun observeStoryLikes(storyId: String): Flow<List<StoryLikeUser>> {
    val safeStoryId = sanitizeFirestoreId(storyId)
    val path = "stories/$safeStoryId/likes"
    return flow {
      val snap = db.collection("stories").document(safeStoryId).collection("likes").get().await()
      val list = snap.toObjects(StoryLikeUser::class.java)
      emit(list)
    }.wrapFirestoreErrors("system", OperationType.LIST, path)
  }

  suspend fun toggleMessageReaction(chatId: String, messageId: String, emoji: String): Result<Boolean> {
    val safeChat = sanitizeFirestoreId(chatId)
    val safeMsg = sanitizeFirestoreId(messageId)
    val path = "chats/$safeChat/messages/$safeMsg"
    return try {
      val uid = requireUserId()
      val msgRef = db.collection("chats").document(safeChat).collection("messages").document(safeMsg)
      val added =
        db.runTransaction { tx ->
          val snap = tx.get(msgRef)
          if (!snap.exists()) throw IllegalStateException("Mesaj bulunamadı.")
          val currentReactions = (snap.get("reactions") as? Map<*, *>)
            ?.mapNotNull { (k, v) -> if (k is String && v is String) k to v else null }
            ?.toMap()
            ?.toMutableMap() ?: mutableMapOf()
          val didAdd: Boolean
          if (currentReactions[uid] == emoji) {
            currentReactions.remove(uid)
            didAdd = false
          } else {
            currentReactions[uid] = emoji.take(16)
            didAdd = true
          }
          tx.update(
            msgRef,
            mapOf(
              "reactions" to currentReactions,
              "updatedAt" to FieldValue.serverTimestamp()
            )
          )
          didAdd
        }.await()
      Result.success(added)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  // --- Notifications Inbox ---

  fun observeNotifications(userId: String): Flow<List<UserNotification>> = flow {
    val path = "users/$userId/notifications"
    val orderedFlow =
      db.collection("users").document(userId).collection("notifications")
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .limit(30)
        .snapshots()
        .map { snap ->
          snap.toObjects(UserNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
    val fallbackFlow =
      db.collection("users").document(userId).collection("notifications")
        .limit(30)
        .snapshots()
        .map { snap ->
          snap.toObjects(UserNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }
    emitAll(
      orderedFlow
        .catch { err ->
          val ffe = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
          if (ffe?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
            Log.w("VizyonFirestoreRepo", "notifications index missing; using unordered fallback query", ffe)
            emitAll(fallbackFlow)
          } else {
            throw err
          }
        }
        .wrapFirestoreErrors(userId, OperationType.LIST, path)
    )
  }

  suspend fun fetchLatestNotificationsOnce(
    userId: String,
    fromServerOnly: Boolean = false
  ): List<UserNotification> =
    runCatching {
      val uid = requireUserId()
      if (uid != userId) return emptyList()
      val notifColl = db.collection("users").document(userId).collection("notifications")
      val orderedQuery = notifColl.orderBy("createdAt", Query.Direction.DESCENDING).limit(30)
      val snap =
        try {
          if (fromServerOnly) {
            runCatching { orderedQuery.get(com.google.firebase.firestore.Source.SERVER).await() }
              .getOrElse { orderedQuery.get().await() }
          } else {
            orderedQuery.get().await()
          }
        } catch (e: Throwable) {
          val ffe = generateSequence(e) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
          if (ffe?.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
            notifColl.limit(30).get().await()
          } else {
            throw e
          }
        }
      snap.toObjects(UserNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }.getOrDefault(emptyList())

  suspend fun sendNotification(
    recipientUserId: String,
    senderId: String,
    senderName: String,
    senderHandle: String,
    senderAvatarUrl: String,
    type: NotificationType,
    trackId: String = "",
    trackTitle: String = "",
    message: String,
    targetType: String = "",
    targetId: String = "",
    documentIdOverride: String? = null
  ): Result<Unit> {
    val safeRecipient = sanitizeFirestoreId(recipientUserId)
    if (safeRecipient.isBlank()) return Result.success(Unit)
    val uid = try {
      requireUserId()
    } catch (e: Exception) {
      return Result.failure(e)
    }
    val deterministicDefault =
      when (type) {
        NotificationType.FOLLOW_REQUEST -> "follow_req_${sanitizeFirestoreId(uid)}_${safeRecipient}"
        NotificationType.MESSAGE_REQUEST -> "msg_req_${sanitizeFirestoreId(uid)}_${safeRecipient}"
        NotificationType.FOLLOW -> "follow_${sanitizeFirestoreId(uid)}_${safeRecipient}"
        else -> null
      }
    val rawNotifId = documentIdOverride?.takeIf { it.isNotBlank() } ?: deterministicDefault
    val notifId =
      sanitizeFirestoreId(rawNotifId ?: "notif_${UUID.randomUUID().toString().take(12)}").take(128)
    val path = "users/$safeRecipient/notifications/$notifId"
    return try {
      if (safeRecipient == uid || safeRecipient == senderId) {
        if (safeRecipient == uid) return Result.success(Unit)
      }
      if (isBlockedByPeer(uid, safeRecipient, preferCacheOnly = true)) {
        return Result.failure(IllegalStateException("Bu kişi tarafından engellendiniz."))
      }
      val cleanSenderName = senderName.trim().ifBlank { "Dinleyici" }.take(50)
      val safeHandle = normalizeHandle(senderHandle, cleanSenderName)
      val cleanMessage = message.trim().ifBlank { type.label }.take(240)
      val payload =
        mutableMapOf<String, Any>(
          "recipientId" to safeRecipient,
          "senderId" to uid,
          "senderName" to cleanSenderName,
          "senderHandle" to safeHandle,
          "type" to type.name,
          "message" to cleanMessage,
          "read" to false,
          "sent" to false,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp()
        )
      val safeAvatar = safeAvatarUrl(senderAvatarUrl)
      if (safeAvatar.isNotBlank()) {
        payload["senderAvatarUrl"] = safeAvatar
      }
      val cleanTrackId = sanitizeFirestoreId(trackId).take(128)
      if (cleanTrackId.isNotBlank()) {
        payload["trackId"] = cleanTrackId
      }
      val cleanTrackTitle = trackTitle.trim().take(160)
      if (cleanTrackTitle.isNotBlank()) {
        payload["trackTitle"] = cleanTrackTitle
      }
      val cleanTargetType = targetType.trim().take(40)
      if (cleanTargetType.isNotBlank()) {
        payload["targetType"] = cleanTargetType
      }
      val cleanTargetId = sanitizeFirestoreId(targetId).take(128)
      if (cleanTargetId.isNotBlank()) {
        payload["targetId"] = cleanTargetId
      }
      val notifRef = db.collection("users").document(safeRecipient).collection("notifications").document(notifId)
      if (!rawNotifId.isNullOrBlank()) {
        runCatching { notifRef.delete().await() }
      }
      var lastWriteError: Exception? = null
      for (attempt in 0 until 3) {
        try {
          withTimeout(6_000L) {
            notifRef.set(payload).await()
          }
          lastWriteError = null
          break
        } catch (err: TimeoutCancellationException) {
          lastWriteError = IllegalStateException("Bildirim yazma zaman aşımı", err)
          break
        } catch (err: Exception) {
          if (err is CancellationException) throw err
          val fsCode = (err as? FirebaseFirestoreException)?.code
          if (fsCode == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
            fsCode == FirebaseFirestoreException.Code.INVALID_ARGUMENT ||
            isFirestoreQuotaExceeded(err)
          ) {
            throw err
          }
          lastWriteError = err
          if (attempt < 2) {
            kotlinx.coroutines.delay(400L * (attempt + 1))
          }
        }
      }
      if (lastWriteError != null) throw lastWriteError
      FcmWorkerWakeHelper.pingWakeAsync()
      Result.success(Unit)
    } catch (e: TimeoutCancellationException) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun markNotificationRead(userId: String, notificationId: String): Result<Unit> {
    val safeId = sanitizeFirestoreId(notificationId)
    val path = "users/$userId/notifications/$safeId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      db.collection("users").document(userId).collection("notifications").document(safeId)
        .update(
          mapOf(
            "read" to true,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun markAllNotificationsRead(userId: String, notificationIds: List<String>): Result<Unit> {
    if (notificationIds.isEmpty()) return Result.success(Unit)
    val path = "users/$userId/notifications"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val batch = db.batch()
      notificationIds.take(40).forEach { rawId ->
        val safeId = sanitizeFirestoreId(rawId)
        val ref = db.collection("users").document(userId).collection("notifications").document(safeId)
        batch.update(
          ref,
          mapOf(
            "read" to true,
            "updatedAt" to FieldValue.serverTimestamp()
          )
        )
      }
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun markNotificationsFromSenderRead(userId: String, senderId: String): Result<Int> {
    val safeSenderId = sanitizeFirestoreId(senderId)
    if (safeSenderId.isBlank() || safeSenderId == "vizyon_channel_probe") return Result.success(0)
    val path = "users/$userId/notifications"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val notifCollection = db.collection("users").document(userId).collection("notifications")
      val unreadSnap =
        notifCollection
          .whereEqualTo("read", false)
          .limit(60)
          .get()
          .await()
      val matchingRefs =
        unreadSnap.documents.filter { doc ->
          val docSender = sanitizeFirestoreId(doc.getString("senderId").orEmpty())
          val docTargetId = sanitizeFirestoreId(doc.getString("targetId").orEmpty())
          val docTargetType = doc.getString("targetType").orEmpty()
          docSender == safeSenderId || (docTargetType.equals("CHAT", ignoreCase = true) && docTargetId == safeSenderId)
        }.map { it.reference }
      if (matchingRefs.isEmpty()) return Result.success(0)
      matchingRefs.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { ref ->
          batch.update(
            ref,
            mapOf(
              "read" to true,
              "updatedAt" to FieldValue.serverTimestamp()
            )
          )
        }
        batch.commit().await()
      }
      Result.success(matchingRefs.size)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteNotification(userId: String, notificationId: String): Result<Unit> {
    val safeId = sanitizeFirestoreId(notificationId)
    val path = "users/$userId/notifications/$safeId"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      db.collection("users").document(userId).collection("notifications").document(safeId)
        .delete()
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun clearAllNotifications(userId: String, notificationIds: List<String>): Result<Unit> {
    val path = "users/$userId/notifications"
    return try {
      val uid = requireUserId()
      check(uid == userId)
      val notifCollection = db.collection("users").document(userId).collection("notifications")
      val fetchedIds =
        runCatching { notifCollection.limit(200).get().await().documents.map { it.id } }
          .getOrDefault(emptyList())
      val targetIds =
        (notificationIds.map { sanitizeFirestoreId(it) } + fetchedIds)
          .filter { it.isNotBlank() }
          .distinct()
      if (targetIds.isEmpty()) return Result.success(Unit)
      targetIds.chunked(400).forEach { chunk ->
        val batch = db.batch()
        chunk.forEach { safeId ->
          batch.delete(notifCollection.document(safeId))
        }
        batch.commit().await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  private fun MusicTrack.toFirestorePayload(safeTrackId: String): Map<String, Any> =
    mapOf(
      "trackId" to safeTrackId,
      "title" to title.ifBlank { "Parça" }.take(160),
      "artistId" to sanitizeFirestoreId(artistId).take(128),
      "artistName" to artistName.ifBlank { "Sanatçı" }.take(120),
      "albumName" to albumName.take(140),
      "artworkUrl" to artworkUrl.take(500),
      "youtubeVideoId" to youtubeVideoId.take(64),
      "durationMs" to durationMs.coerceAtLeast(0L),
      "source" to source.name,
      "createdAt" to FieldValue.serverTimestamp(),
      "updatedAt" to FieldValue.serverTimestamp()
    )
}
