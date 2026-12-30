# NoticeLens

NoticeLens is a planned revision-aware campus deadline dashboard for OpenVerse ’26. The project aims to help students follow campus notices, understand deadline changes, and keep track of the latest information.

## Team

- Akash Kumar
- Dilip Bairwa
- Aditya Kharwar

## Project status

The development environment is initialized. All product features below are **planned and unimplemented**.

- A dashboard for campus notices and upcoming deadlines
- PDF notice ingestion and text extraction
- Revision tracking and deadline change history
- Search and filtering for notices
- Optional email notifications

No business logic, application API endpoints, authentication, notice parsing, or email integration is included in this scaffold.

## Technology stack

| Area | Technology |
| --- | --- |
| Frontend | React, Vite, TypeScript, Tailwind CSS, React Router, Lucide |
| Backend | Java 21, Spring Boot, Spring Web, Spring Data JPA, Bean Validation, Maven |
| Database | PostgreSQL 17, Docker Compose, Flyway |
| PDF processing | Apache PDFBox |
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
partial results. Scanned PDFs require selectable text and are not OCR processed.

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

Open the local URL printed by Vite, usually http://localhost:5173. The page is a minimal startup shell.

To verify builds

```bash
cd frontend
npm run build
cd ../backend
./mvnw clean package
```

To stop PostgreSQL, run `docker compose down` from the root. The named volume persists across restarts. Removing the volume deletes local database data.

## Database configuration

Compose publishes PostgreSQL on the loopback address and the configured `POSTGRES_PORT`. Spring uses `DB_HOST`, `POSTGRES_PORT`, `POSTGRES_DB`, `POSTGRES_USER`, and `POSTGRES_PASSWORD`. Hibernate schema generation is disabled. Flyway and its PostgreSQL support are installed, with migrations disabled until versioned migrations are introduced. The scaffold creates no application tables.

## Roadmap

1. Define notice and revision data models and add versioned migrations.
2. Design and implement PDF ingestion and extraction.
3. Add revision detection and deadline history.
4. Build the dashboard, search, and filtering.
5. Evaluate notification delivery and add automated tests.

Each step is planned for a separate implementation task.
