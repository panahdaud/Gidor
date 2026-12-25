package kittoku.osc.billing

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kittoku.osc.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

class SubscriptionRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing your subscription.")
    }

    suspend fun getFirebaseIdToken(): String? = try {
        auth.currentUser?.getIdToken(false)?.await()?.token
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    fun observeUserAccount(): Flow<UserAccount?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeOrders(): Flow<List<PaymentOrder>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/orders"
        emitAll(
            db.collection("users").document(uid).collection("orders")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(PaymentOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeDevices(): Flow<List<UserDevice>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/devices"
        emitAll(
            db.collection("users").document(uid).collection("devices")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(UserDevice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureAccountInitialized(): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val user = auth.currentUser
                ?: return Result.failure(IllegalStateException("Not signed in"))
            val docRef = db.collection("users").document(user.uid)
            docPath = docRef.path
            val existing = docRef.get().await()
            val email = user.email.orEmpty().take(200)
            val displayName = (user.displayName?.takeIf { it.isNotBlank() } ?: email.substringBefore("@").ifBlank { "Gidor Member" }).take(120)
            val photoUrl = user.photoUrl?.toString()?.take(600)

            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to user.uid,
                    "email" to email,
                    "displayName" to displayName,
                    "photoUrl" to photoUrl,
                    "planId" to "free",
                    "subscriptionStatus" to "inactive",
                    "deviceLimit" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val update = mapOf(
                    "email" to email,
                    "displayName" to displayName,
                    "photoUrl" to photoUrl,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                docRef.update(update).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    @SuppressLint("HardwareIds")
    suspend fun registerCurrentDevice(context: Context): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices"
        return try {
            val uid = requireUserId()
            val rawId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: Build.MODEL
            val deviceId = "dev_" + MessageDigest.getInstance("SHA-256")
                .digest(rawId.toByteArray())
                .joinToString("") { "%02x".format(it) }
                .take(20)
            val docRef = db.collection("users").document(uid).collection("devices").document(deviceId)
            docPath = docRef.path
            val snapshot = docRef.get().await()
            val deviceName = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}".take(100)
            val model = Build.MODEL.take(120)
            val androidVersion = (Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT.toString()).take(32)

            if (!snapshot.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "deviceName" to deviceName,
                    "model" to model,
                    "androidVersion" to androidVersion,
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(payload).await()
            } else {
                val update = mapOf(
                    "deviceName" to deviceName,
                    "model" to model,
                    "androidVersion" to androidVersion,
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                )
                docRef.update(update).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeDevice(deviceId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/devices/$deviceId"
        return try {
            val uid = requireUserId()
            require(deviceId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) { "Invalid device ID" }
            val docRef = db.collection("users").document(uid).collection("devices").document(deviceId)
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

    suspend fun recordPendingOrder(checkout: PaymentCheckoutResult): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/orders/${checkout.orderId}"
        return try {
            val uid = requireUserId()
            val safeOrderId = checkout.orderId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
            val docRef = db.collection("users").document(uid).collection("orders").document(safeOrderId)
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "orderId" to safeOrderId,
                "planId" to checkout.plan.id,
                "priceAmount" to checkout.plan.priceUsd,
                "priceCurrency" to "usd",
                "payCurrency" to checkout.payCurrency.lowercase().take(24),
                "payAmount" to checkout.payAmount,
                "paymentId" to checkout.paymentId?.take(128),
                "invoiceUrl" to checkout.invoiceUrl?.take(600),
                "payAddress" to checkout.payAddress?.take(256),
                "paymentStatus" to "waiting",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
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
