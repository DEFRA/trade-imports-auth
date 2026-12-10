# trade-imports-auth

The INS auth service. In the INS auth design it is the only OpenID Connect
client of IDM (Defra Customer Identity): it begins and completes each sign-in
for the INS front door, `trade-imports-ins-frontend`, and keeps the session.
It listens on port 8092.

Built from the CDP Java Spring Boot backend template.

* [Install MongoDB](#install-mongodb)
* [Inspect MongoDB](#inspect-mongodb)
* [Testing](#testing)
* [Running](#running)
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

Run the application:

```bash
IDM_CLIENT_SECRET=<its client secret at IDM> \
SESSION_SEALING_KEY=$(openssl rand -base64 32) \
mvn spring-boot:run
```

It does not start without `IDM_CLIENT_SECRET` and `SESSION_SEALING_KEY`, a
32-byte AES key in Base64 that seals each session key for the session cookie.
The other IDM settings default to the workspace stack's IDM stub on
`localhost:3200`; `application.yml` lists them.

### API

- `POST /sign-ins` begins a sign-in: it keeps the round trip for 10 minutes and
  answers with IDM's authorize URL and the binding value.
- `POST /sign-ins/completions` completes it: it uses the round trip up, checks
  the binding value, exchanges the code, validates the ID token and creates the
  session with the user's approved roles at the organisation they chose. It
  refuses with `404 sign-in-unknown`, or `422 sign-in-refused`,
  `access-refused` or `sign-in-inconsistent`.

[`docs/openapi/api-contract.locked.yaml`](docs/openapi/api-contract.locked.yaml)
describes the API, and is the contract the INS front door builds to.
`ApiContractIT` checks the service's paths, operation ids and property names
against it, so a change to the API changes that file in the same pull request.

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
