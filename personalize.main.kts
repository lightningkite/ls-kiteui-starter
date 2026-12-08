#!/usr/bin/env kotlin

/**
 * Personalization Script for Lightning Kite Starter Project
 *
 * This script automates the process of personalizing the starter project by:
 * 1. Renaming all package declarations from com.lightningkite.lskiteuistarter to your package
 * 2. Updating all imports to reference the new package
 * 3. Updating Gradle build files with the new package and app name
 * 4. Updating AndroidManifest.xml with the new package
 * 5. Updating Firebase configuration files
 * 6. Updating and renaming the iOS Xcode project (bundle IDs, display name, test file names, team)
 * 7. Moving source directory structures to match the new package
 *
 * Usage:
 *   1. Edit the configuration at the bottom of this file (uncomment the example)
 *   2. Run: kotlinc -script personalize.main.kts
 *
 * Alternative (from Gradle):
 *   Add a task to build.gradle.kts and run: ./gradlew personalize
 *
 * IMPORTANT: This script modifies many files. Make sure you have committed any
 * pending changes or created a backup before running!
 */

import java.io.File
import java.util.Locale

// Detect OS for cross-platform gradle wrapper support
private val isWindows = System.getProperty("os.name").lowercase().contains("windows")
private val gradlewCommand = if (isWindows) "gradlew.bat" else "./gradlew"

private val casingSeparatorRegex: Regex = Regex("([-_\\s]+([A-Z]*[a-z0-9]+))|([-_\\s]*[A-Z]+)")

private inline fun String.caseAlter(crossinline update: (after: String) -> String): String =
    casingSeparatorRegex.replace(this) {
        if (it.range.first == 0) it.value
        else update(it.value.filter { !(it == '-' || it == '_' || it.isWhitespace()) })
    }

private fun String.capitalize(): String = replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
private fun String.decapitalize(): String = replaceFirstChar { if (it.isUpperCase()) it.lowercase(Locale.getDefault()) else it.toString() }

fun String.camelCase(): String = caseAlter { it.capitalize() }.decapitalize()

val oldPackage = "com.lightningkite.lskiteuistarter"
val oldAppName = "LS KiteUI Starter"

data class Config(
    val appName: String,
    val packageName: String = "com.${appName.camelCase()}",
    val rootUsers: Set<String>,
    val appStoreTesterEmail: String = "appstoretester@${packageName.split('.').take(2).reversed().joinToString(".")}",
    val iosTeamId: String? = null,
) {
    val extension = packageName.substringBefore('.')
    val domain = packageName.substringAfter('.')
    val appPackageName = packageName.substringAfterLast('.')
}

fun updateKotlinFiles(config: Config) {
    var fileCount = 0

    val packageRegex = Regex(oldPackage.split('.').joinToString("(.)"))
    val simpleDeclaration = oldPackage.substringAfterLast('.')
    val newSimpleDeclaration = config.appPackageName

    File(".").walk()
        .filter { (it.extension == "kt" && !it.path.contains("build")) || it.name == "settings.gradle.kts" || it.name == "build.gradle.kts" }
        .forEach { file ->
            val originalText = file.readText()
            var text = originalText

            // Update package declaration
            text = text.replace(packageRegex) { match ->
                val separator = match.groups[1]?.value ?: "."
                config.packageName.replace(".", separator)
            }

            // with packages replaced now do simple declarations
            text = text.replace(simpleDeclaration, newSimpleDeclaration)

            // change app names
            text = text.replace(oldAppName, config.appName)

            if (text != originalText) {
                file.writeText(text)
                fileCount++
                println("  ✓ Updated: ${file.relativeTo(File(".")).path}")
            }
        }

    println("  Updated $fileCount Kotlin files")
}

fun updateAndroidManifest(config: Config) {
    val manifestFile = File("apps-android/src/main/AndroidManifest.xml")
    if (!manifestFile.exists()) {
        println("  ⚠ AndroidManifest.xml not found, skipping")
        return
    }

    val originalText = manifestFile.readText()
    var text = originalText

    // Update package attribute
    text = text.replace(
        Regex("package=\"$oldPackage\""),
        "package=\"${config.packageName}\""
    )

    // Update any references in the manifest
    text = text.replace(oldPackage, config.packageName)

    if (text != originalText) {
        manifestFile.writeText(text)
        println("  ✓ Updated AndroidManifest.xml")
    } else {
        println("  - No changes needed")
    }
}

fun updateFirebaseConfig(config: Config) {
    val googleServicesFile = File("apps-android/google-services.json")
    if (!googleServicesFile.exists()) {
        println("  ⚠ google-services.json not found, skipping")
        return
    }

    val originalText = googleServicesFile.readText()
    var text = originalText

    // Update package name in google-services.json
    text = text.replace(
        Regex("\"package_name\"\\s*:\\s*\"$oldPackage\""),
        "\"package_name\": \"${config.packageName}\""
    )

    if (text != originalText) {
        googleServicesFile.writeText(text)
        println("  ✓ Updated google-services.json")
        println("  ⚠ WARNING: You should replace this with a new google-services.json from Firebase Console!")
    } else {
        println("  - No changes needed")
    }
}

fun updateUserEndpoints(config: Config) {
    // Look for the file at the OLD package path since directories haven't been moved yet
    val userEndpointsFile = File("server/src/main/kotlin/${oldPackage.replace('.', '/')}/data/UserEndpoints.kt")
    if (!userEndpointsFile.exists()) {
        println("  ⚠ UserEndpoints.kt not found at ${userEndpointsFile.path}, skipping")
        return
    }

    val originalText = userEndpointsFile.readText()
    var text = originalText
    var changesMade = false

    // Update app store tester email
    val appStoreTesterRegex = Regex(
        """(email = )"[^"]*"(\.toEmailAddress\(\),\s*\n\s*name = "AppStoreTester")""",
        RegexOption.MULTILINE
    )
    if (appStoreTesterRegex.containsMatchIn(text)) {
        text = text.replace(appStoreTesterRegex) { match ->
            """${match.groups[1]!!.value}"${config.appStoreTesterEmail}"${match.groups[2]!!.value}"""
        }
        changesMade = true
        println("    - Set app store tester email to: ${config.appStoreTesterEmail}")
    }

    // Update initAdminUsers to add root user calls
    val rootUserCalls = config.rootUsers.joinToString("\n        ") { email ->
        "root(\"$email\".toEmailAddress())"
    }

    // Find the initAdminUsers function and add the root user calls after the root() helper function
    val initAdminUsersRegex = Regex(
        """(val initAdminUsers = path\.path\("initAdminUser"\) bind startupOnce\(Server\.database\) \{[\s\S]*?)\n(\s*)\}""",
        RegexOption.MULTILINE
    )

    val match = initAdminUsersRegex.find(text)
    if (match != null) {
        val beforeClosing = match.groups[1]!!.value
        val indent = match.groups[2]!!.value

        // Check if root user calls already exist
        if (!beforeClosing.contains("// Initialize root users")) {
            text = text.replace(initAdminUsersRegex) {
                "${beforeClosing}\n\n        // Initialize root users\n        ${rootUserCalls}\n${indent}}"
            }
            changesMade = true
            println("    - Added ${config.rootUsers.size} root user(s): ${config.rootUsers.joinToString(", ")}")
        }
    }

    if (changesMade) {
        userEndpointsFile.writeText(text)
        println("  ✓ Updated UserEndpoints.kt")
    } else {
        println("  - No changes needed")
    }
}

/** The Xcode project (and CocoaPods workspace) name for an app name: "My App" -> "MyApp" */
fun xcodeProjectName(appName: String): String =
    appName.split(Regex("[^A-Za-z0-9]+")).filter { it.isNotEmpty() }.joinToString("") { it.capitalize() }.ifEmpty { "app" }

fun updateIosProject(config: Config) {
    val iosDir = File("apps-ios")
    if (!iosDir.exists()) {
        println("  ⚠ apps-ios not found, skipping")
        return
    }

    val oldIosDisplayName = "ls-kiteui-starter"
    val oldSwiftName = oldPackage.substringAfterLast('.').capitalize()

    // Bundle identifiers allow only alphanumerics, hyphens and periods
    val bundleId = config.packageName.replace('_', '-')
    val swiftName = config.appPackageName.capitalize()
    val pbxprojAppName = config.appName.replace("\\", "\\\\").replace("\"", "\\\"")
    val oldProjectName = xcodeProjectName(oldAppName)
    val newProjectName = xcodeProjectName(config.appName)

    // Rename the starter-named Swift test files, updating their contents
    listOf("apps-ios/appTests", "apps-ios/appUITests").forEach { dirPath ->
        File(dirPath).listFiles { f -> f.extension == "swift" && f.name.contains(oldSwiftName) }?.forEach { file ->
            val text = file.readText().replace(oldSwiftName, swiftName)
            val newFile = File(file.parentFile, file.name.replace(oldSwiftName, swiftName))
            newFile.writeText(text)
            if (newFile != file) file.delete()
            println("  ✓ Renamed: ${file.path} -> ${newFile.path}")
        }
    }

    val pbxproj = File("apps-ios/$oldProjectName.xcodeproj/project.pbxproj")
    if (!pbxproj.exists()) {
        println("  ⚠ project.pbxproj not found, skipping")
        return
    }

    val originalText = pbxproj.readText()
    var text = originalText

    // App and test target bundle IDs
    text = text.replace("PRODUCT_BUNDLE_IDENTIFIER = $oldPackage", "PRODUCT_BUNDLE_IDENTIFIER = $bundleId")

    // Display name and permission usage descriptions (values are already quoted)
    text = text.replace(oldIosDisplayName, pbxprojAppName)

    // References to the renamed Swift files
    text = text.replace(oldSwiftName, swiftName)

    // Project name in comments
    text = text.replace("PBXProject \"$oldProjectName\"", "PBXProject \"$newProjectName\"")

    // Development team
    if (config.iosTeamId != null) {
        text = text.replace(Regex("DEVELOPMENT_TEAM = [^;]*;"), "DEVELOPMENT_TEAM = ${config.iosTeamId};")
        println("    - Set development team to: ${config.iosTeamId}")
    }

    if (text != originalText) {
        pbxproj.writeText(text)
        println("    - Set bundle identifier to: $bundleId")
        println("    - Set display name to: ${config.appName}")
        println("  ✓ Updated project.pbxproj")
    } else {
        println("  - No changes needed")
    }

    // Rename the Xcode project; this is the name Xcode shows in the navigator and Open Recent
    if (newProjectName != oldProjectName) {
        val oldProject = File("apps-ios/$oldProjectName.xcodeproj")
        val newProject = File("apps-ios/$newProjectName.xcodeproj")
        if (newProject.exists()) {
            println("  ⚠ ${newProject.path} already exists, not renaming ${oldProject.path}")
            return
        }
        if (!oldProject.renameTo(newProject)) {
            println("  ✗ Failed to rename ${oldProject.path} -> ${newProject.path}")
            return
        }
        println("  ✓ Renamed: ${oldProject.path} -> ${newProject.path}")

        // CocoaPods generates the workspace named after the project; the old one is stale (and gitignored)
        val oldWorkspace = File("apps-ios/$oldProjectName.xcworkspace")
        if (oldWorkspace.exists() && oldWorkspace.deleteRecursively()) {
            println("  ✓ Deleted stale generated workspace: ${oldWorkspace.path}")
        }

        val fastfile = File("fastlane/Fastfile")
        if (fastfile.exists()) {
            val fastfileText = fastfile.readText()
            val newFastfileText = fastfileText.replace(
                "apps-ios/$oldProjectName.xcworkspace",
                "apps-ios/$newProjectName.xcworkspace"
            )
            if (newFastfileText != fastfileText) {
                fastfile.writeText(newFastfileText)
                println("  ✓ Updated fastlane/Fastfile workspace path")
            }
        }
    }
}

fun movePackageDirectories(config: Config) {
    val oldParts = oldPackage.split(".")
    val newParts = config.packageName.split(".")

    val sourceRoots = listOf(
        "apps/src/commonMain/kotlin",
        "apps/src/androidMain/kotlin",
        "apps/src/iosMain/kotlin",
        "apps/src/jsMain/kotlin",
        "server/src/main/kotlin",
        "shared/src/commonMain/kotlin"
    )

    var dirCount = 0
    sourceRoots.forEach { sourceRoot ->
        val oldPath = File(sourceRoot, oldParts.joinToString("/"))
        if (!oldPath.exists() || !oldPath.isDirectory) return@forEach

        // Create new directory structure
        val newPath = File(sourceRoot, newParts.joinToString("/"))
        newPath.parentFile?.mkdirs()

        // Move the directory
        if (oldPath.renameTo(newPath)) {
            println("  ✓ Moved: ${oldPath.path} -> ${newPath.path}")
            dirCount++

            // Clean up old empty parent directories
            var parent = oldPath.parentFile
            while (parent != null && parent != File(sourceRoot)) {
                if (parent.listFiles()?.isEmpty() == true) {
                    parent.delete()
                    println("  ✓ Cleaned up empty directory: ${parent.path}")
                }
                parent = parent.parentFile
            }
        } else {
            // If rename failed, try copying
            println("  ⚠ Could not rename, attempting to copy...")
            if (copyRecursively(oldPath, newPath)) {
                (oldPath.parentFile ?: oldPath).deleteRecursively()
                println("  ✓ Copied and deleted: ${oldPath.path} -> ${newPath.path}")
                dirCount++
            } else {
                println("  ✗ Failed to move: ${oldPath.path}")
            }
        }
    }
    println("  Moved $dirCount package directories")
}


fun copyRecursively(source: File, target: File): Boolean {
    return try {
        if (source.isDirectory) {
            target.mkdirs()
            source.listFiles()?.forEach { child ->
                copyRecursively(child, File(target, child.name))
            }
            true
        } else {
            source.copyTo(target, overwrite = true)
            true
        }
    } catch (e: Exception) {
        e.printStackTrace()
        false
    }
}

val PLACEHOLDER_APP_NAME = oldAppName
val PLACEHOLDER_PACKAGE_NAME = oldPackage

fun personalize(config: Config) {
    // Fail fast if the caller forgot to replace the placeholder values.
    if (config.appName == PLACEHOLDER_APP_NAME || config.packageName == PLACEHOLDER_PACKAGE_NAME) {
        error(
            """
            |
            |  ERROR: personalize() was called with placeholder values.
            |  You must edit the call at the bottom of this file and supply your real
            |  appName, packageName, and rootUsers before running the script.
            |
            |  Example:
            |    personalize(
            |        appName = "My Awesome App",
            |        packageName = "com.mycompany.myapp",
            |        rootUsers = setOf("admin@mycompany.com")
            |    )
            """.trimMargin()
        )
    }

    val newPackage = config.packageName

    println("Personalizing project:")
    println("  Old package: $oldPackage")
    println("  New package: $newPackage")
    println("  App name: ${config.appName}")
    println()

    // Step 1: Update all Kotlin files
    println("Step 1: Updating Kotlin files...")
    updateKotlinFiles(config)

    // Step 2: Update Android manifest
    println("\nStep 2: Updating AndroidManifest.xml...")
    updateAndroidManifest(config)

    // Step 3: Update Firebase configuration
    println("\nStep 3: Updating Firebase configuration...")
    updateFirebaseConfig(config)

    // Step 4: Update UserEndpoints with root users and app store tester
    println("\nStep 4: Updating UserEndpoints...")
    updateUserEndpoints(config)

    // Step 5: Update the iOS Xcode project
    println("\nStep 5: Updating iOS project...")
    updateIosProject(config)

    // Step 6: Move directory structures (do this last so other updates can find files)
    println("\nStep 6: Moving package directories...")
    movePackageDirectories(config)

    // Step 7: Run KSP to generate database paths for the new package
    println("\nStep 7: Running KSP to generate database paths...")
    println("  Executing: $gradlewCommand :shared:kspKotlinJs")
    val kspResult = ProcessBuilder(gradlewCommand, ":shared:kspKotlinJs")
        .inheritIO()
        .start()
        .waitFor()

    if (kspResult == 0) {
        println("  ✓ KSP generation complete")
    } else {
        println("  ✗ KSP generation failed with exit code: $kspResult")
        println("  You may need to run this manually: $gradlewCommand :shared:kspKotlinJs")
    }

    println("\n✓ Personalization complete!")
    println("\n" + "=".repeat(60))
    println("IMPORTANT: Manual steps required")
    println("=".repeat(60))
    println("\n1. Firebase Setup:")
    println("   - Create a new Firebase project at https://console.firebase.google.com")
    println("   - Add an Android app with package: $newPackage")
    println("   - Download new google-services.json and replace apps-android/google-services.json")
    println("   - Add an iOS app with bundle ID: ${newPackage.replace('_', '-')}")
    println("   - Download GoogleService-Info.plist into apps-ios/app/ and add it to the 'app' target in Xcode")
    println("\n2. iOS Workspace:")
    println("   - On a Mac, run 'pod install' in apps-ios to generate ${xcodeProjectName(config.appName)}.xcworkspace")
    println("\n3. Server Configuration:")
    println("   - Update settings.json with your database, email, and notification settings")
    println("   - Add Firebase service account JSON for server-side notifications")
    println("\n4. Update App Signing (optional):")
    println("   - Update local.properties with your signing configuration")
    if (config.iosTeamId == null) {
        println("   - Set your Apple development team in Xcode (apps-ios), or pass iosTeamId to personalize()")
    }
    println("\n5. Review Changes:")
    println("   - Check all modified files with: git status")
    println("   - Test the build: $gradlewCommand build")
    println("\n" + "=".repeat(60))
}

fun personalize(
    appName: String,
    rootUsers: Set<String>,
    packageName: String = "com.${appName.camelCase()}",
    appStoreTesterEmail: String = "appstoretester@${packageName.split('.').take(2).reversed().joinToString(".")}",
    iosTeamId: String? = null,
) =
    personalize(Config(appName, packageName, rootUsers, appStoreTesterEmail, iosTeamId))

// TEMPLATE TODO: Replace the values below with your own, then uncomment and run:
//   kotlinc -script personalize.main.kts
//
// personalize(
//     appName = "My Awesome App",
//     packageName = "com.mycompany.myapp",
//     rootUsers = setOf("admin@mycompany.com"),
//     appStoreTesterEmail = "appstoretester@mycompany.com",
//     iosTeamId = "ABCDE12345" // Optional: your Apple Developer team ID
// )