package com.dhiyugata.nimifusion.runtime

import android.content.Context
import kotlinx.serialization.json.Json

/** A package update, signer change or APK-byte change requires a new review. */
internal class ArtifactApprovalStore(context: Context) {
    private val preferences = context.getSharedPreferences("nimivue_artifact_approvals_v1", Context.MODE_PRIVATE)
    fun isApproved(artifact: ExtensionArtifact): Boolean {
        val stored = preferences.getString(artifact.packageName, null) ?: return false
        return ArtifactApprovals.matches(stored, artifact)
    }

    fun approve(artifact: ExtensionArtifact) {
        check(preferences.edit().putString(artifact.packageName, ArtifactApprovals.encode(artifact)).commit())
    }

    fun revoke(packageName: String) {
        check(preferences.edit().remove(packageName).commit())
    }
}

internal object ArtifactApprovals {
    fun encode(artifact: ExtensionArtifact): String = Json.encodeToString(artifact)
    fun matches(stored: String, artifact: ExtensionArtifact): Boolean =
        runCatching { Json.decodeFromString<ExtensionArtifact>(stored) == artifact }.getOrDefault(false)
}
