package com.example.data

import android.content.Context
import com.example.R
import com.example.domain.engine.NicknameStylizerEngine
import com.example.domain.model.CloudStyleTemplate
import com.example.domain.model.CloudUserPreferences
import com.example.domain.model.GameProfile
import com.example.domain.model.GeneratedStyleItem
import com.example.domain.model.MAX_PINNED_CLIPBOARD
import com.example.domain.model.MAX_SESSION_HISTORY
import com.example.domain.model.OverlayEffect
import com.example.domain.model.SavedNickname
import com.example.domain.model.SessionHistoryEntry
import com.example.domain.model.StyleVibeCategory
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.UUID

sealed interface CloudStreamState<out T> {
    data object Loading : CloudStreamState<Nothing>
    data class Success<T>(val data: T) : CloudStreamState<T>
    data class Error(val message: String) : CloudStreamState<Nothing>
}

class CloudStyleRepository(context: Context) {

    private val appContext = context.applicationContext
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(
        appContext.getString(R.string.firestore_database_id)
    )
    private val auth = Firebase.auth

    companion object {
        const val CURRENT_TEMPLATE_SEED_VERSION = 2
        private const val MAX_FAVORITES = 40
        private const val MAX_CLIPBOARD_HISTORY = 20
    }

    private fun requireUid(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in to access cloud styles.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun templatesCol(uid: String) = userDoc(uid).collection("style_templates")
    private fun favoritesCol(uid: String) = userDoc(uid).collection("favorites")
    private fun historyCol(uid: String) = userDoc(uid).collection("clipboard_history")
    private fun pinnedCol(uid: String) = userDoc(uid).collection("pinned_clipboard")
    private fun sessionCol(uid: String) = userDoc(uid).collection("session_history")
    private fun settingsDoc(uid: String) = userDoc(uid).collection("preferences").document("settings")

    private fun stableKeyForText(styledText: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(styledText.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(40)
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? {
        return generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
    }

    fun observeStyleTemplates(uid: String): Flow<CloudStreamState<List<CloudStyleTemplate>>> {
        val path = "users/$uid/style_templates"
        return templatesCol(uid)
            .orderBy("sortOrder", Query.Direction.ASCENDING)
            .snapshots(MetadataChanges.EXCLUDE)
            .map<_, CloudStreamState<List<CloudStyleTemplate>>> { snapshot ->
                val list = snapshot.documents.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(
                            CloudStyleTemplate::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }.getOrNull()
                }
                CloudStreamState.Success(list)
            }
            .catch { error ->
                val fsEx = unwrapFirestoreError(error)
                if (error is CancellationException && fsEx == null) throw error
                handleFirestoreError(fsEx ?: error, OperationType.LIST, path)
                emit(CloudStreamState.Error((fsEx ?: error).localizedMessage ?: "Failed to sync cloud templates"))
            }
    }

    fun observePreferences(uid: String): Flow<CloudUserPreferences> {
        val path = "users/$uid/preferences/settings"
        return settingsDoc(uid)
            .snapshots(MetadataChanges.EXCLUDE)
            .map { doc ->
                if (!doc.exists()) {
                    CloudUserPreferences(userId = uid)
                } else {
                    doc.toObject(
                        CloudUserPreferences::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ) ?: CloudUserPreferences(userId = uid)
                }
            }
            .catch { error ->
                val fsEx = unwrapFirestoreError(error)
                if (error is CancellationException && fsEx == null) throw error
                handleFirestoreError(fsEx ?: error, OperationType.GET, path)
                emit(CloudUserPreferences(userId = uid))
            }
    }

    fun observeFavorites(uid: String): Flow<List<SavedNickname>> {
        val path = "users/$uid/favorites"
        return favoritesCol(uid)
            .orderBy("timestampMillis", Query.Direction.DESCENDING)
            .snapshots(MetadataChanges.EXCLUDE)
            .map { snap -> snap.documents.mapNotNull(::docToSavedNickname) }
            .catch { error ->
                val fsEx = unwrapFirestoreError(error)
                if (error is CancellationException && fsEx == null) throw error
                handleFirestoreError(fsEx ?: error, OperationType.LIST, path)
                emit(emptyList())
            }
    }

    fun observeClipboardHistory(uid: String): Flow<List<SavedNickname>> {
        val path = "users/$uid/clipboard_history"
        return historyCol(uid)
            .orderBy("timestampMillis", Query.Direction.DESCENDING)
            .snapshots(MetadataChanges.EXCLUDE)
            .map { snap -> snap.documents.mapNotNull(::docToSavedNickname).take(MAX_CLIPBOARD_HISTORY) }
            .catch { error ->
                val fsEx = unwrapFirestoreError(error)
                if (error is CancellationException && fsEx == null) throw error
                handleFirestoreError(fsEx ?: error, OperationType.LIST, path)
                emit(emptyList())
            }
    }

    fun observePinnedClipboard(uid: String): Flow<List<SavedNickname>> {
        val path = "users/$uid/pinned_clipboard"
        return pinnedCol(uid)
            .orderBy("timestampMillis", Query.Direction.DESCENDING)
            .snapshots(MetadataChanges.EXCLUDE)
            .map { snap -> snap.documents.mapNotNull(::docToSavedNickname).take(MAX_PINNED_CLIPBOARD) }
            .catch { error ->
                val fsEx = unwrapFirestoreError(error)
                if (error is CancellationException && fsEx == null) throw error
                handleFirestoreError(fsEx ?: error, OperationType.LIST, path)
                emit(emptyList())
            }
    }

    fun observeSessionHistory(uid: String): Flow<List<SessionHistoryEntry>> {
        val path = "users/$uid/session_history"
        return sessionCol(uid)
            .orderBy("timestampMillis", Query.Direction.DESCENDING)
            .snapshots(MetadataChanges.EXCLUDE)
            .map { snap ->
                snap.documents.mapNotNull(::docToSessionEntry).take(MAX_SESSION_HISTORY)
            }
            .catch { error ->
                val fsEx = unwrapFirestoreError(error)
                if (error is CancellationException && fsEx == null) throw error
                handleFirestoreError(fsEx ?: error, OperationType.LIST, path)
                emit(emptyList())
            }
    }

    private fun docToSavedNickname(doc: DocumentSnapshot): SavedNickname? {
        val data = doc.data ?: return null
        val styledText = (data["styledText"] as? String).orEmpty()
        if (styledText.isBlank()) return null
        return SavedNickname(
            id = doc.id,
            styledText = styledText,
            rawInput = (data["rawInput"] as? String).orEmpty(),
            styleTag = (data["styleTag"] as? String).orEmpty(),
            timestampMillis = (data["timestampMillis"] as? Number)?.toLong() ?: 0L
        )
    }

    private fun docToSessionEntry(doc: DocumentSnapshot): SessionHistoryEntry? {
        val data = doc.data ?: return null
        val styledText = (data["styledText"] as? String).orEmpty()
        if (styledText.isBlank()) return null
        val rawInput = (data["rawInput"] as? String).orEmpty()
        val styleTag = (data["styleTag"] as? String).orEmpty()
        val source = (data["source"] as? String).orEmpty()
        val fontStyleId = (data["fontStyleId"] as? String).orEmpty()
        val leftFrame = (data["leftFrame"] as? String).orEmpty()
        val rightFrame = (data["rightFrame"] as? String).orEmpty()
        val divider = (data["divider"] as? String).orEmpty()
        val overlayId = (data["overlayId"] as? String).orEmpty()
        val timestampMillis = (data["timestampMillis"] as? Number)?.toLong() ?: 0L

        val restoredItem = if (fontStyleId.isNotBlank()) {
            val compat = NicknameStylizerEngine.checkCompatibility(
                text = styledText,
                game = GameProfile.FREE_FIRE,
                isFilterActive = false
            )
            GeneratedStyleItem(
                id = doc.id,
                presetTitle = styleTag,
                styledText = styledText,
                fontStyleId = fontStyleId,
                leftFrame = leftFrame,
                rightFrame = rightFrame,
                divider = divider,
                overlay = OverlayEffect.fromId(overlayId),
                category = StyleVibeCategory.SIGNATURE,
                utf16Length = compat.utf16Length,
                graphemeLength = compat.graphemeLength,
                compatibility = compat
            )
        } else {
            null
        }

        return SessionHistoryEntry(
            id = doc.id,
            styledText = styledText,
            rawInput = rawInput,
            styleTag = styleTag,
            source = source,
            timestampMillis = timestampMillis,
            styleItem = restoredItem
        )
    }

    suspend fun ensureCloudCatalogSeeded(): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireUid() }.getOrElse { return@withContext Result.failure(it) }
        val settingsPath = "users/$uid/preferences/settings"
        val templatesPath = "users/$uid/style_templates"
        try {
            val settingsSnap = settingsDoc(uid).get().await()
            val seededVersion = if (settingsSnap.exists()) {
                (settingsSnap.get("templatesSeededVersion") as? Number)?.toInt() ?: 0
            } else {
                0
            }

            val existingTemplatesSnap = templatesCol(uid).get().await()
            val existingIds = existingTemplatesSnap.documents.map { it.id }.toSet()

            val seedsToInsert = NicknameStylizerEngine.starterTemplateSeeds.filter { seed ->
                seed.id !in existingIds
            }

            if (seedsToInsert.isNotEmpty()) {
                val chunks = seedsToInsert.chunked(400)
                for (chunk in chunks) {
                    val batch = db.batch()
                    for (seed in chunk) {
                        batch.set(templatesCol(uid).document(seed.id), seed.toCreateMap(uid))
                    }
                    batch.commit().await()
                }
            }

            if (!settingsSnap.exists()) {
                val initialPrefs = mapOf(
                    "userId" to uid,
                    "smartSplitEnabled" to true,
                    "gameFilterEnabled" to false,
                    "selectedGameId" to GameProfile.FREE_FIRE.id,
                    "darkThemeEnabled" to true,
                    "clanTag" to "",
                    "templatesSeededVersion" to CURRENT_TEMPLATE_SEED_VERSION,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                settingsDoc(uid).set(initialPrefs).await()
            } else if (seededVersion < CURRENT_TEMPLATE_SEED_VERSION) {
                settingsDoc(uid).update(
                    mapOf(
                        "templatesSeededVersion" to CURRENT_TEMPLATE_SEED_VERSION,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "$templatesPath / $settingsPath")
            Result.failure(e)
        }
    }

    suspend fun submitStyleTemplate(template: CloudStyleTemplate): Result<String> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireUid() }.getOrElse { return@withContext Result.failure(it) }
        val docId = template.id.takeIf { it.isNotBlank() && !it.contains('/') && !it.contains('\\') }
            ?: "${template.templateSource.id}_${UUID.randomUUID().toString().take(12)}"
        val path = "users/$uid/style_templates/$docId"
        try {
            templatesCol(uid).document(docId).set(template.toCreateMap(uid)).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStyleTemplate(templateId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireUid() }.getOrElse { return@withContext Result.failure(it) }
        val path = "users/$uid/style_templates/$templateId"
        try {
            templatesCol(uid).document(templateId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleFavorite(item: SavedNickname): Result<Boolean> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireUid() }.getOrElse { return@withContext Result.failure(it) }
        val cleanText = item.styledText.trim().take(120)
        if (cleanText.isEmpty()) return@withContext Result.success(false)
        val docId = stableKeyForText(cleanText)
        val path = "users/$uid/favorites/$docId"
        try {
            val docRef = favoritesCol(uid).document(docId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.delete().await()
                Result.success(false)
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "styledText" to cleanText,
                    "rawInput" to item.rawInput.trim().ifBlank { "Stargazer" }.take(60),
                    "styleTag" to item.styleTag.trim().ifBlank { "Custom" }.take(80),
                    "timestampMillis" to System.currentTimeMillis().coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                trimOldDocs(favoritesCol(uid), MAX_FAVORITES)
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFavorite(styledText: String): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireUid() }.getOrElse { return@withContext Result.failure(it) }
        val cleanText = styledText.trim().take(120)
        if (cleanText.isEmpty()) return@withContext Result.success(Unit)
        val docId = stableKeyForText(cleanText)
        val path = "users/$uid/favorites/$docId"
        try {
            favoritesCol(uid).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun addToClipboardHistory(item: SavedNickname): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireUid() }.getOrElse { return@withContext Result.failure(it) }
        val cleanText = item.styledText.trim().take(120)
        if (cleanText.isEmpty()) return@withContext Result.success(Unit)
        val docId = stableKeyForText(cleanText)
        val path = "users/$uid/clipboard_history/$docId"
        try {
            val ref = historyCol(uid).document(docId)
            val snap = ref.get().await()
            val nowMs = System.currentTimeMillis().coerceAtLeast(0L)
            val tag = item.styleTag.trim().ifBlank { "Copied" }.take(80)
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "timestampMillis" to nowMs,
                        "styleTag" to tag
                    )
                ).await()
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "styledText" to cleanText,
                    "rawInput" to item.rawInput.trim().ifBlank { "Stargazer" }.take(60),
                    "styleTag" to tag,
                    "timestampMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                trimOldDocs(historyCol(uid), MAX_CLIPBOARD_HISTORY)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeFromClipboardHistory(styledText: String): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireUid() }.getOrElse { return@withContext Result.failure(it) }
        val cleanText = styledText.trim().take(120)
        if (cleanText.isEmpty()) return@withContext Result.success(Unit)
        val docId = stableKeyForText(cleanText)
        val path = "users/$uid/clipboard_history/$docId"
        try {
            historyCol(uid).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearClipboardHistory(): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireUid() }.getOrElse { return@withContext Result.failure(it) }
        val path = "users/$uid/clipboard_history"
        try {
            val snap = historyCol(uid).get().await()
            if (!snap.isEmpty) {
                val batch = db.batch()
                snap.documents.forEach { batch.delete(it.reference) }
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

    suspend fun togglePinnedClipboard(item: SavedNickname): Result<Boolean> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireUid() }.getOrElse { return@withContext Result.failure(it) }
        val cleanText = item.styledText.trim().take(120)
        if (cleanText.isEmpty()) return@withContext Result.success(false)
        val docId = stableKeyForText(cleanText)
        val path = "users/$uid/pinned_clipboard/$docId"
        try {
            val ref = pinnedCol(uid).document(docId)
            val snap = ref.get().await()
            if (snap.exists()) {
                ref.delete().await()
                Result.success(false)
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "styledText" to cleanText,
                    "rawInput" to item.rawInput.trim().ifBlank { "Stargazer" }.take(60),
                    "styleTag" to item.styleTag.trim().ifBlank { "Pinned" }.take(80),
                    "timestampMillis" to System.currentTimeMillis().coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                trimOldDocs(pinnedCol(uid), MAX_PINNED_CLIPBOARD)
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun addSessionEntry(entry: SessionHistoryEntry): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireUid() }.getOrElse { return@withContext Result.failure(it) }
        val cleanText = entry.styledText.trim().take(120)
        if (cleanText.isEmpty()) return@withContext Result.success(Unit)
        val docId = stableKeyForText(cleanText)
        val path = "users/$uid/session_history/$docId"
        try {
            val ref = sessionCol(uid).document(docId)
            val snap = ref.get().await()
            val nowMs = System.currentTimeMillis().coerceAtLeast(0L)
            val safeSource = entry.source.trim().ifBlank { "Session" }.take(32)
            if (snap.exists()) {
                ref.update(
                    mapOf(
                        "timestampMillis" to nowMs,
                        "source" to safeSource
                    )
                ).await()
            } else {
                val item = entry.styleItem
                val payload = mapOf(
                    "userId" to uid,
                    "styledText" to cleanText,
                    "rawInput" to entry.rawInput.trim().ifBlank { "Stargazer" }.take(60),
                    "styleTag" to entry.styleTag.trim().ifBlank { "Custom" }.take(80),
                    "source" to safeSource,
                    "fontStyleId" to (item?.fontStyleId ?: "").take(32),
                    "leftFrame" to (item?.leftFrame ?: "").take(16),
                    "rightFrame" to (item?.rightFrame ?: "").take(16),
                    "divider" to (item?.divider ?: "").take(12),
                    "overlayId" to (item?.overlay?.id ?: "").take(24),
                    "timestampMillis" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                trimOldDocs(sessionCol(uid), MAX_SESSION_HISTORY)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun clearSessionHistory(): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireUid() }.getOrElse { return@withContext Result.failure(it) }
        val path = "users/$uid/session_history"
        try {
            val snap = sessionCol(uid).get().await()
            if (!snap.isEmpty) {
                val batch = db.batch()
                snap.documents.forEach { batch.delete(it.reference) }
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

    suspend fun updatePreferenceFields(updates: Map<String, Any>): Result<Unit> = withContext(Dispatchers.IO) {
        val uid = runCatching { requireUid() }.getOrElse { return@withContext Result.failure(it) }
        val path = "users/$uid/preferences/settings"
        try {
            val ref = settingsDoc(uid)
            val snap = ref.get().await()
            if (!snap.exists()) {
                val defaults = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "smartSplitEnabled" to true,
                    "gameFilterEnabled" to false,
                    "selectedGameId" to GameProfile.FREE_FIRE.id,
                    "darkThemeEnabled" to true,
                    "clanTag" to "",
                    "templatesSeededVersion" to CURRENT_TEMPLATE_SEED_VERSION,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                defaults.putAll(updates)
                ref.set(defaults).await()
            } else {
                val mutable = updates.toMutableMap()
                mutable["updatedAt"] = FieldValue.serverTimestamp()
                ref.update(mutable).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun trimOldDocs(collection: com.google.firebase.firestore.CollectionReference, keepMax: Int) {
        val snap = collection.orderBy("timestampMillis", Query.Direction.DESCENDING).get().await()
        if (snap.size() > keepMax) {
            val batch = db.batch()
            snap.documents.drop(keepMax).forEach { batch.delete(it.reference) }
            batch.commit().await()
        }
    }
}
