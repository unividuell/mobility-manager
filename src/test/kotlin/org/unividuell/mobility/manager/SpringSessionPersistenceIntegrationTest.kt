package org.unividuell.mobility.manager

import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.HttpHeaders
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.session.Session
import org.springframework.session.SessionRepository
import org.springframework.session.web.http.CookieSerializer
import org.springframework.session.web.http.CookieSerializer.CookieValue
import org.springframework.test.context.ActiveProfiles
import java.time.Duration

/**
 * Proves that HTTP sessions are persisted to SQLite (spring-session-jdbc), which is
 * what lets a logged-in user survive an app restart. A session attribute is written
 * as a BLOB and read back through a fresh repository query.
 *
 * We work through the [SessionRepository] interface: the wired bean is
 * JdbcIndexedSessionRepository whose JdbcSession type is package-private and so
 * can't be named in Kotlin. The generic helper captures the repository's session
 * type from the `*` projection.
 */
// A real server: in a mock web environment Boot treats the app as a WAR deployment and takes the
// session timeout and cookie from the servlet container instead of server.servlet.session.*.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class SpringSessionPersistenceIntegrationTest @Autowired constructor(
    private val sessions: SessionRepository<*>,
    private val cookies: CookieSerializer,
) {

    @Test
    fun `a session attribute round-trips through the SQLite-backed store`() {
        roundTrip(sessions)
    }

    @Test
    fun `a session stays valid for 60 idle days`() {
        sessions.createSession().maxInactiveInterval shouldBe Duration.ofDays(60)
    }

    @Test
    fun `the session cookie outlives the browser`() {
        val response = MockHttpServletResponse()
        cookies.writeCookieValue(CookieValue(MockHttpServletRequest(), response, "id"))

        response.getHeader(HttpHeaders.SET_COOKIE) shouldContain "Max-Age=${Duration.ofDays(400).seconds}"
    }

    private fun <S : Session> roundTrip(repo: SessionRepository<S>) {
        val session = repo.createSession()
        session.setAttribute("greeting", "hello")
        repo.save(session)

        val loaded = repo.findById(session.id)
        loaded.shouldNotBeNull()
        loaded.getAttribute<String>("greeting") shouldBe "hello"

        repo.deleteById(session.id)
        repo.findById(session.id).shouldBeNull()
    }
}
