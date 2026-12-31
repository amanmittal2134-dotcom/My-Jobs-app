package com.example.data

import android.content.Context
import com.example.R
import com.example.security.DEFAULT_VERIFIED_OWNER_EMAIL
import com.example.security.VaultEnvelope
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
import java.util.UUID

class RelayDeskRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val user = auth.currentUser
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        require(user.uid.isNotBlank()) { "Authenticated user UID is blank." }
        return user.uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    /**
     * Live round-trip verification of Firebase Auth + named Firestore database connection.
     */
    suspend fun testFirebaseConnection(databaseId: String): Result<FirebaseHealthStatus> {
        val uid = auth.currentUser?.uid
        val docPath = "users/${uid ?: "unauthenticated"}/preferences/workspace"
        return try {
            val verifiedUid = requireUserId()
            val start = System.currentTimeMillis()
            val snap = userDoc(verifiedUid).collection("preferences").document("workspace").get().await()
            val latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            Result.success(
                FirebaseHealthStatus(
                    connected = true,
                    projectId = db.app.options.projectId.orEmpty(),
                    databaseId = databaseId,
                    signedInEmail = auth.currentUser?.email.orEmpty(),
                    userId = verifiedUid,
                    latencyMs = latencyMs,
                    preferencesSynced = snap.exists(),
                    checkedAtMs = System.currentTimeMillis(),
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    // --- 1. WORKSPACE PREFERENCES ---

    fun observePreferences(userId: String): Flow<WorkspacePreferences> = flow {
        val path = "users/$userId/preferences/workspace"
        emitAll(
            userDoc(userId).collection("preferences").document("workspace")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            WorkspacePreferences::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: WorkspacePreferences(userId = userId)
                    } else {
                        WorkspacePreferences(
                            userId = userId,
                            ownerEmail = auth.currentUser?.email ?: DEFAULT_VERIFIED_OWNER_EMAIL,
                            senderEmail = auth.currentUser?.email ?: "",
                        )
                    }
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun savePreferences(prefs: WorkspacePreferences): Result<Unit> {
        val uid = auth.currentUser?.uid
        val docPath = "users/${uid ?: "unauthenticated"}/preferences/workspace"
        return try {
            val verifiedUid = requireUserId()
            val ref = userDoc(verifiedUid).collection("preferences").document("workspace")
            val existing = ref.get().await()

            val sanitized = mapOf<String, Any?>(
                "ownerEmail" to prefs.ownerEmail.ifBlank { DEFAULT_VERIFIED_OWNER_EMAIL }.take(200),
                "darkTheme" to prefs.darkTheme,
                "themeMode" to com.example.ui.theme.ThemeMode.resolve(prefs.themeMode, prefs.darkTheme).key,
                "accentColor" to com.example.ui.theme.AccentOption.fromKey(prefs.accentColor).key,
                "uiStyle" to com.example.ui.theme.UiStyle.fromKey(prefs.uiStyle).key,
                "dynamicColor" to prefs.dynamicColor,
                "surfaceStyle" to com.example.ui.theme.SurfaceStyle.fromKey(prefs.surfaceStyle).key,
                "fontStyle" to com.example.ui.theme.AppFontStyle.fromKey(prefs.fontStyle).key,
                "fontScale" to prefs.fontScale.coerceIn(0.85, 1.30),
                "compactDensity" to prefs.compactDensity,
                "dailyGoal" to prefs.dailyGoal.coerceIn(1, 500),
                "cooldownMinutes" to prefs.cooldownMinutes.coerceIn(1, 60),
                "defaultSortOrder" to SortOption.fromRaw(prefs.defaultSortOrder).name,
                "defaultScrapeLimit" to prefs.defaultScrapeLimit.coerceIn(1, 200),
                "defaultGoogleCap" to prefs.defaultGoogleCap.coerceIn(0, 200),
                "defaultEmailsCap" to prefs.defaultEmailsCap.coerceIn(0, 500),
                "autoDraftAi" to prefs.autoDraftAi,
                "strictDuplicateGuard" to prefs.strictDuplicateGuard,
                "confirmBeforeSend" to prefs.confirmBeforeSend,
                "includeSocialLinks" to prefs.includeSocialLinks,
                "strictRelevanceFilter" to prefs.strictRelevanceFilter,
                "defaultDiscoveryMode" to com.example.engine.EmailDiscoveryMode.fromRaw(prefs.defaultDiscoveryMode).name,
                "linkedinPostsActorId" to prefs.linkedinPostsActorId.take(200),
                "linkedinJobsActorId" to prefs.linkedinJobsActorId.take(200),
                "naukriJobsActorId" to prefs.naukriJobsActorId.take(200),
                "indeedJobsActorId" to prefs.indeedJobsActorId.take(200),
                "googleSearchActorId" to prefs.googleSearchActorId.take(200),
                "zohoRegion" to ZohoRegion.fromCode(prefs.zohoRegion).code,
                "zohoClientId" to prefs.zohoClientId.take(200),
                "zohoAccountEmail" to prefs.zohoAccountEmail.take(200),
                "zohoAuthMode" to ZohoAuthMode.fromRaw(prefs.zohoAuthMode).name,
                "senderFullName" to prefs.senderFullName.take(150),
                "senderEmail" to prefs.senderEmail.take(200),
                "senderPhone" to prefs.senderPhone.take(60),
                "senderPortfolioUrl" to prefs.senderPortfolioUrl.take(300),
                "senderLinkedinUrl" to prefs.senderLinkedinUrl.take(300),
                "senderGithubUrl" to prefs.senderGithubUrl.take(300),
                "senderSignature" to prefs.senderSignature.take(1500),
                "defaultResumeId" to prefs.defaultResumeId.take(128),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }.mapValues { it.value!! }

            if (existing.exists()) {
                ref.update(sanitized).await()
            } else {
                val createMap = sanitized + mapOf(
                    "userId" to verifiedUid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                ref.set(createMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- 2. ENCRYPTED CROSS-DEVICE VAULT ---

    fun observeVault(userId: String): Flow<EncryptedVault?> = flow {
        val path = "users/$userId/vault/credentials"
        emitAll(
            userDoc(userId).collection("vault").document("credentials")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            EncryptedVault::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveEncryptedVault(envelope: VaultEnvelope, keyCount: Int): Result<Unit> {
        val uid = auth.currentUser?.uid
        val docPath = "users/${uid ?: "unauthenticated"}/vault/credentials"
        return try {
            val verifiedUid = requireUserId()
            val ref = userDoc(verifiedUid).collection("vault").document("credentials")
            val existing = ref.get().await()
            val common = mapOf<String, Any>(
                "version" to envelope.version.coerceIn(1, 10),
                "iterations" to envelope.iterations.coerceIn(100_000, 1_000_000),
                "saltB64" to envelope.saltB64,
                "ivB64" to envelope.ivB64,
                "ciphertextB64" to envelope.ciphertextB64,
                "keyCount" to keyCount.coerceIn(0, 100),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (existing.exists()) {
                ref.update(common).await()
            } else {
                ref.set(
                    common + mapOf(
                        "userId" to verifiedUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchEncryptedVault(): Result<EncryptedVault?> {
        val uid = auth.currentUser?.uid
        val docPath = "users/${uid ?: "unauthenticated"}/vault/credentials"
        return try {
            val verifiedUid = requireUserId()
            val snap = userDoc(verifiedUid).collection("vault").document("credentials").get().await()
            val vault = if (snap.exists()) {
                snap.toObject(EncryptedVault::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            Result.success(vault)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            Result.failure(e)
        }
    }

    // --- 3. JOB LEADS ---

    fun observeLeads(userId: String): Flow<List<JobLead>> = flow {
        val path = "users/$userId/leads"
        emitAll(
            userDoc(userId).collection("leads")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(JobLead::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun addLead(lead: JobLead): Result<String> {
        val uid = auth.currentUser?.uid
        val colPath = "users/${uid ?: "unauthenticated"}/leads"
        return try {
            val verifiedUid = requireUserId()
            val docId = "lead_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val ref = userDoc(verifiedUid).collection("leads").document(docId)
            val payload = mapOf<String, Any>(
                "userId" to verifiedUid,
                "jobTitle" to lead.jobTitle.ifBlank { "Untitled Role" }.take(300),
                "companyName" to lead.companyName.take(200),
                "normalizedCompany" to lead.normalizedCompany.take(200),
                "location" to lead.location.take(200),
                "experience" to lead.experience.take(100),
                "salaryText" to lead.salaryText.take(120),
                "jobUrl" to lead.jobUrl.take(1000),
                "contactName" to lead.contactName.take(150),
                "contactEmail" to lead.contactEmail.take(250),
                "contactPhone" to lead.contactPhone.take(40),
                "careerUrl" to lead.careerUrl.take(1000),
                "applicationLink" to lead.applicationLink.take(1000),
                "companyWebsite" to lead.companyWebsite.take(500),
                "emailValidationStatus" to lead.emailValidationStatus.take(60),
                "emailConfidenceScore" to lead.emailConfidenceScore.coerceIn(0, 100),
                "emailSourceUrl" to lead.emailSourceUrl.take(1000),
                "lastEmailCheckedAtMs" to lead.lastEmailCheckedAtMs.coerceAtLeast(0L),
                "discoveryFailed" to lead.discoveryFailed,
                "discoveryFailureReason" to lead.discoveryFailureReason.take(300),
                "manualContactEdited" to lead.manualContactEdited,
                "contactApprovalStatus" to com.example.engine.ApprovalStatus.fromRaw(lead.contactApprovalStatus).name,
                "applicationApprovalStatus" to com.example.engine.ApprovalStatus.fromRaw(lead.applicationApprovalStatus).name,
                "contactNeedsReview" to lead.contactNeedsReview,
                "contactReviewReason" to lead.contactReviewReason.take(300),
                "previousContactEmail" to lead.previousContactEmail.take(250),
                "lastValidationCheckedAtMs" to lead.lastValidationCheckedAtMs.coerceAtLeast(0L),
                "emailSourceField" to lead.emailSourceField.take(120),
                "aiMatchScore" to lead.aiMatchScore.coerceIn(0, 100),
                "detectedSkills" to lead.detectedSkills.take(25).map { it.take(60) },
                "jobDescription" to lead.jobDescription.take(15_000),
                "sourcePlatform" to JobSourcePlatform.fromRaw(lead.sourcePlatform).name,
                "emailSource" to EmailDiscoverySource.fromRaw(lead.emailSource).name,
                "status" to LeadStatus.fromRaw(lead.status).name,
                "draftSubject" to lead.draftSubject.take(300),
                "draftBody" to lead.draftBody.take(15_000),
                "sentMessageId" to lead.sentMessageId.take(300),
                "apifyRunId" to lead.apifyRunId.take(128),
                "stageNotes" to lead.stageNotes.take(1000),
                "stageHistory" to lead.stageHistory.ifEmpty {
                    listOf(
                        com.example.engine.KanbanCsvExporter.formatHistoryEntry(
                            stage = lead.kanbanStage,
                            status = lead.statusEnum,
                            detail = "Captured via ${lead.platformEnum.label}",
                        )
                    )
                }.takeLast(50),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, colPath)
            Result.failure(e)
        }
    }

    suspend fun updateLeadFields(leadId: String, fields: Map<String, Any>): Result<Unit> {
        val uid = auth.currentUser?.uid
        val docPath = "users/${uid ?: "unauthenticated"}/leads/$leadId"
        return try {
            val verifiedUid = requireUserId()
            require(leadId.isNotBlank()) { "Lead ID cannot be blank." }
            val safeFields = fields + ("updatedAt" to FieldValue.serverTimestamp())
            userDoc(verifiedUid).collection("leads").document(leadId).update(safeFields).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearAllLeads(): Result<Int> {
        val uid = auth.currentUser?.uid
        val colPath = "users/${uid ?: "unauthenticated"}/leads"
        return try {
            val verifiedUid = requireUserId()
            val docs = userDoc(verifiedUid).collection("leads").get().await().documents
            docs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(docs.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, colPath)
            Result.failure(e)
        }
    }

    // --- 4. COMPANY CONTACT CACHE ---

    fun observeCompanyCache(userId: String): Flow<List<CompanyContactCache>> = flow {
        val path = "users/$userId/company_cache"
        emitAll(
            userDoc(userId).collection("company_cache")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CompanyContactCache::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun upsertCompanyCache(
        companyName: String,
        normalizedCompany: String,
        contactEmail: String,
        careerUrl: String,
        emailSource: EmailDiscoverySource,
        incrementEmailed: Boolean = false,
        companyDomain: String = "",
        emailSourceUrl: String = "",
        confidenceScore: Int = 0,
        validationStatus: String = "",
        searchFailed: Boolean = false,
        failureReason: String = "",
        lastCheckedAtMs: Long = 0L,
        expiresAtMs: Long = 0L,
        failedAttempts: Long = 0L,
    ): Result<Unit> {
        val docId = sanitizeDocumentId(normalizedCompany)
        val uid = auth.currentUser?.uid
        val docPath = "users/${uid ?: "unauthenticated"}/company_cache/$docId"
        return try {
            val verifiedUid = requireUserId()
            val ref = userDoc(verifiedUid).collection("company_cache").document(docId)
            val existing = ref.get().await()
            val nowMs = if (lastCheckedAtMs > 0L) lastCheckedAtMs else System.currentTimeMillis()
            val foundUseful = contactEmail.isNotBlank() || careerUrl.isNotBlank()
            val effectiveExpiry = if (expiresAtMs > 0L) {
                expiresAtMs
            } else {
                com.example.engine.DiscoveryCachePolicy.computeExpiryMs(foundUseful, nowMs)
            }
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "companyName" to companyName.ifBlank { normalizedCompany }.take(200),
                    "emailSource" to emailSource.name,
                    "lastCheckedAtMs" to nowMs,
                    "expiresAtMs" to effectiveExpiry,
                    "searchFailed" to searchFailed,
                    "failureReason" to failureReason.take(300),
                    "failedAttempts" to failedAttempts.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (contactEmail.isNotBlank()) updates["contactEmail"] = contactEmail.take(250)
                if (careerUrl.isNotBlank()) updates["careerUrl"] = careerUrl.take(1000)
                if (companyDomain.isNotBlank()) updates["companyDomain"] = companyDomain.take(200)
                if (emailSourceUrl.isNotBlank()) updates["emailSourceUrl"] = emailSourceUrl.take(1000)
                if (confidenceScore > 0) updates["confidenceScore"] = confidenceScore.coerceIn(0, 100)
                if (validationStatus.isNotBlank()) updates["validationStatus"] = validationStatus.take(60)
                if (incrementEmailed) updates["emailedCount"] = FieldValue.increment(1L)
                ref.update(updates).await()
            } else {
                val payload = mapOf<String, Any>(
                    "userId" to verifiedUid,
                    "companyName" to companyName.ifBlank { normalizedCompany }.take(200),
                    "normalizedCompany" to normalizedCompany.take(200),
                    "contactEmail" to contactEmail.take(250),
                    "careerUrl" to careerUrl.take(1000),
                    "emailSource" to emailSource.name,
                    "emailedCount" to if (incrementEmailed) 1L else 0L,
                    "companyDomain" to companyDomain.take(200),
                    "emailSourceUrl" to emailSourceUrl.take(1000),
                    "confidenceScore" to confidenceScore.coerceIn(0, 100),
                    "validationStatus" to validationStatus.take(60),
                    "searchFailed" to searchFailed,
                    "failureReason" to failureReason.take(300),
                    "lastCheckedAtMs" to nowMs,
                    "expiresAtMs" to effectiveExpiry,
                    "failedAttempts" to failedAttempts.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    // --- 5. RESUME VAULT ---

    fun observeResumes(userId: String): Flow<List<ResumeRecord>> = flow {
        val path = "users/$userId/resumes"
        emitAll(
            userDoc(userId).collection("resumes")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ResumeRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun addResume(record: ResumeRecord): Result<String> {
        val uid = auth.currentUser?.uid
        val colPath = "users/${uid ?: "unauthenticated"}/resumes"
        return try {
            val verifiedUid = requireUserId()
            val docId = "res_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            val ref = userDoc(verifiedUid).collection("resumes").document(docId)
            val payload = mapOf<String, Any>(
                "userId" to verifiedUid,
                "fileName" to record.fileName.ifBlank { "Resume.pdf" }.take(255),
                "sizeBytes" to record.sizeBytes.coerceIn(0L, 20_000_000L),
                "candidateName" to record.candidateName.take(150),
                "candidateSummary" to record.candidateSummary.take(2000),
                "extractedSkills" to record.extractedSkills.take(35).map { it.take(60) },
                "extractedText" to record.extractedText.take(25_000),
                "primaryResume" to record.primaryResume,
                "pdfBase64" to record.pdfBase64.take(700_000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, colPath)
            Result.failure(e)
        }
    }

    suspend fun setPrimaryResume(resumeId: String, allResumes: List<ResumeRecord>): Result<Unit> {
        val uid = auth.currentUser?.uid
        val colPath = "users/${uid ?: "unauthenticated"}/resumes"
        return try {
            val verifiedUid = requireUserId()
            val batch = db.batch()
            allResumes.forEach { r ->
                if (r.id.isNotBlank()) {
                    val ref = userDoc(verifiedUid).collection("resumes").document(r.id)
                    batch.update(
                        ref,
                        mapOf(
                            "primaryResume" to (r.id == resumeId),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, colPath)
            Result.failure(e)
        }
    }

    suspend fun deleteResume(resumeId: String): Result<Unit> {
        val uid = auth.currentUser?.uid
        val docPath = "users/${uid ?: "unauthenticated"}/resumes/$resumeId"
        return try {
            val verifiedUid = requireUserId()
            userDoc(verifiedUid).collection("resumes").document(resumeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    // --- 6. CAMPAIGN RUNS ---

    fun observeCampaigns(userId: String): Flow<List<CampaignRun>> = flow {
        val path = "users/$userId/campaigns"
        emitAll(
            userDoc(userId).collection("campaigns")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CampaignRun::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveCampaignRun(run: CampaignRun): Result<String> {
        val uid = auth.currentUser?.uid
        val colPath = "users/${uid ?: "unauthenticated"}/campaigns"
        return try {
            val verifiedUid = requireUserId()
            val docId = "run_${UUID.randomUUID().toString().replace("-", "").take(14)}"
            val ref = userDoc(verifiedUid).collection("campaigns").document(docId)
            val payload = mapOf<String, Any>(
                "userId" to verifiedUid,
                "sourcePlatform" to JobSourcePlatform.fromRaw(run.sourcePlatform).name,
                "jobTitles" to run.jobTitles.ifBlank { "General Search" }.take(300),
                "location" to run.location.take(200),
                "experienceLevel" to run.experienceLevel.take(100),
                "sortBy" to SortOption.fromRaw(run.sortBy).name,
                "scrapeLimit" to run.scrapeLimit.coerceIn(1, 200),
                "maxGoogleLookups" to run.maxGoogleLookups.coerceIn(0, 200),
                "maxEmailsCap" to run.maxEmailsCap.coerceIn(0, 500),
                "autoSendEnabled" to run.autoSendEnabled,
                "jobsScraped" to run.jobsScraped.coerceIn(0, 1000),
                "emailsFoundFree" to run.emailsFoundFree.coerceIn(0, 1000),
                "googleLookupsUsed" to run.googleLookupsUsed.coerceIn(0, 1000),
                "careerPagesFound" to run.careerPagesFound.coerceIn(0, 1000),
                "status" to run.status.ifBlank { "COMPLETED" },
                "summaryNote" to run.summaryNote.take(1000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            ref.set(payload).await()
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, colPath)
            Result.failure(e)
        }
    }

    // --- 7. AI TRAINING BRAIN (SYNCED MASTER INSTRUCTIONS, PROMPTS, KNOWLEDGE & LEARNED RULES) ---

    fun observeAiTrainingProfile(userId: String): Flow<AiTrainingProfile> = flow {
        val path = "users/$userId/ai_training/brain"
        emitAll(
            userDoc(userId).collection("ai_training").document("brain")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            AiTrainingProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: AiTrainingProfile(userId = userId)
                    } else {
                        AiTrainingProfile(userId = userId)
                    }
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveAiTrainingProfile(profile: AiTrainingProfile): Result<Unit> {
        val uid = auth.currentUser?.uid
        val docPath = "users/${uid ?: "unauthenticated"}/ai_training/brain"
        return try {
            val verifiedUid = requireUserId()
            val ref = userDoc(verifiedUid).collection("ai_training").document("brain")
            val existing = ref.get().await()
            val common = mapOf<String, Any>(
                "masterInstructions" to profile.masterInstructions.take(12_000),
                "writingTone" to profile.writingTone.ifBlank { "Crisp & Human" }.take(120),
                "avoidPhrases" to profile.avoidPhrases.take(2_000),
                "outreachPrompt" to profile.outreachPrompt.take(4_000),
                "mailReplyPrompt" to profile.mailReplyPrompt.take(4_000),
                "jobFilterPrompt" to profile.jobFilterPrompt.take(4_000),
                "knowledgeBaseText" to profile.knowledgeBaseText.take(20_000),
                "trainedRules" to profile.trainedRules.map { it.trim().take(280) }.filter { it.isNotBlank() }.distinct().take(60),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (existing.exists()) {
                ref.update(common).await()
            } else {
                ref.set(
                    common + mapOf(
                        "userId" to verifiedUid,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun logStreamError(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    companion object {
        fun sanitizeDocumentId(raw: String): String {
            val cleaned = raw.lowercase()
                .replace(Regex("[^a-z0-9_\\-]"), "_")
                .replace(Regex("_+"), "_")
                .trim('_')
                .take(100)
            return cleaned.ifBlank { "company_unknown" }
        }
    }
}
