package me.azraftaohid.stacktagger

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Ignore
import org.junit.Test

class ArchitectureBoundaryTest {

    @Test
    fun `scans non-empty existing source sets`() {
        val repoRoot = locateRepoRoot()
        for (sourceSet in SOURCE_SETS) {
            val dir = File(repoRoot, sourceSet)
            if (dir.exists()) {
                val files = kotlinFilesIn(dir)
                assertTrue("Expected at least one .kt file in $sourceSet", files.isNotEmpty())
            }
        }
    }

    @Test
    fun `domain package only imports allowed prefixes`() {
        val violations = mutableListOf<String>()
        for (source in activeSourcesInSubpackage("domain")) {
            for (imp in source.imports) {
                val allowed = DOMAIN_ALLOWED_PREFIXES.any { imp.startsWith(it) }
                if (!allowed) {
                    violations += "${source.repoPath}: disallowed import '$imp'"
                }
            }
        }
        assertNoViolations("domain", violations)
    }

    @Test
    fun `data package respects allowed and forbidden imports`() {
        val violations = mutableListOf<String>()
        for (source in activeSourcesInSubpackage("data")) {
            for (imp in source.imports) {
                val forbidden = DATA_FORBIDDEN_PREFIXES.any { imp.startsWith(it) }
                val allowed = DATA_ALLOWED_PREFIXES.any { imp.startsWith(it) } ||
                    imp in DATA_ALLOWED_EXACT
                if (forbidden || !allowed) {
                    violations += "${source.repoPath}: disallowed import '$imp'"
                }
            }
        }
        assertNoViolations("data", violations)
    }

    @Test
    fun `ui package respects allowed and forbidden imports`() {
        val violations = mutableListOf<String>()
        for (source in activeSourcesInSubpackage("ui")) {
            for (imp in source.imports) {
                val forbidden = UI_FORBIDDEN_PREFIXES.any { imp.startsWith(it) }
                val allowed = UI_ALLOWED_PREFIXES.any { imp.startsWith(it) } ||
                    imp in UI_ALLOWED_EXACT
                if (forbidden || !allowed) {
                    violations += "${source.repoPath}: disallowed import '$imp'"
                }
            }
        }
        assertNoViolations("ui", violations)
    }

    @Test
    fun `root package contains wiring only without business logic`() {
        val violations = mutableListOf<String>()
        for (source in activeSourcesInRootPackage()) {
            for (imp in source.imports) {
                if (ROOT_FORBIDDEN_PREFIXES.any { imp.startsWith(it) }) {
                    violations += "${source.repoPath}: disallowed business-logic import '$imp'"
                }
            }
            for ((lineNo, line) in source.nonCommentLines) {
                if (line.contains("String.format(")) {
                    violations +=
                        "${source.repoPath}:$lineNo: formatting logic not allowed in root package"
                }
            }
        }
        assertNoViolations("root", violations)
    }

    @Test
    fun `ui package does not reference AndroidViewModel`() {
        val violations = mutableListOf<String>()
        for (source in activeSourcesInSubpackage("ui")) {
            for ((lineNo, line) in source.nonCommentLines) {
                if (line.contains("AndroidViewModel")) {
                    violations +=
                        "${source.repoPath}:$lineNo: AndroidViewModel is forbidden under ui"
                }
            }
        }
        assertNoViolations("ui AndroidViewModel", violations)
    }

    @Test
    fun `src main contains no printStackTrace localizedMessage or println`() {
        val mainSources = loadSources(listOf(MAIN_SOURCE_SET))
            .filterNot { it.repoPath in LEGACY_EXEMPT_FILES }
        val violations = findTokenViolations(mainSources, FORBIDDEN_MAIN_TOKENS) { token ->
            "forbidden call '$token'"
        }
        assertNoViolations("forbidden calls", violations)
    }

    @Ignore("Enabled in MIGRATION 3.3")
    @Test
    fun `data db contains no OnConflictStrategy REPLACE or fallbackToDestructiveMigration`() {
        val violations = mutableListOf<String>()
        for (source in activeSourcesInSubpackage("data/db")) {
            for ((lineNo, line) in source.nonCommentLines) {
                if (line.contains("OnConflictStrategy.REPLACE")) {
                    violations +=
                        "${source.repoPath}:$lineNo: OnConflictStrategy.REPLACE is forbidden"
                }
                if (line.contains("fallbackToDestructiveMigration")) {
                    violations +=
                        "${source.repoPath}:$lineNo: fallbackToDestructiveMigration is forbidden"
                }
            }
        }
        assertNoViolations("data/db", violations)
    }

    @Test
    fun `src main contains no demo scene generation code`() {
        val mainSources = loadSources(listOf(MAIN_SOURCE_SET))
        val violations = findTokenViolations(mainSources, FORBIDDEN_DEMO_MAIN_TOKENS) { token ->
            "demo code '$token' must not live in src/main"
        }
        assertNoViolations("demo-in-main", violations)
    }

    private fun findTokenViolations(
        sources: List<SourceFile>,
        tokens: List<String>,
        reason: (String) -> String
    ): List<String> = sources.flatMap { source ->
        source.nonCommentLines.flatMap { (lineNo, line) ->
            tokens.filter { line.contains(it) }
                .map { token -> "${source.repoPath}:$lineNo: ${reason(token)}" }
        }
    }

    private fun activeSourcesInSubpackage(subpackagePath: String): List<SourceFile> {
        val marker = "/$PACKAGE_PATH/$subpackagePath/"
        return loadSources(SOURCE_SETS)
            .filter { it.repoPath.contains(marker) }
            .filterNot { it.repoPath in LEGACY_EXEMPT_FILES }
    }

    private fun activeSourcesInRootPackage(): List<SourceFile> {
        val marker = "/$PACKAGE_PATH/"
        return loadSources(SOURCE_SETS)
            .filter { source ->
                val idx = source.repoPath.indexOf(marker)
                if (idx < 0) {
                    false
                } else {
                    val remainder = source.repoPath.substring(idx + marker.length)
                    !remainder.contains('/')
                }
            }
            .filterNot { it.repoPath in LEGACY_EXEMPT_FILES }
    }

    private fun loadSources(sourceSets: List<String>): List<SourceFile> {
        val repoRoot = locateRepoRoot()
        return sourceSets.flatMap { sourceSet ->
            val dir = File(repoRoot, sourceSet)
            if (!dir.exists()) {
                emptyList()
            } else {
                kotlinFilesIn(dir).map { file ->
                    val repoPath = file.relativeTo(repoRoot).invariantSeparatorsPath
                    val nonCommentLines = stripComments(file.readLines())
                    val imports = nonCommentLines
                        .map { it.second.trim() }
                        .filter { it.startsWith("import ") }
                        .map { it.removePrefix("import ").substringBefore(" as ").trim() }
                    SourceFile(repoPath, imports, nonCommentLines)
                }
            }
        }
    }

    private fun kotlinFilesIn(dir: File): List<File> =
        dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.sorted().toList()

    private fun locateRepoRoot(): File {
        val cwd = File(System.getProperty("user.dir") ?: ".").canonicalFile
        return when {
            File(cwd, MAIN_SOURCE_SET).exists() -> cwd

            cwd.parentFile != null && File(
                cwd.parentFile,
                MAIN_SOURCE_SET
            ).exists() -> cwd.parentFile

            else -> error("Could not locate repository root from $cwd")
        }
    }

    private fun stripComments(lines: List<String>): List<Pair<Int, String>> {
        val result = mutableListOf<Pair<Int, String>>()
        var inBlockComment = false
        for ((index, rawLine) in lines.withIndex()) {
            val (cleaned, stillInBlock) = stripLineComments(rawLine, inBlockComment)
            inBlockComment = stillInBlock
            if (cleaned.isNotBlank()) {
                result += (index + 1) to cleaned
            }
        }
        return result
    }

    private fun stripLineComments(rawLine: String, startInBlock: Boolean): Pair<String, Boolean> {
        val sb = StringBuilder()
        var inBlock = startInBlock
        var i = 0
        while (i < rawLine.length) {
            when {
                inBlock && rawLine.startsWith("*/", i) -> {
                    inBlock = false
                    i += 2
                }

                inBlock -> i++

                rawLine.startsWith("/*", i) -> {
                    inBlock = true
                    i += 2
                }

                rawLine.startsWith("//", i) -> break

                else -> {
                    sb.append(rawLine[i])
                    i++
                }
            }
        }
        return sb.toString() to inBlock
    }

    private fun assertNoViolations(label: String, violations: List<String>) {
        assertTrue(
            "Architecture boundary violations ($label):\n${violations.joinToString("\n")}",
            violations.isEmpty()
        )
    }

    private data class SourceFile(
        val repoPath: String,
        val imports: List<String>,
        val nonCommentLines: List<Pair<Int, String>>
    )

    companion object {
        private const val PKG = "me.azraftaohid.stacktagger"
        private const val PACKAGE_PATH = "me/azraftaohid/stacktagger"
        private const val MAIN_SOURCE_SET = "app/src/main/java"
        private const val DEBUG_SOURCE_SET = "app/src/debug/java"
        private const val RELEASE_SOURCE_SET = "app/src/release/java"

        private val SOURCE_SETS = listOf(
            MAIN_SOURCE_SET,
            DEBUG_SOURCE_SET,
            RELEASE_SOURCE_SET
        )

        private val DOMAIN_ALLOWED_PREFIXES = listOf(
            "kotlin.",
            "kotlinx.coroutines.flow.",
            "java.util.",
            "$PKG.domain."
        )

        private val DATA_ALLOWED_PREFIXES = listOf(
            "$PKG.domain.",
            "$PKG.data.",
            "android.",
            "androidx.room.",
            "androidx.sqlite.",
            "androidx.datastore.",
            "androidx.exifinterface.",
            "androidx.core.",
            "kotlinx.coroutines.",
            "kotlin.",
            "java."
        )

        private val DATA_ALLOWED_EXACT = setOf(
            "$PKG.BuildConfig",
            "$PKG.R"
        )

        private val DATA_FORBIDDEN_PREFIXES = listOf(
            "$PKG.ui.",
            "androidx.compose.",
            "androidx.lifecycle.",
            "androidx.navigation.",
            "coil."
        )

        private val UI_ALLOWED_PREFIXES = listOf(
            "$PKG.domain.",
            "$PKG.ui.",
            "androidx.compose.",
            "androidx.activity.",
            "androidx.lifecycle.",
            "androidx.navigation.",
            "coil.",
            "kotlinx.coroutines.",
            "kotlin.",
            "java.util."
        )

        private val UI_ALLOWED_EXACT = setOf(
            "$PKG.R",
            "android.net.Uri",
            "android.content.Context",
            "android.content.Intent",
            "android.content.ActivityNotFoundException",
            "java.io.File"
        )

        private val UI_FORBIDDEN_PREFIXES = listOf(
            "$PKG.data.",
            "androidx.room.",
            "androidx.datastore.",
            "android.graphics.BitmapFactory",
            "android.provider.MediaStore"
        )

        private val ROOT_FORBIDDEN_PREFIXES = listOf(
            "androidx.room.",
            "android.database.sqlite.",
            "android.graphics.Bitmap",
            "android.graphics.Canvas"
        )

        private val FORBIDDEN_MAIN_TOKENS = listOf(
            "printStackTrace(",
            ".localizedMessage",
            "println("
        )

        private val FORBIDDEN_DEMO_MAIN_TOKENS = listOf(
            "generateDemoStackImages",
            "drawDemoWarehouseScene",
            "DemoSceneSpec",
            "createDemoStack",
            "appendDemoImage"
        )

        // Transitional exempt list: may only shrink as files are refactored or deleted.
        private val LEGACY_EXEMPT_FILES = setOf(
            "app/src/main/java/me/azraftaohid/stacktagger/data/LocalImageStorage.kt",
            "app/src/main/java/me/azraftaohid/stacktagger/data/StackDatabase.kt",
            "app/src/main/java/me/azraftaohid/stacktagger/data/StackExportEngine.kt",
            "app/src/main/java/me/azraftaohid/stacktagger/data/StackRepository.kt",
            "app/src/main/java/me/azraftaohid/stacktagger/model/StackModels.kt",
            "app/src/main/java/me/azraftaohid/stacktagger/ui/components/ConfigBottomSheet.kt",
            "app/src/main/java/me/azraftaohid/stacktagger/ui/components/StackDialogs.kt",
            "app/src/main/java/me/azraftaohid/stacktagger/ui/components/TagBadgeComposable.kt",
            "app/src/main/java/me/azraftaohid/stacktagger/ui/components/ZoomableTaggingCanvas.kt",
            "app/src/main/java/me/azraftaohid/stacktagger/ui/screens/StackWorkspaceScreen.kt",
            "app/src/main/java/me/azraftaohid/stacktagger/ui/screens/StacksHomeScreen.kt",
            "app/src/main/java/me/azraftaohid/stacktagger/viewmodel/StackViewModel.kt"
        )
    }
}
