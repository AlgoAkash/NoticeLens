# Start NoticeLens in VS Code

Open the `NoticeLens` project folder in VS Code. Open a terminal with
**Control + backtick** on macOS. Each command group below starts from the project root
unless noted otherwise.

## 1. Start PostgreSQL

For the existing Homebrew PostgreSQL database in `postgres.local`, run this
only when the database is stopped. The local configuration uses port 55440.

```bash
/opt/homebrew/opt/postgresql@17/bin/pg_ctl \
  -D "$PWD/postgres.local" \
  -l "$PWD/postgres.local/server.log" \
  -o "-h 127.0.0.1 -p 55440 -k $PWD/postgres.local" -w start
```

If you use Docker Compose instead, start PostgreSQL with
`docker compose up -d postgres`. Use one database instance per configured
port. Docker's volume is separate from `postgres.local`.

## 2. Start the backend

In terminal 1, load the local environment and start Spring Boot.

```bash
set -a
source .env
set +a
cd backend
./mvnw spring-boot:run
```

The backend listens on port 8080. Keep this terminal open.

## 3. Start the frontend

In terminal 2, install dependencies if needed and start Vite.

```bash
cd frontend
npm install
npm run dev
```

Keep this terminal open.

## 4. Open NoticeLens

- Frontend: http://127.0.0.1:5173/
- Backend: http://127.0.0.1:8080

The frontend proxies API requests to Spring Boot. Check
`http://127.0.0.1:5173/api/reviewed-notices` to verify the database-backed API.

## Stop services

Press **Control + C** in each application terminal. To stop the Homebrew
database, run from the project root.

```bash
/opt/homebrew/opt/postgresql@17/bin/pg_ctl -D "$PWD/postgres.local" -w stop
```

For Docker Compose, use `docker compose stop postgres`.

Keep `.env` private. If it is missing, copy `.env.example` to `.env` and
configure local credentials before starting the backend.
