import at.favre.lib.crypto.bcrypt.BCrypt
import java.sql.DriverManager

class Database(path: String, initialPassword: String) {
    private val url = "jdbc:sqlite:$path"
    private fun connect() = DriverManager.getConnection(url)

    init {
        require(initialPassword.toByteArray().size in 8..72)
        connect().use { db ->
            db.createStatement().use {
                it.executeUpdate("CREATE TABLE IF NOT EXISTS users (login TEXT PRIMARY KEY, hash TEXT NOT NULL)")
                it.executeUpdate("CREATE TABLE IF NOT EXISTS notes (id INTEGER PRIMARY KEY, owner TEXT NOT NULL REFERENCES users(login), body TEXT NOT NULL)")
            }
            db.prepareStatement("INSERT OR IGNORE INTO users VALUES ('demo', ?)").use {
                it.setString(1, BCrypt.withDefaults().hashToString(12, initialPassword.toCharArray()))
                it.executeUpdate()
            }
        }
    }

    fun valid(login: String, password: String): Boolean = connect().use { db ->
        db.prepareStatement("SELECT hash FROM users WHERE login = ?").use {
            it.setString(1, login)
            val hash = it.executeQuery().use { rows -> if (rows.next()) rows.getString(1) else return false }
            BCrypt.verifyer().verify(password.toCharArray(), hash).verified
        }
    }

    fun list(owner: String): List<String> = connect().use { db ->
        db.prepareStatement("SELECT body FROM notes WHERE owner = ? ORDER BY id").use {
            it.setString(1, owner)
            it.executeQuery().use { rows -> buildList { while (rows.next()) add(rows.getString(1)) } }
        }
    }

    fun add(owner: String, text: String) = connect().use { db ->
        db.prepareStatement("INSERT INTO notes(owner, body) VALUES (?, ?)").use {
            it.setString(1, owner)
            it.setString(2, text)
            it.executeUpdate()
        }
    }
}
