package com.dhruvaxtechnologies.xcosmo.report

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.dhruvaxtechnologies.xcosmo.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.Query
import kotlinx.coroutines.tasks.await

/** One kind of problem, with every phone report of it merged. */
data class ReportGroup(
    val code: String,
    val signature: String,
    val reports: Int,
    val occurrences: Int,
    val lastAt: String,
    val versions: Set<String>,
    val devices: Set<String>,
    val example: String,
    val ids: List<String>,
)

/**
 * Developer-only view of the reports sent by every phone (collection xc_reports).
 * Firestore rules let only ADMIN_EMAIL read them, after Google sign-in.
 */
object AdminRepo {
    val isConfigured get() = FirebaseBridge.configured && BuildConfig.ADMIN_EMAIL.isNotBlank() &&
        BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    fun signedInEmail(context: Context): String? {
        if (!FirebaseBridge.init(context)) return null
        val u = FirebaseBridge.auth()?.currentUser ?: return null
        return if (u.isAnonymous) null else u.email
    }

    fun isAdmin(context: Context) = signedInEmail(context)?.equals(BuildConfig.ADMIN_EMAIL, ignoreCase = true) == true

    /** Google sign-in with Credential Manager, then Firebase. Needs an Activity context. */
    suspend fun signIn(activityContext: Context): Result<String> = runCatching {
        check(isConfigured) { "Not set up yet: register XCosmo in Firebase and fill FIREBASE_APP_ID (firebase/SETUP-XCOSMO.md)." }
        FirebaseBridge.init(activityContext)
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
        val req = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val cred = CredentialManager.create(activityContext).getCredential(activityContext, req).credential
        require(cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) { "Unexpected sign-in answer" }
        val google = GoogleIdTokenCredential.createFrom(cred.data)
        val auth = FirebaseBridge.auth()!!
        val email = auth.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await().user?.email
            ?: error("No email on this Google account")
        if (!email.equals(BuildConfig.ADMIN_EMAIL, ignoreCase = true)) {
            auth.signOut()
            error("$email is not the developer account")
        }
        email
    }

    suspend fun signOut(context: Context) {
        FirebaseBridge.auth()?.signOut()
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    }

    private fun db() = FirebaseBridge.db() ?: error("Firebase not set up")

    /** Unresolved reports from all phones, newest first, grouped by problem. */
    suspend fun groups(limit: Long = 300): List<ReportGroup> {
        // one-field ordering only (no composite index needed); resolved ones are skipped here
        val docs = db().collection("xc_reports").orderBy("created_at", Query.Direction.DESCENDING)
            .limit(limit).get().await().documents.filter { it.getBoolean("resolved") != true }
        return docs.groupBy { (it.getString("code") ?: "") + "|" + Reporter.signature(it.getString("message") ?: "") }
            .map { (_, ds) ->
                val first = ds.first()
                ReportGroup(
                    code = first.getString("code") ?: "",
                    signature = Reporter.signature(first.getString("message") ?: ""),
                    reports = ds.size,
                    occurrences = ds.sumOf { (it.getLong("count") ?: 1L).toInt() },
                    lastAt = ds.maxOf { it.getString("created_at") ?: "" },
                    versions = ds.mapNotNull { it.getString("app_version") }.toSet(),
                    devices = ds.mapNotNull { it.getString("device") }.toSet(),
                    example = first.getString("message") ?: "",
                    ids = ds.map { it.id },
                )
            }.sortedByDescending { it.lastAt }
    }

    /** Mark a whole group as fixed (it disappears from the list; new reports of it show again). */
    suspend fun resolve(g: ReportGroup) {
        val b = db().batch()
        g.ids.take(450).forEach { b.update(db().collection("xc_reports").document(it), "resolved", true) }
        b.commit().await()
    }
}
