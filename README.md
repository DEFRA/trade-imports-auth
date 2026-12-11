# trade-imports-auth

The INS auth service. In the INS auth design it is the only OpenID Connect
client of IDM (Defra Customer Identity): it begins and completes each sign-in
for the INS front door, `trade-imports-ins-frontend`, keeps the session, and
checks it for a frontend serving a page: today ins-administration's `/next/session`,
and the journey frontends in the design.
It listens on port 8092.

Built from the CDP Java Spring Boot backend template.

* [Docker Compose](#docker-compose)
* [MongoDB](#mongodb)
* [Inspect MongoDB](#inspect-mongodb)
* [Testing](#testing)
* [Running](#running)
* [API](#api)
* [Docker image](#docker-image)
* [SonarCloud](#sonarcloud)
* [Dependabot](#dependabot)

### Docker Compose

A Docker Compose template is in [compose.yml](compose.yml).

A local environment with:

- Floci for AWS services (S3, SQS)
- Redis
- MongoDB
- This service.
- A commented out frontend example.

```bash
docker compose --profile services up --build -d
```

A more extensive setup is available
in [github.com/DEFRA/cdp-local-environment](https://github.com/DEFRA/cdp-local-environment)

### MongoDB

#### MongoDB via Docker

Run infrastructure services (MongoDB, Floci, Redis):

```bash
docker compose --profile infra up -d
```

#### MongoDB locally

Alternatively install MongoDB locally:

- Install [MongoDB](https://www.mongodb.com/docs/manual/tutorial/#installation) on your local
  machine
- Start MongoDB:

```bash
sudo mongod --dbpath ~/mongodb-cdp
```

#### MongoDB in CDP environments

In CDP environments a MongoDB instance is already set up
and the credentials exposed as enviromment variables.

### Inspect MongoDB

To inspect the Database and Collections locally:

```bash
mongosh
```

You can use the CDP Terminal to access the environments' MongoDB.

### Testing

Run the tests with:

```bash
mvn test
```

There are also application level ests run by running a full Spring Boot application backed
by [Testcontainers](https://testcontainers.com/).
These tests do not use mocking of any sort and read and write from the containerized database.

```bash
mvn clean verify
```

### Running

To sign someone in, run it in the trade-imports workspace's Docker stack, beside
the IDM stub, the INS front door and the routing proxy:

```bash
tim docker up --branch <your-branch> --profile database --profile infrastructure --profile servicebus --profile stubs --profile backend --profile frontend --profile idm --profile auth
```

The workspace's `docker/stack/AGENTS.md`, "Signing in end to end through the
auth service", says how to sign in as its test users.

To run it on its own against the stack's MongoDB and IDM stub (`tim docker up
--profile database --profile idm` in the workspace), from this repo:

```bash
IDM_CLIENT_SECRET=stack-auth-client-secret \
SESSION_SEALING_KEY=c3RhY2stb25seS1zZXNzaW9uLXNlYWxpbmcta2V5MzI= \
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

These are the stack's local-only values. The service does not start without
`IDM_CLIENT_SECRET` and `SESSION_SEALING_KEY`, a 32-byte AES key in Base64 that
seals each session key for the session cookie. The other IDM settings default to
the stub on `localhost:3200`; `application.yml` lists them. With no IDM stub
running, sign-in answers 502 `idm-unavailable`.

### API

- `POST /sign-ins` begins a sign-in: it keeps the round trip for
  `SIGN_IN_ROUND_TRIP_LIFETIME` (10 minutes by default) and answers with IDM's
  authorize URL and the binding value.
- `POST /sign-ins/completions` completes it: it uses the round trip up, checks
  the binding value, exchanges the code, validates the ID token and creates the
  session with the user's approved roles at the organisation they chose. It
  refuses with `404 sign-in-unknown`, or `422 sign-in-refused`,
  `access-refused` or `sign-in-inconsistent`.
- `POST /sessions/checks` checks the session the sealed value in
  `Ins-Session-Token` names, for a frontend serving a page. It answers
  the user's name, organisation, approved roles and `lastSeenAt`, and refuses
  with `401 session-unknown` or `session-expired`. A session ends once unused for
  `SESSION_IDLE_LIFETIME` (30 minutes by default), or `SESSION_ABSOLUTE_LIFETIME`
  (8 hours) after sign-in. Only the user's own page load, as the browser's
  `Sec-Fetch-*` and `Accept` headers show it, passed on as `Ins-Browser-Fetch-Site`,
  `-Mode`, `-Dest` and `Ins-Browser-Accept`, moves `lastSeenAt` on.

IDM's discovery document and key set are kept for `IDM_METADATA_CACHE_TTL`.
When an ID token names a key the kept set lacks, as after IDM rotates its keys,
the key set is fetched again once before the token is refused.

[`docs/openapi/api-contract.locked.yaml`](docs/openapi/api-contract.locked.yaml)
describes the API, and is the contract the INS front door and the frontends
that check sessions build to. `ApiContractIT` checks the service's paths,
operation ids, tags, response codes, header parameters, error answers' schema,
property names and required properties against it, so a change to the API
changes that file in the same pull request.

### Docker image

The `production` stage meets what CDP asks of an image: it runs as `nobody`,
its `ENTRYPOINT` takes no arguments, and it carries `curl`, because ECS checks
the service's health with `curl -f http://localhost:8092/health` through a
shell. The image's own `HEALTHCHECK` is for running it outside ECS.

### SonarCloud

Example SonarCloud configuration are available in the GitHub Action workflows.

### Dependabot

We have added an example dependabot configuration file to the repository. You can enable it by
renaming
the [.github/example.dependabot.yml](.github/dependabot.yml) to `.github/dependabot.yml`

### About the licence

The Open Government Licence (OGL) was developed by the Controller of Her Majesty's Stationery
Office (HMSO) to enable
information providers in the public sector to license the use and re-use of their information under
a common open
licence.

It is designed to encourage use and re-use of information freely and flexibly, with only a few
conditions.
