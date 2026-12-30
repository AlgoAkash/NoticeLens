# NoticeLens

NoticeLens is a revision-aware campus deadline dashboard for OpenVerse ’26. The project aims to help students follow campus notices, understand deadline changes, and keep track of the latest information.

## Team

- Akash Kumar
- Dilip Bairwa
- Aditya Kharwar

## Project status

NoticeLens includes PDF upload and review, structured exam extraction, revision history, a personalized dashboard, alerts, calendar exports and original PDF previews. Student profiles and completion marks are stored in the current browser. Authentication, shared student accounts and email delivery are not implemented.

## Technology stack

| Area | Technology |
| --- | --- |
| Frontend | React, Vite, TypeScript, Tailwind CSS, React Router, Lucide |
| Backend | Java 21, Spring Boot, Spring Web, Spring Data JPA, Bean Validation, Maven |
| Database | PostgreSQL 17, Docker Compose, Flyway |
| PDF processing | Apache PDFBox, local Tesseract OCR |
| Version control | Git |

### Large PDF processing

PDFBox extracts pages in batches of 10 by default, retaining original page numbers.
The default maximum is 150 pages and 600,000 extracted characters, including
page separators. Set `PDF_MAX_PAGES`, `PDF_BATCH_SIZE`, and
`PDF_MAX_TEXT_CHARACTERS` in the backend environment to configure these limits.
Restart Spring Boot after changing them.

The upload size limit remains 10 MB and the structured event limit remains 2,000.
Batching bounds page processing, while the final text and event records are
still collected for review and saving. Oversized documents are rejected without
partial results. Image-only pages and pages with sparse text and embedded images
are processed with Tesseract when OCR is enabled. Review dates and codes against
the original PDF because OCR can introduce errors.

### OCR setup

Install Tesseract and English language data on the machine running Spring Boot.
On macOS, use `brew install tesseract`. Check `tesseract --version` and
`tesseract --list-langs`. The deployment backend image includes Tesseract and English data.

Configure `OCR_ENABLED`, `OCR_EXECUTABLE`, `OCR_LANGUAGE`, `OCR_DPI`,
`OCR_MAX_PAGES`, `OCR_TIMEOUT_SECONDS` and `OCR_MAX_PIXELS` in the backend
environment. Defaults are in `.env.example`. Install additional language data
before selecting another language. OCR runs one page at a time with timeout and
pixel limits. Complex layouts and low-quality scans may need manual correction.

To run the optional real Tesseract integration test after installing it, run
`OCR_INTEGRATION_TEST=true ./mvnw test` from `backend` with the database
environment loaded. The standard test suite also checks the OCR process
integration using a test executable.

### Original PDFs

Uploaded PDFs are stored in PostgreSQL by SHA-256. The source viewer shows the
relevant row and can preview the original page. Older saved notices can attach
an original PDF when its extracted text matches the saved text. OCR uploads
require explicit review confirmation before saving.

## Hosted backend on Render and Neon

Deploy the `backend` directory as a Render Docker web service using its `Dockerfile`.
Use a separate Neon PostgreSQL database for hosted data. Configure the following
environment variables in Render's Environment settings, never in Git.

| Variable | Value |
| --- | --- |
| `DB_HOST` | Neon database hostname |
| `POSTGRES_PORT` | `5432` |
| `POSTGRES_DB` | Neon database name |
| `POSTGRES_USER` | Neon database role |
| `POSTGRES_PASSWORD` | Neon database password |
| `DB_SSLMODE` | `require` |

Render supplies `PORT` automatically. Flyway applies migrations on startup.
The API currently has no authentication. Use only disposable demo data for a
public deployment until access controls are implemented. Configure the frontend
host to proxy `/api` to the deployed backend before using the hosted UI.

## Local deployment

Create a private `.env` from `.env.example` and replace the placeholder password.

```bash
docker compose -f compose.deploy.yml up --build -d
docker compose -f compose.deploy.yml ps
```

Open http://127.0.0.1:8088 or the configured `APP_PORT`. The deployment uses a
separate PostgreSQL volume and binds the web port to loopback. Nginx serves the
built frontend and proxies API requests to Spring Boot.

Use `docker compose -f compose.deploy.yml down` to stop it. The database volume
is retained. Adding `-v` deletes the data.

This configuration is for local demonstrations. Before exposing it publicly,
configure authentication and authorization, TLS, rate limiting, backups and PDF
retention controls. Choose a hosting provider and environment before publishing.

## Directory structure

```text
NoticeLens/
├── frontend/
│   ├── src/
│   │   ├── components/
│   │   ├── pages/
│   │   ├── layouts/
│   │   ├── hooks/
│   │   ├── services/
│   │   ├── types/
│   │   ├── utils/
│   │   ├── main.tsx
│   │   └── styles.css
│   ├── .env.example
│   ├── index.html
│   ├── package.json
│   ├── package-lock.json
│   ├── tsconfig.json
│   └── vite.config.ts
├── backend/
│   ├── .mvn/wrapper/
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/com/noticelens/
│   │   │   │   ├── controller/
│   │   │   │   ├── service/
│   │   │   │   ├── repository/
│   │   │   │   ├── entity/
│   │   │   │   ├── dto/
│   │   │   │   ├── extraction/
│   │   │   │   ├── revision/
│   │   │   │   ├── config/
│   │   │   │   ├── exception/
│   │   │   │   └── NoticeLensApplication.java
│   │   │   └── resources/
│   │   │       └── application.properties
│   │   └── test/
│   ├── mvnw
│   ├── mvnw.cmd
│   └── pom.xml
├── docs/
├── demo-data/
├── docker-compose.yml
├── .env.example
├── .gitignore
└── README.md
```

Empty directories are retained with Git placeholder files.

## Prerequisites

- JDK 21, with `JAVA_HOME` pointing to it
- Node.js 22.12 or newer and npm
- Docker Engine or Docker Desktop with Docker Compose v2
- Git

The Maven wrapper downloads Maven 3.9.11 automatically. A separate Maven installation is optional. The first dependency installation and wrapper run require internet access.

## Installation

From the repository root, copy the environment templates and replace the database password with a local value.

```bash
cp .env.example .env
cp frontend/.env.example frontend/.env
cd frontend
npm ci
cd ..
```

Keep `.env` files private. The root file supplies Compose settings and backend database variables. The frontend variable is reserved for future integration. Vite exposes variables prefixed with `VITE_` to the browser, so never put secrets there.

## Start the development environment

Start PostgreSQL from the repository root.

```bash
docker compose up -d postgres
docker compose ps
```

In a Bash or Zsh terminal, export the root environment file before starting Spring Boot. Use shell-safe values in `.env` or quote values that contain shell metacharacters.

```bash
set -a
source .env
set +a
cd backend
./mvnw spring-boot:run
```

The backend listens on port  8080. On Windows, set the same environment variables in your shell and run `mvnw.cmd spring-boot:run` from `backend`.

In another terminal, from the repository root

```bash
cd frontend
npm run dev
```

Open the local URL printed by Vite, usually http://localhost:5173.

To verify builds

```bash
cd frontend
npm run build
cd ../backend
./mvnw clean package
```

To stop PostgreSQL, run `docker compose down` from the root. The named volume persists across restarts. Removing the volume deletes local database data.

## Database configuration

Compose publishes PostgreSQL on the loopback address and the configured `POSTGRES_PORT`. Spring uses `DB_HOST`, `POSTGRES_PORT`, `POSTGRES_DB`, `POSTGRES_USER`, and `POSTGRES_PASSWORD`. Hibernate schema generation is disabled. Flyway applies versioned migrations at startup.

## Roadmap

1. Add login, user-specific data ownership, and backend API authorization.
   Keep shared profiles behind explicit access controls.
2. Evaluate OCR accuracy on more scanned timetable layouts.
3. Add notification delivery and production monitoring.
4. Configure hosted deployment with backups and access controls.
