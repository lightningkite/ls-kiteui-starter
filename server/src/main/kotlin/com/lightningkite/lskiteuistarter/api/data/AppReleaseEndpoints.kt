package com.lightningkite.lskiteuistarter.api.data

import com.lightningkite.lightningserver.auth.noAuth
import com.lightningkite.lightningserver.auth.or
import com.lightningkite.lightningserver.auth.require
import com.lightningkite.lightningserver.definition.builder.ServerBuilder
import com.lightningkite.lightningserver.typed.*
import com.lightningkite.lskiteuistarter.*
import com.lightningkite.lskiteuistarter.api.*
import com.lightningkite.lskiteuistarter.api.UserAuth.RoleCache.userRole
import com.lightningkite.services.database.Condition
import com.lightningkite.services.database.ModelPermissions

object AppReleaseEndpoints : ServerBuilder() {

    // ----- Model Info -----

    val info = Server.database.modelInfo(
        auth = UserAuth.require() or noAuth, // The app checks for updates before anyone signs in.
        tableName = "AppRelease",
        permissions = {
            val admin: Condition<AppRelease> = Condition((authOrNull?.userRole() ?: UserRole.User) >= UserRole.Admin)
            ModelPermissions(read = Condition.Always, manage = admin)
        },
    )

    val AppRelease.Companion.info get() = this@AppReleaseEndpoints.info

    // ----- EndPoints -----

    val rest = path include ModelRestEndpoints(info)

    // ----- Tasks and Schedules -----
}