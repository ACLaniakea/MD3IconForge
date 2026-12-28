package com.md3iconforge.app.ui

/** Updated on the main dispatcher after each concurrent generation returns. */
internal class BatchReview<T : Any>(
    private val previous: List<T>,
    private val targets: List<String>,
    retrying: Boolean
) {
    private val generated = mutableMapOf<String, T>()
    // A cancelled retry must keep the failed items that haven't finished yet.
    private val failed = if (retrying) targets.toMutableSet() else mutableSetOf()

    fun record(packageName: String, preview: T?) {
        if (preview == null) {
            failed.add(packageName)
        } else {
            generated[packageName] = preview
            failed.remove(packageName)
        }
    }

    val successCount get() = generated.size
    val previews get() = previous + targets.mapNotNull { generated[it] }
    val failedPackages get() = targets.filter { it in failed }
}
