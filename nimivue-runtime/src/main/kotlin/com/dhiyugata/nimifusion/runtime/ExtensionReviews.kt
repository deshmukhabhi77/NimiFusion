package com.dhiyugata.nimifusion.runtime

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledExtensionReview(val candidate: ExtensionCandidate, val signingHistory: List<String>)

/** Inspection and explicit trust review do not create class loaders or initialize extension services. */
class ExtensionReviews(context: Context) {
    private val reader = InstalledExtensionReader(context.applicationContext)
    private val approvals = ArtifactApprovalStore(context.applicationContext)
    suspend fun inspect(packageName: String): InstalledExtensionReview = withContext(Dispatchers.IO) {
        reader.read(packageName).let { InstalledExtensionReview(it.candidate, it.signingHistory) }
    }
    suspend fun approve(review: InstalledExtensionReview) = withContext(Dispatchers.IO) {
        require(inspect(review.candidate.artifact.packageName) == review) { "Installed artifact changed during review" }
        approvals.approve(review.candidate.artifact)
    }
    suspend fun revoke(packageName: String) = withContext(Dispatchers.IO) { approvals.revoke(packageName) }
    suspend fun isApproved(artifact: ExtensionArtifact): Boolean = withContext(Dispatchers.IO) { approvals.isApproved(artifact) }
}
