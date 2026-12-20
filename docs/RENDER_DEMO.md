# Render Free demonstration

This is an isolated, synthetic demonstration. Do not connect an institutional database or use real student information. No cloud resources are created by this guide. Review Render's current [Free limits](https://render.com/docs/free) before creating resources.

## Database preparation

1. In the Render dashboard, create a **Free** PostgreSQL instance in the intended web service region. Set the database name to `campus_portal_cloud_demo`. Free databases expire after 30 days and have no managed backups. Disable external access after setup if it is not needed.
2. Use its default database owner as the migration identity. From a trusted workstation, connect to its external endpoint with `psql` over TLS. Create a separate unprivileged runtime login, and set its password using the interactive `\password` command. Do not put passwords in commands, Git or logs.

   ```sql
   CREATE ROLE campus_runtime LOGIN;
   \password campus_runtime
   REVOKE CREATE ON DATABASE campus_portal_cloud_demo FROM PUBLIC;
   REVOKE CREATE ON SCHEMA public FROM PUBLIC;
   CREATE SCHEMA portal AUTHORIZATION CURRENT_USER;
   GRANT CONNECT ON DATABASE campus_portal_cloud_demo TO campus_runtime;
   ```

3. Install Flyway CLI 11.20.3 with PostgreSQL support. From the project root, set `FLYWAY_URL` to the external JDBC URL for the dedicated database with `sslmode=require&currentSchema=portal`, `FLYWAY_USER` to the migration owner and `FLYWAY_PASSWORD` through a secure prompt or secret store. Set `FLYWAY_LOCATIONS=filesystem:src/main/resources/db/clean` and `FLYWAY_SCHEMAS=portal`. Run `flyway migrate` and `flyway validate`. Apply the grants as the owner.

   ```sh
   psql -X -v runtime=campus_runtime -v tenant=portal -f scripts/runtime-grants.sql
   ```

   Set the connection using `PGHOST`, `PGPORT`, `PGDATABASE`, `PGUSER` and `PGSSLMODE=require`; use an interactive password prompt. Clear temporary credential variables afterward. Repeat grants after future migrations before starting a new version.

## Web service

1. Create a **Web Service** from this repository, branch `main`, runtime **Docker**, plan **Free**, in the database region. Set the health check path to `/actuator/health`. The optional `render.yaml` defines only the web service; initialize the database and roles first. Blueprint import creates resources only when you explicitly approve it in Render.
2. Set the following environment variables in Render. Enter all passwords through the dashboard's secret fields. Never commit them.

| Variable | Setting |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `render` enables production security and the isolated demo seeder |
| `PORT` | Render supplies this automatically |
| `JAVA_TOOL_OPTIONS` | `-Xms32m -Xmx224m -Xss512k -XX:MaxMetaspaceSize=144m -XX:MaxDirectMemorySize=32m -XX:ReservedCodeCacheSize=48m -XX:+UseSerialGC -XX:ActiveProcessorCount=2` |
| `DB_URL` | `jdbc:postgresql://INTERNAL_HOST:5432/campus_portal_cloud_demo?sslmode=require&currentSchema=portal` |
| `DB_USERNAME`, `DB_PASSWORD` | Runtime login and its password |
| `MIGRATION_USERNAME`, `MIGRATION_PASSWORD` | Separate migration owner and its password |
| `RENDER_DEMO_ADMIN_PASSWORD`, `RENDER_DEMO_STUDENT_PASSWORD`, `RENDER_DEMO_TEACHER_PASSWORD` | Three distinct random passwords, at least 16 characters and at most 72 UTF-8 bytes each. Set before first startup |
| `RENDER_TRUSTED_PROXY_REGEX` | Tomcat regular expression matching only verified Render proxy peer addresses. Default trusts loopback only. Confirm actual peer addresses with Render before enabling forwarded-header trust |
| `GEMINI_ENABLED` | `false` by default |
| `GEMINI_MODEL`, `GEMINI_DAILY_BUDGET` | Optional model and request budget |
| `GEMINI_API_KEY` | Optional secret, only if Gemini is explicitly enabled |

Render's internal PostgreSQL TLS uses self-signed certificates and supports `sslmode=require`, which encrypts traffic without verifying server identity. Prefer the same-region internal endpoint. For external connections use a trusted CA and `sslmode=verify-full` where supported, and restrict external access. See [Render connection guidance](https://render.com/docs/postgresql-creating-connecting).

The first startup seeds `demo.admin`, `demo.student` and `demo.teacher` with the supplied passwords in a transaction. Restarting never resets passwords. Share demo credentials privately and rotate them if exposed. Do not reuse local demo credentials. The seeder refuses other database names and nonempty unrecognized schemas.

Render terminates HTTPS at its edge. Cookies are always Secure and HttpOnly. Forwarded headers are accepted only from configured Tomcat proxy peers. Verify HTTPS scheme handling and login after deployment. Do not set the proxy regex to `.*` or trust arbitrary clients. If Render cannot provide stable verified peer addresses, keep the default and verify that relative navigation and secure cookies work; scheme-aware behavior remains unverified.

## Checks and limitations

- Open the HTTPS URL, sign in as each role, and verify the dashboard and language/theme selectors. Check `/actuator/health` returns only status and that cookies have Secure and HttpOnly flags.
- Uploads and file download endpoints are disabled in this profile. Render Free has an ephemeral filesystem and no persistent disk. Do not use it for documents. Database changes last only for the lifetime of the free database.
- Hikari uses at most three runtime connections; Flyway opens separate connections. JVM caps leave headroom for native memory but 512 MB suitability requires observation under actual load. The free service sleeps after 15 minutes and has a slow cold start.
- Gemini still requires user consent and uses existing limits and local fallback. Keep it disabled unless a free API key and acceptable quota are available. No paid plan is required by the app.
- Spring Framework 6.2.19 matches [CVE-2026-59281](https://spring.io/security/cve-2026-59281/) (escaped binding errors), [CVE-2026-47890](https://spring.io/security/cve-2026-47890/) (SSE view fragments) and [CVE-2026-47884](https://spring.io/security/cve-2026-47884/) (XsltView with wildcard view resolution). The current application returns JSON validation errors and does not use SSE fragments or XsltView. These conditional paths were not found in the reviewed code. The 6.2.20 fix is listed as Enterprise Support Only. Reassess before exposing the service and after any relevant changes. This is not approval for real student data.
