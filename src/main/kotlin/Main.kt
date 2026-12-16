import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.gson.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.auth.jwt.*
import io.ktor.server.cio.*
import io.ktor.server.engine.*
import io.ktor.server.plugins.*
import io.ktor.server.plugins.bodylimit.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.statuspages.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.util.escapeHTML
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant

private data class Credentials(val login: String?, val password: String?)
private data class Note(val text: String?)
private fun ApplicationCall.owner() = principal<JWTPrincipal>()!!.payload.subject!!

fun main() {
    val secret = requireNotNull(System.getenv("JWT_SECRET"))
    require(secret.toByteArray().size >= 32)
    val algorithm = Algorithm.HMAC256(secret)
    val db = Database(System.getenv("DB_PATH") ?: "notes.db", requireNotNull(System.getenv("DEMO_PASSWORD")))
    embeddedServer(CIO, host = "127.0.0.1", port = System.getenv("PORT")?.toInt() ?: 8081) {
        install(ContentNegotiation) { gson() }
        install(RequestBodyLimit) { bodyLimit { 65536L } }
        install(StatusPages) {
            exception<BadRequestException> { call, _ -> call.respond(HttpStatusCode.BadRequest) }
        }
        install(Authentication) {
            jwt {
                verifier(JWT.require(algorithm).withIssuer("notes").withClaimPresence("exp").build())
                validate { if (!it.payload.subject.isNullOrBlank()) JWTPrincipal(it.payload) else null }
            }
        }
        routing {
            post("/auth/login") {
                val (login, password) = call.receive<Credentials>()
                if (login.isNullOrBlank() || password.isNullOrEmpty() || password.toByteArray().size > 72)
                    return@post call.respond(HttpStatusCode.BadRequest)
                if (!withContext(Dispatchers.IO) { db.valid(login, password) })
                    return@post call.respond(HttpStatusCode.Unauthorized)
                val token = JWT.create().withIssuer("notes").withSubject(login)
                    .withExpiresAt(Instant.now().plusSeconds(3600)).sign(algorithm)
                call.respond(mapOf("token" to token))
            }
            authenticate {
                route("/api/data") {
                    get {
                        val owner = call.owner()
                        val notes = withContext(Dispatchers.IO) { db.list(owner) }
                        call.respond(notes.map { Note(it.escapeHTML()) })
                    }
                    post {
                        val text = call.receive<Note>().text
                        if (text.isNullOrBlank() || text.length > 4000) return@post call.respond(HttpStatusCode.BadRequest)
                        val owner = call.owner()
                        withContext(Dispatchers.IO) { db.add(owner, text) }
                        call.respond(HttpStatusCode.Created, Note(text.escapeHTML()))
                    }
                }
            }
        }
    }.start(wait = true)
}
