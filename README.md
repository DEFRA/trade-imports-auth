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
* [Build](#build)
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
./mvnw test
```

There are also application level tests run by running a full Spring Boot application backed
by [Testcontainers](https://testcontainers.com/).
These tests do not use mocking of any sort and read and write from the containerized database.

```bash
./mvnw clean verify
```

`DefaultProfileIT` starts the service the way CDP does: no Spring profile, only
the variables CDP sets (its `cdp-app-config` values and stand-ins for its
secrets), and a MongoDB that refuses any connection without TLS. Its certificate
is made by `keytool` when the test runs and handed over as
`TRUSTSTORE_CDP_ROOT_CA`, so the test fails if the service stops trusting the
CDP root certificate for MongoDB, or needs a setting CDP does not give it.

### Running

To sign someone in, run it in the trade-imports workspace's Docker stack, beside
the IDM stub, the INS front door and the routing proxy:

```bash
tim docker up --branch <your-branch> --with idm --with auth
```

The workspace's `docker/stack/AGENTS.md`, "Signing in end to end through the
auth service", says how to sign in as its test users.

To run it on its own against the stack's MongoDB and IDM stub (`tim docker up
--profile database --profile idm` in the workspace), from this repo:

```bash
IDM_CLIENT_SECRET=stack-auth-client-secret \
SESSION_SEALING_KEY=c3RhY2stb25seS1zZXNzaW9uLXNlYWxpbmcta2V5MzI= \
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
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

### Build

The Maven wrapper (`./mvnw`, Maven 3.10.3, checked against its SHA-256) runs
every build: CI, the Dockerfile and your own machine. `.java-version` names the
Java major CI and local tools use. The Dockerfile names the base image once, by
its full tag, in the `corretto` stage every other stage starts from, so
Dependabot can move it. `JavaVersionPinsTest` fails when `.java-version`,
`<java.version>` and the base image name different majors, and the `build-tools`
Enforcer execution requires Maven 3.9.0 or later and a JDK no older than
`<java.version>`.

The build fails on:

- a split Jackson 2 (`com.fasterxml.jackson`), Jackson 3 (`tools.jackson`) or
  BouncyCastle family (Enforcer `dependency-convergence`)
- a container image named in Java (Checkstyle). Each image the tests start is
  named once, in `src/test/resources/containers/<name>.Dockerfile`, where
  Dependabot moves its tag, and read through `ContainerImages.named`. The
  MockServer image takes its tag from `mockserver-client-java`'s release.
- an import from `com.fasterxml.jackson.databind` or `.core` (Checkstyle
  `noJackson2DataBinding`). springdoc and `aws-embedded-metrics` keep Jackson 2
  on the compile classpath, so such an import would still compile, but Spring
  Boot 4 supplies only Jackson 3 mappers. `com.fasterxml.jackson.annotation` is
  Jackson 3's annotation package too.

The service runs on Spring Boot 4.1, and takes Tomcat 11 and Testcontainers at
the versions Boot manages. `spring.jackson.use-jackson2-defaults` keeps Jackson
2's handling of the API's JSON, so a sign-in that leaves out `forceReselection`
still begins, and `spring.jackson.mapper.detect-parameter-names` turns back on
the one setting it turns off. Calls to IDM ask for no compressed answers.

The `Build and test` workflow runs on every pull request and before every
publish. Its `Log check` job runs each ECS log line the tests write to
`target/ecs-logs` through CDP's log pipeline, and fails when CDP would drop a
field or reject a line. `IdmThroughCdpProxyIT` points IDM discovery at an
unreachable HTTPS host and checks Squid logged the `CONNECT` to it, the way CDP
reaches IDM through `HTTP_PROXY`.

Publish submits the resolved Maven tree to GitHub's dependency graph, so
Dependabot alerts cover transitive dependencies.

### SonarCloud

This repo has no SonarCloud project yet, so no workflow runs a Sonar scan. Once
the project exists, add the Sonar analysis to the `Build and test` workflow, as
the other Java services run it.

### Dependabot

`tim deps dependabot trade-imports-auth --write`, in the trade-imports
workspace, generates [.github/dependabot.yml](.github/dependabot.yml). Change
the workspace's `config/dependency-sets.json` and regenerate it rather than
editing it by hand.

### About the licence

The Open Government Licence (OGL) was developed by the Controller of Her Majesty's Stationery
Office (HMSO) to enable
information providers in the public sector to license the use and re-use of their information under
a common open
licence.

It is designed to encourage use and re-use of information freely and flexibly, with only a few
conditions.
