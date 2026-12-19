package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.model.AuditChannel
import com.example.data.model.AuditStatus
import com.example.data.model.DEFAULT_NOVA_BACKEND_URL
import com.example.data.model.NovaAuditLog
import com.example.data.model.NovaMessage
import com.example.data.model.NovaProject
import com.example.data.model.ProjectPlatform
import com.example.data.model.ReasoningMode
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

class NovaWorkspaceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) {
            "User must be signed in with Google before accessing NOVA workspaces."
        }
        return uid
    }

    fun observeProjects(userId: String): Flow<List<NovaProject>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user query." }
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users").document(uid).collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        NovaProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMessages(userId: String, projectId: String): Flow<List<NovaMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId && projectId.isNotBlank()) { "Invalid project scope." }
        val path = "users/$uid/projects/$projectId/messages"
        emitAll(
            db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        NovaMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAuditLogs(userId: String, projectId: String): Flow<List<NovaAuditLog>> = flow {
        val uid = requireUserId()
        check(uid == userId && projectId.isNotBlank()) { "Invalid project scope." }
        val path = "users/$uid/projects/$projectId/audit_logs"
        emitAll(
            db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("audit_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        NovaAuditLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureDefaultProject(userId: String): Result<String> {
        var path = "users/$userId/projects"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch." }
            val existing = db.collection("users").document(uid).collection("projects")
                .limit(1)
                .get()
                .await()
            if (!existing.isEmpty) {
                return Result.success(existing.documents.first().id)
            }
            createProject(
                name = "NOVA Core Ecosystem",
                platform = ProjectPlatform.ROBLOX_STUDIO,
                description = "Unified workspace for NOVA Engine reasoning, NOVA CONNECT Studio operations, and NOVA MCP.",
                contextSummary = "Engine: nova-engine 2.1.0 | Targets: Roblox Studio (Luau), MCP Tools, Multi-Language Architecture.",
                backendUrl = DEFAULT_NOVA_BACKEND_URL,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun createProject(
        name: String,
        platform: ProjectPlatform,
        description: String,
        contextSummary: String,
        backendUrl: String = DEFAULT_NOVA_BACKEND_URL,
    ): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Project name must not be empty." }
            val cleanDesc = description.trim().take(400)
            val cleanContext = contextSummary.trim().take(4000)
            val cleanUrl = backendUrl.trim().ifBlank { DEFAULT_NOVA_BACKEND_URL }.take(300)

            val docRef = db.collection("users").document(uid).collection("projects").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "platform" to platform.name,
                "description" to cleanDesc,
                "contextSummary" to cleanContext,
                "backendUrl" to cleanUrl,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProjectContext(
        projectId: String,
        name: String,
        platform: ProjectPlatform,
        description: String,
        contextSummary: String,
        backendUrl: String,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID is required." }
            val cleanName = name.trim().take(80)
            require(cleanName.isNotEmpty()) { "Project name must not be empty." }

            val docRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "platform" to platform.name,
                    "description" to description.trim().take(400),
                    "contextSummary" to contextSummary.trim().take(4000),
                    "backendUrl" to backendUrl.trim().ifBlank { DEFAULT_NOVA_BACKEND_URL }.take(300),
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun renameProject(
        projectId: String,
        newName: String,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID is required." }
            val cleanName = newName.trim().take(80)
            require(cleanName.isNotEmpty()) { "Project name must not be empty." }

            val docRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "updatedAt" to FieldValue.serverTimestamp(),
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

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID is required." }
            val docRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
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

    suspend fun addMessage(
        projectId: String,
        role: String,
        mode: ReasoningMode,
        content: String,
        planSummary: String = "",
        codeSnippet: String = "",
        codeLanguage: String = "",
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/messages"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID is required." }
            val cleanContent = content.trim().take(20000)
            require(cleanContent.isNotEmpty()) { "Message content must not be empty." }
            val cleanRole = if (role in setOf("USER", "NOVA", "SYSTEM")) role else "NOVA"

            val docRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("messages").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to projectId,
                "role" to cleanRole,
                "mode" to mode.name,
                "content" to cleanContent,
                "planSummary" to planSummary.trim().take(4000),
                "codeSnippet" to codeSnippet.trim().take(20000),
                "codeLanguage" to codeLanguage.trim().take(40),
                "createdAt" to FieldValue.serverTimestamp(),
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

    suspend fun logAudit(
        projectId: String,
        channel: AuditChannel,
        action: String,
        target: String,
        status: AuditStatus,
        detail: String,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId/audit_logs"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID is required." }
            val cleanAction = action.trim().ifBlank { "operation" }.take(120)
            val docRef = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .collection("audit_logs").document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to projectId,
                "channel" to channel.name,
                "action" to cleanAction,
                "target" to target.trim().take(200),
                "status" to status.name,
                "detail" to detail.trim().take(2000),
                "createdAt" to FieldValue.serverTimestamp(),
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
}
