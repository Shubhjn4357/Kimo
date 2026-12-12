package com.kimo.core.cloud

import android.content.Context
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.kimo.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class CloudSyncStatus(
    val signedIn: Boolean = false,
    val userId: String? = null,
    val displayName: String? = null,
    val email: String? = null,
    val photoUrl: String? = null,
    val syncing: Boolean = false,
    val syncedTemplateCount: Int = 0,
    val syncedProjectCount: Int = 0,
    val syncedNoteCount: Int = 0,
    val lastSyncedAtMs: Long? = null,
    val lastError: String? = null
)

class CloudSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: error("User must be signed in with Google before cloud sync.")

    fun observeCustomTemplates(userId: String): Flow<List<CloudCustomTemplate>> {
        val path = "users/$userId/customTemplates"
        return db.collection("users").document(userId).collection("customTemplates")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudCustomTemplate::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                throw (firestoreError ?: error)
            }
    }

    fun observeBrandKits(userId: String): Flow<List<CloudBrandKit>> {
        val path = "users/$userId/brandKits"
        return db.collection("users").document(userId).collection("brandKits")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudBrandKit::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                throw (firestoreError ?: error)
            }
    }

    fun observeCreatorNotes(userId: String): Flow<List<CloudCreatorNote>> {
        val path = "users/$userId/creatorNotes"
        return db.collection("users").document(userId).collection("creatorNotes")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudCreatorNote::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                throw (firestoreError ?: error)
            }
    }

    fun observeProjectSummaries(userId: String): Flow<List<CloudProjectSummary>> {
        val path = "users/$userId/projectSummaries"
        return db.collection("users").document(userId).collection("projectSummaries")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    CloudProjectSummary::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
            }
            .catch { error ->
                val firestoreError = unwrapFirestoreException(error)
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                throw (firestoreError ?: error)
            }
    }

    suspend fun upsertCustomTemplate(template: CloudCustomTemplate): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docId = sanitizeFirestoreDocId(template.id, fallbackPrefix = "tpl")
        val path = "users/$uid/customTemplates/$docId"
        return try {
            val docRef = db.collection("users").document(uid)
                .collection("customTemplates").document(docId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(template.toUpdateMap()).await()
            } else {
                docRef.set(template.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomTemplate(templateId: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docId = sanitizeFirestoreDocId(templateId, fallbackPrefix = "tpl")
        val path = "users/$uid/customTemplates/$docId"
        return try {
            db.collection("users").document(uid)
                .collection("customTemplates").document(docId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertBrandKit(brandKit: CloudBrandKit): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docId = sanitizeFirestoreDocId(brandKit.id, fallbackPrefix = "brand")
        val path = "users/$uid/brandKits/$docId"
        return try {
            val docRef = db.collection("users").document(uid)
                .collection("brandKits").document(docId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(brandKit.toUpdateMap()).await()
            } else {
                docRef.set(brandKit.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertCreatorNote(note: CloudCreatorNote): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docId = sanitizeFirestoreDocId(note.id, fallbackPrefix = "note")
        val path = "users/$uid/creatorNotes/$docId"
        return try {
            val docRef = db.collection("users").document(uid)
                .collection("creatorNotes").document(docId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(note.toUpdateMap()).await()
            } else {
                docRef.set(note.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCreatorNote(noteId: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docId = sanitizeFirestoreDocId(noteId, fallbackPrefix = "note")
        val path = "users/$uid/creatorNotes/$docId"
        return try {
            db.collection("users").document(uid)
                .collection("creatorNotes").document(docId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertProjectSummary(summary: CloudProjectSummary): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docId = sanitizeFirestoreDocId(summary.id, fallbackPrefix = "proj")
        val path = "users/$uid/projectSummaries/$docId"
        return try {
            val docRef = db.collection("users").document(uid)
                .collection("projectSummaries").document(docId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(summary.toUpdateMap()).await()
            } else {
                docRef.set(summary.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProjectSummary(projectId: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val docId = sanitizeFirestoreDocId(projectId, fallbackPrefix = "proj")
        val path = "users/$uid/projectSummaries/$docId"
        return try {
            db.collection("users").document(uid)
                .collection("projectSummaries").document(docId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    companion object {
        fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? =
            generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
    }
}
