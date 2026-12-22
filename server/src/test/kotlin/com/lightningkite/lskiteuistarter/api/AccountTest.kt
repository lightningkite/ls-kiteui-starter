package com.lightningkite.lskiteuistarter.api

import com.lightningkite.lightningserver.NotFoundException
import com.lightningkite.lightningserver.auth.testAuth
import com.lightningkite.lightningserver.runtime.test.TestRunner
import com.lightningkite.lightningserver.runtime.test.execute
import com.lightningkite.lightningserver.runtime.test.testBlocking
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
import kotlin.test.assertFailsWith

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
}
