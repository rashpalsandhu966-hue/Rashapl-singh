package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VisionPilotRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        private val VALID_LOCALES = setOf("en-IN", "hi-IN", "en-US")
        private val VALID_STATUSES = setOf("completed", "stopped", "error")
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun observeWorkflows(userId: String): Flow<List<SavedWorkflow>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user workflow query." }
        val path = "users/$uid/workflows"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("workflows")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedWorkflow::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRuns(userId: String): Flow<List<AgentRunRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user run query." }
        val path = "users/$uid/runs"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("runs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AgentRunRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveWorkflow(
        userId: String,
        title: String,
        command: String,
        voiceLocale: String
    ): Result<Unit> {
        var docPath = "users/$userId/workflows"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val cleanTitle = title.trim().take(80)
            val cleanCommand = command.trim().take(500)
            require(cleanTitle.isNotEmpty()) { "Workflow title must not be empty." }
            require(cleanCommand.isNotEmpty()) { "Workflow command must not be empty." }
            val safeLocale = if (voiceLocale in VALID_LOCALES) voiceLocale else "en-IN"

            val docRef = db.collection("users").document(uid).collection("workflows").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "command" to cleanCommand,
                "voiceLocale" to safeLocale,
                "runCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun incrementWorkflowRunCount(userId: String, workflowId: String): Result<Unit> {
        var docPath = "users/$userId/workflows/$workflowId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user update." }
            require(workflowId.isNotBlank()) { "Workflow ID must not be blank." }

            val docRef = db.collection("users").document(uid)
                .collection("workflows").document(workflowId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "runCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteWorkflow(userId: String, workflowId: String): Result<Unit> {
        var docPath = "users/$userId/workflows/$workflowId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            require(workflowId.isNotBlank()) { "Workflow ID must not be blank." }

            val docRef = db.collection("users").document(uid)
                .collection("workflows").document(workflowId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveRunRecord(
        userId: String,
        command: String,
        status: String,
        stepCount: Int,
        modelUsed: String,
        summary: String
    ): Result<Unit> {
        var docPath = "users/$userId/runs"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val cleanCommand = command.trim().take(500)
            require(cleanCommand.isNotEmpty()) { "Command must not be empty." }
            val safeStatus = if (status in VALID_STATUSES) status else "completed"
            val safeSteps = stepCount.coerceIn(0, 30).toLong()
            val safeModel = modelUsed.trim().take(64)
            val safeSummary = summary.trim().take(600)

            val docRef = db.collection("users").document(uid).collection("runs").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "command" to cleanCommand,
                "status" to safeStatus,
                "stepCount" to safeSteps,
                "modelUsed" to safeModel,
                "summary" to safeSummary,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRunRecord(userId: String, runId: String): Result<Unit> {
        var docPath = "users/$userId/runs/$runId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            require(runId.isNotBlank()) { "Run ID must not be blank." }

            val docRef = db.collection("users").document(uid)
                .collection("runs").document(runId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
