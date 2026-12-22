package com.lightningkite.lskiteuistarter.api.data

import com.lightningkite.lightningserver.ForbiddenException
import com.lightningkite.lightningserver.auth.id
import com.lightningkite.lightningserver.auth.noAuth
import com.lightningkite.lightningserver.auth.require
import com.lightningkite.lightningserver.definition.builder.ServerBuilder
import com.lightningkite.lightningserver.http.post
import com.lightningkite.lightningserver.pathing.arg1
import com.lightningkite.lightningserver.typed.*
import com.lightningkite.lskiteuistarter.*
import com.lightningkite.lskiteuistarter.api.Server
import com.lightningkite.lskiteuistarter.api.UserAuth
import com.lightningkite.lskiteuistarter.api.UserAuth.RoleCache.userRole
import com.lightningkite.services.database.*
import com.lightningkite.services.notifications.Notification
import com.lightningkite.services.notifications.NotificationData

object FcmTokenEndpoints : ServerBuilder() {

    // ----- Model Info -----

    val info = Server.database.modelInfo(
        auth = UserAuth.require(),
        tableName = "FcmToken",
        permissions = {
            val admin: Condition<FcmToken> = Condition(auth.userRole() >= UserRole.Admin)
            val mine = FcmToken.user eq auth.id
            ModelPermissions(
                create = admin or mine,
                read = admin or mine,
                update = admin or mine,
                // registerEndpoint is how a device moves to another user.
                updateRestrictions = updateRestrictions { it.user.cannotBeModified() },
                delete = admin or mine,
            )
        })

    // ----- EndPoints -----

    val rest = path include ModelRestEndpoints(info)

    val registerEndpoint = path.path("register").post bind ApiHttpHandler(
        summary = "Register Token",
        auth = UserAuth.require(),
        implementation = { id: FcmToken.ID ->
            info.table().upsertOne(
                FcmToken._id eq id,
                Modification { it.user assign auth.id },
                FcmToken(id, auth.id, userAgent = request.headers["User-Agent"]?.root ?: "?")
            )
        }
    )
    val clearEndpoint = rest.detailPath.path("clear").post bind ApiHttpHandler(
        summary = "Clear Token",
        auth = noAuth,
        implementation = { _: Unit ->
            info.table().deleteOneById(request.arg1)
        }
    )

    val testEndpoint = rest.detailPath.path("test").post bind ApiHttpHandler(
        summary = "Test In-App Notifications",
        auth = UserAuth.require(),
        implementation = { _: Unit ->
            val token = info.table().getOrNotFound(request.arg1)
            if (token.user != auth.id && auth.userRole() < UserRole.Admin) throw ForbiddenException("You don't own this token.")
            Server.notifications().send(
                listOf(token._id.raw), NotificationData(
                    notification = Notification(
                        title = "Test Notification",
                        body = "This is the test notification you requested.",
                        link = Server.webUrl()
                    )
                )
            )
            "Notification sent"
        }
    )

    // ----- Tasks and Schedules -----
}