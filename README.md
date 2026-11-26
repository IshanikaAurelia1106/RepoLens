# RepoLens — GitHub Repository Analytics & Management Platform

RepoLens is a full-stack GitHub analytics and engineering observability platform built with Java 21, Spring Boot 3, MySQL 8 (Flyway), and a modular HTML5/CSS3/ES6+ frontend with Chart.js.

## Features

- **Overview Dashboard**: Real-time summary KPIs calculated from MySQL records, repository & commit activity timelines, open vs. closed issues, merged vs. unmerged pull requests, language distribution, ranked contribution bars, latest contributions, community activity, and live database/sync health.
- **Repository Library & Details**: Search, filter (owner, language, starred, archived), sort (activity, stars, forks, name), grid/table views, pagination, Add Repository (`owner/repo`), Sync Repository, and an 8-tab Repository Detail view (Overview, Commits, Contributors, Issues, Pull Requests, Releases, Dependencies, Analytics).
- **Contributors**: Searchable, sortable contributor directory with dedicated contributor profile pages and 30-day activity charts.
- **Issues & Pull Requests**: Multi-filter explorers (open, closed, merged, draft, assigned to me, unassigned, labels, author, repository), merge rate statistics, and direct links to GitHub.
- **Commits & Releases**: Full-text commit explorer with SHA, branch, contributor, and date-range filters; release timeline with latest release indicators and release notes.
- **Dependencies**: Extracts package dependencies via GitHub's Dependency Graph SBOM endpoint with manifest parsing fallbacks (`package.json`, `pom.xml`, `requirements.txt`, `go.mod`, `Cargo.toml`) and Dependabot alert integration when permitted—displaying honest unavailable states when GitHub does not expose dependency data.
- **Engineering Analytics**: Date-range filters (`7d`, `30d`, `90d`, `12m`, custom), commit trends, repository growth, day-of-week & monthly heat trends, PR merge rates, average issue resolution time, repository comparison, and most active projects.
- **GitHub OAuth 2.0 & Scheduled Sync**: Signed OAuth state validation, AES-256-GCM encryption of GitHub tokens at rest, HttpOnly SameSite session cookies, CSRF protection, rate-limit tracking, retry logic, HMAC-SHA256 webhook verification, and configurable background sync intervals.
- **Notifications & Settings**: Persistent database notifications, sync audit logs, theme selector (`light`, `warm`, `dark`), and preference persistence.

## Architecture

- **Frontend (`frontend/`)**: Vanilla ES6+ modules, CSS custom properties, Chart.js 4, served via Nginx (same-origin `/api/*` proxy in Docker) or any static HTTP server.
- **Backend (`backend/`)**: Java 21, Spring Boot 3.3.5, Spring Web, Spring Data JPA, Spring Security, Spring Validation, Flyway, JJWT, MySQL Connector/J.
- **Database**: MySQL 8 with 12 relational tables managed by `V1__init_schema.sql`.

## Prerequisites

- **Docker & Docker Compose** (recommended), OR:
  - Java 21 (JDK 21+)
  - Maven 3.9+
  - MySQL 8.x
  - Python 3 or Node/Nginx to serve `frontend/` locally

## GitHub OAuth Application Setup

1. Open [GitHub Developer Settings → OAuth Apps](https://github.com/settings/developers) and click **New OAuth App**.
2. Set:
   - **Application name**: `RepoLens`
   - **Homepage URL**: `http://localhost:3000`
   - **Authorization callback URL**:
     - If using Docker Compose (Nginx proxy on port 3000): `http://localhost:3000/api/auth/github/callback`
     - If running backend directly on port 8080: `http://localhost:8080/api/auth/github/callback`
3. Copy the **Client ID** and generate a **Client Secret**.

## Environment Variables

Copy `.env.example` to `.env` and configure:

| Variable | Description |
| --- | --- |
| `MYSQL_HOST`, `MYSQL_PORT`, `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD` | MySQL 8 connection and initialization credentials |
| `SERVER_PORT` | Backend HTTP port (default `8080`) |
| `APP_FRONTEND_URL` | Frontend URL for post-OAuth redirect (`http://localhost:3000`) |
| `APP_CORS_ALLOWED_ORIGINS` | Comma-separated allowed CORS origins |
| `APP_JWT_SECRET` | 32+ character secret for signing HttpOnly session JWTs |
| `APP_TOKEN_ENCRYPTION_KEY` | 32+ character passphrase for AES-256-GCM token encryption at rest |
| `APP_COOKIE_SECURE` | Set `true` only behind HTTPS |
| `GITHUB_CLIENT_ID` | GitHub OAuth App Client ID |
| `GITHUB_CLIENT_SECRET` | GitHub OAuth App Client Secret |
| `GITHUB_REDIRECT_URI` | Must match your GitHub OAuth App callback URL |
| `GITHUB_WEBHOOK_SECRET` | Optional secret for verifying `X-Hub-Signature-256` on `/api/webhooks/github` |
| `APP_SYNC_POLL_MS` | Background sync scheduler poll interval in ms (default `300000`) |
| `APP_DEMO_MODE` | Optional `true`/`false` flag for isolated local development demo workspace |

## Running with Docker Compose (Recommended)

```bash
cp .env.example .env
# Edit .env with your secrets and GitHub OAuth credentials
docker compose up --build -d
```

- Frontend & proxied API: `http://localhost:3000`
- Backend health check: `http://localhost:8080/actuator/health`

## Running Manually (Local Development)

### 1. MySQL 8 Setup

```sql
CREATE DATABASE repolens CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'repolens_user'@'localhost' IDENTIFIED BY 'change_me_strong_db_password';
GRANT ALL PRIVILEGES ON repolens.* TO 'repolens_user'@'localhost';
FLUSH PRIVILEGES;
```

Flyway will automatically create all tables on backend startup from `backend/src/main/resources/db/migration/V1__init_schema.sql`.

### 2. Run the Backend

```bash
cd backend
export MYSQL_HOST=localhost MYSQL_PORT=3306 MYSQL_DATABASE=repolens \
       MYSQL_USER=repolens_user MYSQL_PASSWORD=change_me_strong_db_password \
       APP_JWT_SECRET="replace-with-a-random-64-char-hex-secret-key" \
       APP_TOKEN_ENCRYPTION_KEY="replace-with-a-strong-32-char-encryption-key" \
       GITHUB_CLIENT_ID="your_client_id" \
       GITHUB_CLIENT_SECRET="your_client_secret" \
       GITHUB_REDIRECT_URI="http://localhost:8080/api/auth/github/callback"
mvn spring-boot:run
```

### 3. Run the Frontend

```bash
cd frontend
python3 -m http.server 3000
```

Open `http://localhost:3000`.

## Running Tests

```bash
cd backend
mvn test
```

## Connecting GitHub & Synchronizing

1. Click **Connect GitHub via OAuth 2.0** on the onboarding screen.
2. Authorize RepoLens on GitHub; you will be redirected back to RepoLens with a secure HttpOnly session cookie.
3. Click **Sync Now** in the top navigation bar (or **Sync Repositories** on the Repositories page) to import repositories, contributors, commits, issues, pull requests, releases, and dependency manifests into MySQL.

## Common Errors & Solutions

- **`GitHub OAuth credentials not configured yet`**: Ensure `GITHUB_CLIENT_ID` and `GITHUB_CLIENT_SECRET` are set in `.env` and restart the backend container/process.
- **`redirect_uri_mismatch` from GitHub**: Verify `GITHUB_REDIRECT_URI` matches the exact callback URL registered in your GitHub OAuth App.
- **`Access denied for user` on MySQL**: Confirm `MYSQL_USER` and `MYSQL_PASSWORD` match the grants in MySQL (or reset the Docker volume with `docker compose down -v` if credentials changed after first boot).
- **`Dependencies UNAVAILABLE`**: Enable **Dependency graph** in your GitHub repository settings under *Code security and analysis*, or include a supported manifest (`package.json`, `pom.xml`, `requirements.txt`, `go.mod`, `Cargo.toml`).
