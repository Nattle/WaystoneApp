package dev.nattle.waystone.build

import java.nio.file.Path
import kotlin.io.path.*
import org.jetbrains.amper.plugins.*

/** Reuse the authoritative catalog generator while the two build systems coexist. */
@TaskAction
fun generateCatalog(
    repository: String,
    @Input packs: Path,
    @Input worlds: Path,
    @Input imports: Path,
    @Input generator: Path,
    @Output output: Path,
) {
    val root = Path.of(repository).toRealPath()
    val process =
        ProcessBuilder(
                root.resolve("gradlew").toString(),
                ":shared:generateTrackerCatalogSources",
            )
            .directory(root.toFile())
            .inheritIO()
            .start()
    check(process.waitFor() == 0) { "Gradle catalog generation failed" }
    val source =
        root.resolve(
            "shared/build/generated/source/trackerCatalog/commonMain/kotlin/dev/nattle/waystone/feature/packagecatalog/domain/GeneratedTrackerCatalog.kt"
        )
    val target =
        output.resolve(
            "dev/nattle/waystone/feature/packagecatalog/domain/GeneratedTrackerCatalog.kt"
        )
    target.createParentDirectories()
    source.copyTo(target, overwrite = true)
}
