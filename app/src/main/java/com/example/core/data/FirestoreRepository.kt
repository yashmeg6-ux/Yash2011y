package com.example.core.data

import android.content.Context
import com.example.R
import com.example.app.AppConfigConstants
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

class FirestoreRepository(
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
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun handleStreamError(error: Throwable, operationType: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    // --- User Profile ---

    suspend fun ensureUserProfile(
        language: String,
        balance: Double,
        riskPercent: Double,
        maxDailyLossPercent: Double
    ): Result<UserProfile> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Unauthenticated"))
        val uid = user.uid
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                val existing = snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(userId = uid, email = user.email.orEmpty())
                Result.success(existing)
            } else {
                val email = user.email.orEmpty().ifBlank { "unknown@example.com" }
                val displayName = user.displayName?.ifBlank { null }
                    ?: email.substringBefore("@").take(40).ifBlank { "Trader" }
                // Always create as USER; super admin privileges are enforced via verified token email & rules.
                val payload = mapOf(
                    "userId" to uid,
                    "email" to email,
                    "displayName" to displayName,
                    "role" to "USER",
                    "active" to true,
                    "language" to if (language == "en") "en" else "pt",
                    "accountBalance" to balance.coerceIn(1.0, 1_000_000.0),
                    "riskPercent" to riskPercent.coerceIn(0.1, 10.0),
                    "maxDailyLossPercent" to maxDailyLossPercent.coerceIn(0.5, 30.0),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                val created = docRef.get().await().toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserProfile(userId = uid, email = email, displayName = displayName, language = language)
                Result.success(created)
            }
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
                .map { snapshot ->
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.GET, path, userId)
                    throw error
                }
        )
    }

    suspend fun updateUserPreferences(
        userId: String,
        language: String? = null,
        balance: Double? = null,
        riskPercent: Double? = null,
        maxDailyLossPercent: Double? = null,
        displayName: String? = null
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Refusing cross-user profile update" }
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            language?.let { updates["language"] = if (it == "en") "en" else "pt" }
            balance?.let { updates["accountBalance"] = it.coerceIn(1.0, 1_000_000.0) }
            riskPercent?.let { updates["riskPercent"] = it.coerceIn(0.1, 10.0) }
            maxDailyLossPercent?.let { updates["maxDailyLossPercent"] = it.coerceIn(0.5, 30.0) }
            displayName?.takeIf { it.isNotBlank() }?.let { updates["displayName"] = it.take(120) }
            db.collection("users").document(userId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Signals ---

    fun observeUserSignals(userId: String): Flow<List<TradingSignal>> = flow {
        val path = "users/$userId/signals"
        emitAll(
            db.collection("users").document(userId).collection("signals")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(150)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TradingSignal::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveSignal(signal: TradingSignal): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/signals"
        return try {
            val uid = requireUserId()
            val docRef = if (signal.id.isNotBlank()) {
                db.collection("users").document(uid).collection("signals").document(signal.id)
            } else {
                db.collection("users").document(uid).collection("signals").document()
            }
            path = docRef.path
            val immutableEntryVal = signal.immutableEntry.coerceAtLeast(0.0)
            val payload = mapOf(
                "userId" to uid,
                "symbol" to signal.symbol.take(40),
                "marketName" to signal.marketName.take(80),
                "provider" to signal.provider.take(60),
                "direction" to signal.directionEnum.name,
                "entry" to immutableEntryVal,
                "originalEntry" to immutableEntryVal,
                "entryZoneLow" to signal.effectiveZoneLow.coerceAtLeast(0.0),
                "entryZoneHigh" to signal.effectiveZoneHigh.coerceAtLeast(0.0),
                "stopLoss" to signal.stopLoss.coerceAtLeast(0.0),
                "tp1" to signal.tp1.coerceAtLeast(0.0),
                "tp2" to signal.tp2.coerceAtLeast(0.0),
                "tp3" to signal.tp3.coerceAtLeast(0.0),
                "riskReward" to signal.riskReward.coerceIn(0.0, 100.0),
                "confidenceScore" to signal.confidenceScore.coerceIn(0L, 100L),
                "timeframe" to signal.timeframe.take(16),
                "confirmationCandleEpoch" to signal.confirmationCandleEpoch.coerceAtLeast(0L),
                "createdAtEpochMs" to signal.createdAtEpochMs.coerceAtLeast(0L),
                "strategyVersion" to signal.strategyVersion.ifBlank { "INTEL_3.0" }.take(40),
                "isProvisional" to signal.isProvisional,
                "missedEntryReason" to signal.missedEntryReason.take(500),
                "invalidationReason" to signal.invalidationReason.take(500),
                "smcSummary" to signal.smcSummary.take(400),
                "scenarioSummary" to signal.scenarioSummary.take(400),
                "uncertaintyLevel" to signal.uncertaintyLevel.take(20),
                "explanationSource" to signal.explanationSource.ifBlank { "VERIFIED_DATA_ENGINE" }.take(40),
                "explanationPt" to signal.explanationPt.take(2000),
                "explanationEn" to signal.explanationEn.take(2000),
                "status" to signal.statusEnum.name,
                "setupType" to signal.setupType.take(80),
                "expiresAtEpochMs" to signal.expiresAtEpochMs.coerceAtLeast(0L),
                "dedupKey" to signal.dedupKey.take(160),
                "marketCondition" to signal.marketCondition.take(40),
                "stateHistory" to signal.stateHistory.take(2000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSignalStatus(
        userId: String,
        signalId: String,
        newStatus: SignalStatus,
        newStateHistory: String? = null,
        missedEntryReason: String? = null,
        invalidationReason: String? = null,
        isProvisional: Boolean? = null
    ): Result<Unit> {
        val path = "users/$userId/signals/$signalId"
        return try {
            requireUserId()
            require(signalId.isNotBlank()) { "Signal ID cannot be blank" }
            // Fixed Entry Protection: NEVER mutate entry, originalEntry, entryZone, stopLoss, tp1-tp3, or direction!
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            newStateHistory?.let { updates["stateHistory"] = it.take(2000) }
            missedEntryReason?.let { updates["missedEntryReason"] = it.take(500) }
            invalidationReason?.let { updates["invalidationReason"] = it.take(500) }
            isProvisional?.let { updates["isProvisional"] = it }
            db.collection("users").document(userId)
                .collection("signals").document(signalId)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Isolated Virtual Demo Trades ---

    fun observeDemoTrades(userId: String): Flow<List<DemoTrade>> = flow {
        val path = "users/$userId/demoTrades"
        emitAll(
            db.collection("users").document(userId).collection("demoTrades")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        DemoTrade::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun openDemoTrade(trade: DemoTrade): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/demoTrades"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid).collection("demoTrades").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "symbol" to trade.symbol.take(40),
                "marketName" to trade.marketName.take(80),
                "direction" to if (trade.directionEnum == SignalDirection.SELL) "SELL" else "BUY",
                "entryPrice" to trade.entryPrice.coerceAtLeast(0.0001),
                "stopLoss" to trade.stopLoss.coerceAtLeast(0.0),
                "takeProfit" to trade.takeProfit.coerceAtLeast(0.0),
                "lotSize" to trade.lotSize.coerceIn(0.0001, 10000.0),
                "contractValue" to trade.contractValue.coerceIn(0.0001, 100000.0),
                "status" to "OPEN",
                "exitPrice" to 0.0,
                "realizedPnl" to 0.0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun closeDemoTrade(
        userId: String,
        tradeId: String,
        exitPrice: Double,
        realizedPnl: Double,
        status: String = "CLOSED"
    ): Result<Unit> {
        val path = "users/$userId/demoTrades/$tradeId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val validStatus = if (status in listOf("CLOSED", "TP_HIT", "SL_HIT")) status else "CLOSED"
            db.collection("users").document(userId)
                .collection("demoTrades").document(tradeId)
                .update(
                    mapOf(
                        "status" to validStatus,
                        "exitPrice" to exitPrice.coerceAtLeast(0.0),
                        "realizedPnl" to realizedPnl.coerceIn(-1_000_000.0, 1_000_000.0),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Screenshot Analyses ---

    fun observeScreenshotAnalyses(userId: String): Flow<List<ScreenshotAnalysis>> = flow {
        val path = "users/$userId/screenshotAnalyses"
        emitAll(
            db.collection("users").document(userId).collection("screenshotAnalyses")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(40)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ScreenshotAnalysis::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveScreenshotAnalysis(analysis: ScreenshotAnalysis): Result<String> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/screenshotAnalyses"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("screenshotAnalyses").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "detectedSymbol" to analysis.detectedSymbol.ifBlank { "UNKNOWN" }.take(60),
                "timeframe" to analysis.timeframe.take(20),
                "direction" to analysis.directionEnum.name,
                "confidenceScore" to analysis.confidenceScore.coerceIn(0L, 100L),
                "trendBias" to analysis.trendBias.take(120),
                "priceStructure" to analysis.priceStructure.take(500),
                "supportLevels" to analysis.supportLevels.take(500),
                "resistanceLevels" to analysis.resistanceLevels.take(500),
                "visibleIndicators" to analysis.visibleIndicators.take(500),
                "entryPrice" to analysis.entryPrice,
                "stopLoss" to analysis.stopLoss,
                "tp1" to analysis.tp1,
                "tp2" to analysis.tp2,
                "tp3" to analysis.tp3,
                "explanationPt" to analysis.explanationPt.take(3000),
                "explanationEn" to analysis.explanationEn.take(3000),
                "sufficientData" to analysis.sufficientData,
                "liveComparison" to analysis.liveComparison.take(1000),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Notifications ---

    fun observeNotifications(userId: String): Flow<List<AppNotification>> = flow {
        val path = "users/$userId/notifications"
        emitAll(
            db.collection("users").document(userId).collection("notifications")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AppNotification::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, userId)
                    throw error
                }
        )
    }

    suspend fun saveNotification(notification: AppNotification): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/notifications"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
                .collection("notifications").document()
            path = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "eventType" to notification.eventType.take(40),
                "symbol" to notification.symbol.take(40),
                "titlePt" to notification.titlePt.take(200),
                "titleEn" to notification.titleEn.take(200),
                "bodyPt" to notification.bodyPt.take(1000),
                "bodyEn" to notification.bodyEn.take(1000),
                "read" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(userId: String, notificationId: String): Result<Unit> {
        val path = "users/$userId/notifications/$notificationId"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            db.collection("users").document(userId)
                .collection("notifications").document(notificationId)
                .update(mapOf("read" to true))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(userId: String, ids: List<String>): Result<Unit> {
        val path = "users/$userId/notifications"
        return try {
            val uid = requireUserId()
            check(uid == userId)
            val batch = db.batch()
            ids.take(400).forEach { id ->
                val ref = db.collection("users").document(userId)
                    .collection("notifications").document(id)
                batch.update(ref, "read", true)
            }
            if (ids.isNotEmpty()) batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Global Markets & App Config ---

    fun observeMarkets(currentUid: String): Flow<List<MarketInstrument>> = flow {
        val path = "markets"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MarketInstrument::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, currentUid)
                    throw error
                }
        )
    }

    fun observeAppConfig(currentUid: String): Flow<AppConfig?> = flow {
        val path = "app_config/global"
        emitAll(
            db.collection("app_config").document("global")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(
                        AppConfig::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.GET, path, currentUid)
                    throw error
                }
        )
    }

    // --- Super Admin Operations ---

    fun isCurrentUserVerifiedAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email.equals(AppConfigConstants.SUPER_ADMIN_EMAIL, ignoreCase = true) &&
            user.isEmailVerified
    }

    fun observeAllUsers(adminUid: String): Flow<List<UserProfile>> = flow {
        val path = "users"
        emitAll(
            db.collection(path)
                .limit(200)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, adminUid)
                    throw error
                }
        )
    }

    fun observeAllSignalsAdmin(adminUid: String): Flow<List<TradingSignal>> = flow {
        val path = "signals_group"
        emitAll(
            db.collectionGroup("signals")
                .limit(150)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TradingSignal::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, adminUid)
                    throw error
                }
        )
    }

    fun observeAuditLogs(adminUid: String): Flow<List<AuditLog>> = flow {
        val path = "audit_logs"
        emitAll(
            db.collection(path)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AuditLog::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    handleStreamError(error, OperationType.LIST, path, adminUid)
                    throw error
                }
        )
    }

    suspend fun adminSetUserActive(targetUserId: String, active: Boolean): Result<Unit> {
        val path = "users/$targetUserId"
        return try {
            val uid = requireUserId()
            db.collection("users").document(targetUserId)
                .update(
                    mapOf(
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            writeAuditLog(
                actorUid = uid,
                action = if (active) "ACTIVATE_USER" else "DEACTIVATE_USER",
                target = targetUserId,
                details = "Set user active=$active"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpsertMarket(
        symbol: String,
        displayName: String,
        provider: String,
        enabled: Boolean,
        minStake: Double,
        pipSize: Double
    ): Result<Unit> {
        val docId = symbol.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        val path = "markets/$docId"
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "symbol" to symbol.take(40),
                "displayName" to displayName.take(80),
                "provider" to provider.take(60),
                "enabled" to enabled,
                "minStake" to minStake.coerceAtLeast(0.0),
                "pipSize" to pipSize.coerceAtLeast(0.0),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("markets").document(docId).set(payload).await()
            writeAuditLog(
                actorUid = uid,
                action = if (enabled) "ENABLE_MARKET" else "DISABLE_MARKET",
                target = symbol,
                details = "$displayName ($provider) enabled=$enabled"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSaveAppConfig(
        intervalSeconds: Int,
        minConfidence: Int,
        autoScanEnabled: Boolean,
        maintenanceMode: Boolean
    ): Result<Unit> {
        val path = "app_config/global"
        return try {
            val uid = requireUserId()
            val payload = mapOf(
                "scannerIntervalSeconds" to intervalSeconds.coerceIn(10, 3600).toLong(),
                "minConfidenceThreshold" to minConfidence.coerceIn(40, 95).toLong(),
                "autoScanEnabled" to autoScanEnabled,
                "maintenanceMode" to maintenanceMode,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("app_config").document("global").set(payload).await()
            writeAuditLog(
                actorUid = uid,
                action = "UPDATE_GLOBAL_CONFIG",
                target = "global",
                details = "interval=${intervalSeconds}s, minConf=$minConfidence, auto=$autoScanEnabled, maint=$maintenanceMode"
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun writeAuditLog(
        actorUid: String,
        action: String,
        target: String,
        details: String
    ) {
        val actorEmail = auth.currentUser?.email.orEmpty().ifBlank { "admin@unknown" }
        db.collection("audit_logs").document().set(
            mapOf(
                "actorUid" to actorUid,
                "actorEmail" to actorEmail.take(200),
                "action" to action.take(80),
                "target" to target.take(120),
                "details" to details.take(1000),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }
}
