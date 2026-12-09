package me.azraftaohid.stacktagger.domain.model

/** Honest photo import counts: failed photos are never replaced by other content. */
data class ImportResult(val imported: Int, val failed: Int) {
    val total: Int get() = imported + failed
    val allFailed: Boolean get() = imported == 0 && failed > 0
}

/** Result of creating a stack from picked photos; [stackId] is null when nothing was imported. */
data class CreatedStack(val stackId: String?, val importResult: ImportResult)
