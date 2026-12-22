package com.lightningkite.lskiteuistarter.api.data

import com.lightningkite.lightningserver.auth.id
import com.lightningkite.lightningserver.auth.require
import com.lightningkite.lightningserver.definition.PreDeployTask
import com.lightningkite.lightningserver.definition.builder.ServerBuilder
import com.lightningkite.lightningserver.runtime.now
import com.lightningkite.lightningserver.sessions.PasswordSecret
import com.lightningkite.lightningserver.sessions.subjectId
import com.lightningkite.lightningserver.typed.ModelRestEndpoints
import com.lightningkite.lightningserver.typed.ModelRestEndpointsAndUpdatesWebSocket.Companion.plus
import com.lightningkite.lightningserver.typed.ModelRestUpdatesWebSocket
import com.lightningkite.lightningserver.typed.auth
import com.lightningkite.lightningserver.typed.modelInfo
import com.lightningkite.lightningserver.typed.predeployOnce
import com.lightningkite.lskiteuistarter.*
import com.lightningkite.lskiteuistarter._id
import com.lightningkite.lskiteuistarter.api.Server
import com.lightningkite.lskiteuistarter.api.UserAuth
import com.lightningkite.lskiteuistarter.api.UserAuth.RoleCache.userRole
import com.lightningkite.lskiteuistarter.email
import com.lightningkite.lskiteuistarter.role
import com.lightningkite.services.data.EmailAddress
import com.lightningkite.services.data.toEmailAddress
import com.lightningkite.services.database.Condition
import com.lightningkite.services.database.ModelPermissions
import com.lightningkite.services.database.Modification
import com.lightningkite.services.database.Table
import com.lightningkite.services.database.eq
import com.lightningkite.services.database.findOne
import com.lightningkite.services.database.insertOne
import com.lightningkite.services.database.inside
import com.lightningkite.services.database.or
import com.lightningkite.services.database.updateRestrictions
import kotlin.uuid.Uuid

object UserEndpoints : ServerBuilder() {

    // ----- Model Info -----

    val info = Server.database.modelInfo(
        auth = UserAuth.require(),
        tableName = "User",
        permissions = {
            val allowedRoles = UserRole.entries.filter { it <= auth.userRole() }

            val admin: Condition<User> =
                if (auth.userRole() >= UserRole.Admin) User.role inside allowedRoles
                else Condition.Never

            val self = User._id eq auth.id

            ModelPermissions(
                create = admin,
                read = admin or self,
                update = admin or self,
                updateRestrictions = updateRestrictions {
                    // Whoever receives this email can sign in as this user.
                    it.email.requires(admin)
                    it.role.requires(admin) { it.inside(allowedRoles) }
                },
                delete = admin or self,
            )
        }
    )

    val User.Companion.info get() = this@UserEndpoints.info

    // ----- EndPoints -----

    val rest = path.path("rest") include ModelRestEndpoints(info) + ModelRestUpdatesWebSocket(info, User.email)

    // ----- Tasks and Schedules -----

    private suspend fun Table<User>.init(user: User): User =
        findOne(User.email eq user.email) ?: insertOne(user)

    private val appStoreTesterId = User.ID(Uuid.parse("f00ffbaa-abf9-497d-a75a-442f1c77c1e9"))
    val User.ID.Companion.AppStoreTester get() = appStoreTesterId

    // Runs at every deployment, so setting, changing or removing the password takes effect.
    val initAppStoreTester = path.path("initAppStoreTester") bind PreDeployTask {
        val tester = User(
            _id = User.ID.AppStoreTester,
            email = "appstoretester@lightningkite.com".toEmailAddress(),
            name = "AppStoreTester",
            role = UserRole.User
        )
        info.table().upsertOne(User._id eq tester._id, Modification { it.email assign tester.email }, tester)
        val passwords = UserAuth.password.modelInfo.table()
        passwords.deleteManyIgnoringOld(PasswordSecret.subjectId eq tester._id.toString())
        Server.appStoreTesterPassword()?.let { password ->
            passwords.insertOne(
                PasswordSecret(
                    subjectId = tester._id.toString(),
                    subjectType = "User",
                    hash = password, // Hashed by the table
                    hint = "Given to you with the review instructions",
                    establishedAt = now()
                )
            )
        }
    }

    val initAdminUsers = path.path("initAdminUser") bind predeployOnce(Server.database) {
        suspend fun root(
            email: EmailAddress,
            id: Uuid = Uuid.random()
        ): User = info.table().init(
            User(
                _id = User.ID(id),
                email = email,
                name = email.raw.substringBefore('@').substringBefore('+'),
                role = UserRole.Root
            )
        )

        // Replace this before the first deployment, since this task runs only once: example.com gets no mail, so on a real server nobody can sign in as this user.
        root("root@example.com".toEmailAddress())
    }
}