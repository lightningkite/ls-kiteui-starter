#!/usr/bin/env kotlin

/**
 * Turns this template into your app: renames the package, the project and the app everywhere.
 *
 * 1. Commit or back up your work: this changes most files.
 * 2. Fill in and uncomment the call at the bottom of this file.
 * 3. Run: kotlinc -script personalize.main.kts
 */

import java.io.File

fun personalize(
    appName: String,
    packageName: String,
    rootUsers: Set<String>,
    appStoreTesterEmail: String = "appstoretester@${packageName.split('.').take(2).reversed().joinToString(".")}",
    iosTeamId: String? = null,
) {
    // The name goes unescaped into Kotlin, XML and Xcode files.
    require(appName.matches(Regex("[\\p{L}\\p{N} ._-]+"))) { "appName may only contain letters, digits, spaces, '.', '_' and '-'; change the displayed name by hand afterwards." }
    require(packageName.matches(Regex("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+"))) { "packageName must look like com.mycompany.myapp" }
    require(rootUsers.isNotEmpty()) { "Give at least one root user, or nobody can administer the app." }

    val oldPackage = "com.lightningkite.lskiteuistarter"
    val simpleName = packageName.substringAfterLast('.')
    val nameWords = appName.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
    val kebabName = nameWords.joinToString("-") { it.lowercase() }
    val xcodeProjectName = nameWords.joinToString("") { word -> word.replaceFirstChar { it.uppercase() } }

    fun projectFiles() = File(".").walk()
        .onEnter { it.name !in setOf(".git", ".gradle", ".idea", ".kotlin", "build", "node_modules", "Pods", "local", "worktrees") }
        .filter { it.name != "personalize.main.kts" && it.name != "init.sh" }

    val userEndpoints = File("server/src/main/kotlin/com/lightningkite/lskiteuistarter/api/data/UserEndpoints.kt")
    val rootUserLine = """        // Replace this before the first deployment, since this task runs only once: example.com gets no mail, so on a real server nobody can sign in as this user.
        root("root@example.com".toEmailAddress())"""
    val testerEmail = "appstoretester@lightningkite.com"
    check(userEndpoints.exists()) { "This project has already been renamed, by this script or init.sh. Make further changes by hand." }
    val userEndpointsText = userEndpoints.readText()
    check(rootUserLine in userEndpointsText && testerEmail in userEndpointsText) { "$userEndpoints no longer has the lines this script replaces; update the script." }
    userEndpoints.writeText(
        userEndpointsText
            .replace(rootUserLine, rootUsers.joinToString("\n") { """        root("$it".toEmailAddress())""" })
            .replace(testerEmail, appStoreTesterEmail)
    )

    println("Removing the template's Firebase project...")
    val firebaseValue = Regex("""((?:apiKey|authDomain|projectId|storageBucket|messagingSenderId|appId|vapidKey)(?:"])?\s*[:=]\s*)"[^"]*"""")
    for (path in listOf(
        "apps/src/jsMain/kotlin/com/lightningkite/lskiteuistarter/app/utils/fcmSetup.js.kt",
        "apps/src/jsMain/resources/public/firebase-messaging-sw.js",
    )) {
        val file = File(path)
        val text = file.readText()
        check(firebaseValue in text) { "$path no longer has the Firebase values this script clears; update the script." }
        file.writeText(text.replace(firebaseValue) { "${it.groupValues[1]}\"\"" })
    }
    File("apps-android/google-services.json").delete()

    println("Renaming to $appName ($packageName)...")
    for (file in projectFiles().filter { it.isFile && it.canRead() }) {
        val bytes = file.readBytes()
        if (0.toByte() in bytes) continue // Binary
        val text = bytes.decodeToString()
        // iOS bundle identifiers can't contain underscores.
        val packageHere = if (file.name == "project.pbxproj") packageName.replace('_', '-') else packageName
        val renamed = text
            .replace(oldPackage, packageHere)
            .replace(oldPackage.replace('.', '/'), packageName.replace('.', '/'))
            .replace("LS KiteUI Starter", appName)
            .replace("LSKiteUIStarter", xcodeProjectName)
            .replace("ls-kiteui-starter", kebabName)
            .replace("Lskiteuistarter", simpleName.replaceFirstChar { it.uppercase() })
            .replace("lskiteuistarter", simpleName)
            .let {
                if (iosTeamId != null && file.name == "project.pbxproj") it.replace(Regex("DEVELOPMENT_TEAM = [^;]*;"), "DEVELOPMENT_TEAM = $iosTeamId;")
                else it
            }
        if (renamed != text) file.writeText(renamed)
    }

    println("Moving files...")
    for (directory in projectFiles().filter { it.isDirectory && it.endsWith(oldPackage.replace('.', '/')) }.toList()) {
        val sourceRoot = directory.parentFile.parentFile.parentFile
        val moving = File(sourceRoot, ".personalize-moving")
        val destination = File(sourceRoot, packageName.replace('.', '/'))
        move(directory, moving)
        directory.parentFile.delete() // com/lightningkite and com, if now empty
        directory.parentFile.parentFile.delete()
        destination.parentFile.mkdirs()
        move(moving, destination)
    }
    for (file in projectFiles().filter { it.name.startsWith("Lskiteuistarter") }.toList())
        move(file, File(file.parentFile, file.name.replace("Lskiteuistarter", simpleName.replaceFirstChar { it.uppercase() })))
    move(File("apps-ios/LSKiteUIStarter.xcodeproj"), File("apps-ios/$xcodeProjectName.xcodeproj"))
    File("apps-ios/LSKiteUIStarter.xcworkspace").deleteRecursively() // Generated by CocoaPods under the old name

    println("Done. Continue with SETUP.md.")
}

fun move(from: File, to: File) = check(from.renameTo(to)) { "Could not move $from to $to" }

// TEMPLATE TODO: Fill in your own values and uncomment.
//
// personalize(
//     appName = "My Awesome App",
//     packageName = "com.mycompany.myapp",
//     rootUsers = setOf("admin@mycompany.com"),
//     appStoreTesterEmail = "appstoretester@mycompany.com",
//     iosTeamId = "ABCDE12345", // Optional: your Apple Developer team ID
// )
