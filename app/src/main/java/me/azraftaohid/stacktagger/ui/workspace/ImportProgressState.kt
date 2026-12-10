package me.azraftaohid.stacktagger.ui.workspace

/** Progress of a photo import, shown by [PhotoImportProgressDialog] on Home and Workspace. */
data class ImportProgressState(val current: Int, val total: Int, val label: String)
