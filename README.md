# Личные заметки

REST API на Kotlin/JVM и Ktor. SQLite хранит учётные записи и заметки в файле `notes.db`. Сервер слушает только 127.0.0.1. Порт задаёт `PORT`, путь к базе — `DB_PATH`.

## Запуск

Нужны JDK 21, OpenSSL, curl с поддержкой `--json` и jq. В первом терминале задайте пароль demo длиной от 8 до 72 байт. При повторном запуске существующий хеш сохраняется.

```bash
export JWT_SECRET=$(openssl rand -hex 32)
export DEMO_PASSWORD='local-demo-2026'
./gradlew run
```

## Вызовы API

Во втором терминале получите JWT через `POST /auth/login` (200). Подставьте пароль, указанный при первом запуске.

```bash
url=http://127.0.0.1:8081
token=$(curl -fsS "$url/auth/login" \
  --json '{"login":"demo","password":"local-demo-2026"}' | jq -er .token)
auth="Authorization: Bearer $token"
```

`POST /api/data` создаёт заметку (201). `GET /api/data` возвращает массив заметок владельца в порядке создания (200). Без токена оба маршрута возвращают 401.

```bash
curl -i "$url/api/data" -H "$auth" --json '{"text":"<b>test</b>"}'
curl -i "$url/api/data" -H "$auth"
curl -i "$url/api/data"
```

## Защита

- **SQLi.** В Database.kt текст запросов фиксирован. JDBC PreparedStatement связывает логин, владельца и текст с параметрами `?` через setString. Условие `WHERE owner = ?` ограничивает выборку владельцем из проверенного JWT.
- **XSS.** В базе хранится исходный текст. Перед обоими ответами Ktor escapeHTML экранирует специальные символы. После разбора JSON строка `<b>test</b>` выглядит как `&lt;b&gt;test&lt;/b&gt;`. Клиенту следует выводить данные через textContent.
- **Вход.** bcrypt генерирует соль и вычисляет хеш с фактором стоимости 12. В базе хранится строка bcrypt с солью и хешем. Неверный пароль и неизвестный логин дают одинаковый статус 401.
- **JWT.** Сервер подписывает токен алгоритмом HS256. Секрет берётся из окружения и должен содержать минимум 32 байта. Middleware проверяет подпись, издателя notes, срок действия exp (один час) и наличие логина sub. Смена секрета аннулирует старые токены.

## Проверки

`./gradlew installDist && bash check.sh` запускает сервер на порту 18763 с временной базой и проверяет ответы через curl. Скрипт удаляет базу после завершения.

При каждом push и pull request GitHub Actions запускает Semgrep с правилами p/kotlin (SAST), сборку, проверку API и OWASP Dependency-Check (SCA). Сканер проверяет JAR-файлы из `build/install/notes/lib` по данным NVD. Находки Semgrep и уязвимости с оценкой CVSS от 9 блокируют сборку.

В [GitHub Actions](https://github.com/serezk4-itmo/infobez-lab1/actions/workflows/ci.yml) откройте запуск и скачайте артефакты `semgrep` (JSON) и `dependency-check` (HTML и JSON).
