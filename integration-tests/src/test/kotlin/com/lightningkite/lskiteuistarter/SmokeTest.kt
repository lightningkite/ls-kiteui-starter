// Smoke tests validating the integration harness: real server (RAM DB) + KiteUI frontend in-process.
package com.lightningkite.lskiteuistarter

import com.lightningkite.lskiteuistarter.api.*
import com.lightningkite.lskiteuistarter.app.*
import com.lightningkite.lskiteuistarter.app.views.*

import com.lightningkite.kiteui.exceptions.installSmartHandlers
import com.lightningkite.kiteui.navigation.Page
import com.lightningkite.kiteui.navigation.pageNavigator
import com.lightningkite.kiteui.views.ElementWriter
import com.lightningkite.kiteui.views.direct.*
import com.lightningkite.lightningserver.LSError
import com.lightningkite.lightningserver.LsErrorException
import com.lightningkite.lightningserver.auth.accessTokenFromCookie
import com.lightningkite.lskiteuistarter.app.sdk.currentSession
import com.lightningkite.lskiteuistarter.app.sdk.installLoggedOutErrors
import com.lightningkite.reactive.context.invoke
import com.lightningkite.reactive.context.reactive
import com.lightningkite.lskiteuistarter.app.sdk.sessionCookieChanged
import com.lightningkite.reactive.context.await
import com.lightningkite.lskiteuistarter.app.views.HomePage
import com.lightningkite.lskiteuistarter.app.views.LoginPage
import com.lightningkite.lskiteuistarter.api.data.AppReleaseEndpoints
import com.lightningkite.lskiteuistarter.app.sdk.apiOverride
import com.lightningkite.services.database.Query
import com.lightningkite.services.database.insertOne
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SmokeTest {

    /** Unauthenticated: the login page renders its call-to-action. */
    @Test
    fun loginScreenRenders() = integrationTest(
        initialPage = LoginPage(),
    ) {
        waitForText("Sign in to get started")
    }

    /** Authenticated: a user lands on their home page. Proves seeding + real session + page render. */
    @Test
    fun authedUserSeesHome() = integrationTest(
        initialPage = HomePage(),
        setup = {
            val user = createUser()
            loginAs(user)
        },
    ) {
        waitForText("Welcome to your home page")
    }

    /**
     * Logged-out: navigating straight to a guarded page (HomePage) must bounce through LandingPage
     * to LoginPage instead of hanging: the guard resets the navigator during the render the
     * navigation itself caused. This is the one path the happy-path `authedUserSeesHome` test above
     * can't catch, since it only fires when logged out.
     */
    @Test
    fun loggedOutUserRedirectedFromHome() = integrationTest(
        initialPage = HomePage(),
    ) {
        waitForText("Sign in to get started")
    }

    /**
     * Session loss while already sitting on a guarded page (e.g. logged out in another tab) must also
     * redirect to LoginPage, not just the arrives-already-logged-out case above. Exercises the guard's continuous (not just initial) reactivity.
     */
    @Test
    fun sessionLossWhileOnHomeRedirectsToLogin() = integrationTest(
        initialPage = HomePage(),
        setup = {
            val user = createUser()
            loginAs(user)
        },
    ) {
        waitForText("Welcome to your home page")
        currentSession.await()!!.api.userAuth.terminateSession()
        sessionCookieChanged.value++
        waitForText("Sign in to get started")
    }

    /** The server ends the session while the app is open; the next request that fails with a 401 must lead to LoginPage. */
    @Test
    fun endedSessionErrorRedirectsToLogin() = integrationTest(
        initialPage = SessionEndedPage(),
        setup = {
            val user = createUser()
            loginAs(user)
        },
    ) {
        waitForText("Do something")
        currentSession.await()!!.api.userAuth.terminateSession()
        click(findClickable("Do something").single().path)
        waitForText("Sign in to get started")
    }

    /** A 401 from something other than the main session, such as the Security page's short-lived login, isn't a logout. */
    @Test
    fun other401KeepsTheSession() = integrationTest(
        initialPage = SessionEndedPage(),
        setup = {
            val user = createUser()
            loginAs(user)
        },
    ) {
        waitForText("Do something")
        click(findClickable("Fail with 401").single().path)
        waitForText("Please sign in again to continue.")
        assertNotNull(currentSession.await())
        waitForText("Do something")
    }

    private class SessionEndedPage : Page {
        override fun ElementWriter.CanAddTheme.render() {
            context.exceptionHandlers.installSmartHandlers()
            context.exceptionHandlers.installLoggedOutErrors()
            reactive {
                if (currentSession() == null) context.pageNavigator.reset(LandingPage())
            }
            button {
                text("Do something")
                onClick { currentSession.await()!!.api.userAuth.accessTokenFromCookie().invoke() }
            }
            button {
                text("Fail with 401")
                onClick { throw LsErrorException(LSError(http = 401, message = "Expired")) }
            }
        }
    }

    @Test
    fun logoutEndsTheSession() = integrationTest(
        initialPage = HomePage(),
        setup = {
            val user = createUser()
            loginAs(user)
        },
    ) {
        waitForText("Welcome to your home page")
        click(findClickable("Logout").single().path)
        waitForText("Sign in to get started")
        // Asking again goes back to the server, which must no longer accept the cookie.
        sessionCookieChanged.value++
        assertNull(currentSession.await())
    }

    /** [com.lightningkite.lskiteuistarter.app.views.checkAppVersion] asks on launch, whether or not anyone is signed in. */
    @Test
    fun appReleasesAreReadableBeforeSigningIn() = integrationTest(
        initialPage = LoginPage(),
        setup = {
            AppReleaseEndpoints.info.table().insertOne(AppRelease(version = "1.0", platform = AppPlatform.iOS, requiredUpdate = true))
        },
    ) {
        assertEquals(listOf("1.0"), apiOverride.value!!.appRelease.query(Query()).map { it.version })
        assertFailsWith<LsErrorException> { apiOverride.value!!.appRelease.insert(AppRelease(version = "2.0", platform = AppPlatform.iOS, requiredUpdate = true)) }
    }

    @Test
    fun uploadsNeedASignedInUser() = integrationTest(initialPage = LoginPage()) {
        assertEquals(401, assertFailsWith<LsErrorException> { apiOverride.value!!.organization.logoUpload.getFileUploadUrl() }.error.http)
    }
}
