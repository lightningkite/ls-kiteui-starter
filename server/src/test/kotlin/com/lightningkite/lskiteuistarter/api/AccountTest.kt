package com.lightningkite.lskiteuistarter.api

import com.lightningkite.lightningserver.BadRequestException
import com.lightningkite.lightningserver.NotFoundException
import com.lightningkite.lightningserver.auth.testAuth
import com.lightningkite.lightningserver.encryption.checkAgainstHash
import com.lightningkite.lightningserver.runtime.test.TestRunner
import com.lightningkite.lightningserver.runtime.test.execute
import com.lightningkite.lightningserver.runtime.test.executePreDeployTasks
import com.lightningkite.lightningserver.runtime.test.testBlocking
import com.lightningkite.lightningserver.sessions.hash
import com.lightningkite.lightningserver.sessions.proofs.IdentificationAndPassword
import com.lightningkite.lightningserver.settings.set
import com.lightningkite.lightningserver.typed.test
import com.lightningkite.lskiteuistarter.*
import com.lightningkite.lskiteuistarter.api.data.FcmTokenEndpoints
import com.lightningkite.lskiteuistarter.api.data.UserEndpoints
import com.lightningkite.services.data.toEmailAddress
import com.lightningkite.services.database.*
import kotlinx.coroutines.flow.toList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class AccountTest {

    private fun serverTest(block: suspend context(TestRunner<Server>) () -> Unit) =
        Server.testBlocking(settings = { database set Database.Settings("ram") }) { block() }

    context(_: TestRunner<Server>)
    private suspend fun user(name: String, role: UserRole = UserRole.User): User = execute {
        UserEndpoints.info.table().insertOne(User(email = "$name@test.com".toEmailAddress(), name = name, role = role))
    }

    context(_: TestRunner<Server>)
    private suspend fun allUsers(): List<User> = execute { UserEndpoints.info.table().find(Condition.Always).toList() }

    @Test
    fun deviceTokensKeepTheirUser() = serverTest {
        val owner = user("owner")
        val other = user("other")
        val token = FcmTokenEndpoints.rest.insert.test(UserAuth.testAuth(owner), FcmToken(FcmToken.ID("device"), owner._id))

        assertFailsWith<NotFoundException> {
            FcmTokenEndpoints.rest.modify.test(token._id, UserAuth.testAuth(owner), Modification<FcmToken> { it.user assign other._id })
        }
        assertFailsWith<NotFoundException> {
            FcmTokenEndpoints.rest.replace.test(token._id, UserAuth.testAuth(owner), token.copy(user = other._id))
        }

        // Signing in as someone else on the same device does move it.
        FcmTokenEndpoints.registerEndpoint.test(UserAuth.testAuth(other), token._id)
        assertEquals(other._id, execute { FcmTokenEndpoints.info.table().get(token._id) }?.user)
    }

    @Test
    fun usersKeepTheirEmail() = serverTest {
        val user = user("user")
        val newEmail = "new@test.com".toEmailAddress()
        assertFailsWith<NotFoundException> {
            UserEndpoints.rest.endpoints.modify.test(user._id, UserAuth.testAuth(user), Modification<User> { it.email assign newEmail })
        }
        assertFailsWith<NotFoundException> {
            UserEndpoints.rest.endpoints.replace.test(user._id, UserAuth.testAuth(user), user.copy(email = newEmail))
        }

        val admin = user("admin", UserRole.Admin)
        val updated = UserEndpoints.rest.endpoints.modify.test(user._id, UserAuth.testAuth(admin), Modification<User> { it.email assign newEmail })
        assertEquals(newEmail, updated.email)
    }

    @Test
    fun adminsManageUsersUpToTheirOwnRole() = serverTest {
        val admin = user("admin", UserRole.Admin)
        val root = user("root", UserRole.Root)
        val auth = UserAuth.testAuth(admin)
        val rest = UserEndpoints.rest.endpoints
        assertFails { rest.modify.test(root._id, auth, Modification<User> { it.name assign "changed" }) }
        assertFails { rest.modify.test(admin._id, auth, Modification<User> { it.role assign UserRole.Root }) }
        assertFails { rest.replace.test(root._id, auth, root.copy(role = UserRole.User)) }
        assertFails { rest.upsert.test(root._id, auth, root.copy(role = UserRole.User)) }
        assertFails { rest.insert.test(auth, User(email = "new@test.com".toEmailAddress(), name = "new", role = UserRole.Root)) }
        assertFails { rest.deleteItem.test(root._id, auth, Unit) }
        assertEquals(setOf(admin, root), allUsers().toSet())
    }

    @Test
    fun failedSignInCreatesNoUser() = serverTest {
        assertFailsWith<BadRequestException> {
            UserAuth.password.prove.test(null, IdentificationAndPassword("User", "email", "stranger@test.com", "wrong"))
        }
        assertEquals(emptyList(), allUsers())
    }

    @Test
    fun appStoreTesterHasNoPasswordByDefault() = serverTest {
        executePreDeployTasks()
        assertEquals(emptyList(), execute { UserAuth.password.modelInfo.table().find(Condition.Always).toList() })
    }

    @Test
    fun appStoreTesterPasswordFollowsTheSetting() = Server.testBlocking(settings = {
        database set Database.Settings("ram")
        appStoreTesterPassword set "current password"
    }) {
        executePreDeployTasks()
        execute {
            UserAuth.password.modelInfo.table().updateManyIgnoringResult(
                Condition.Always,
                Modification { it.hash assign "a hash from an earlier deployment" },
            )
        }
        executePreDeployTasks()
        val password = execute { UserAuth.password.modelInfo.table().find(Condition.Always).toList() }.single()
        assertTrue("current password".checkAgainstHash(password.hash))
    }
}
