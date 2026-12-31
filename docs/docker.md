# Docker Guide

Docker Compose provides the build tools, Java 21 runtime, and MongoDB, so Java, MongoDB, and Node.js do not need to be installed on the host. These instructions use Docker Compose v2 and work on Windows, macOS, and Linux. See the [Docker documentation](https://docs.docker.com/get-started/) for installation instructions.

> [!NOTE]
> Node.js is only needed to build the in-game handbook. The handbook is not required to run the server, and the handbook build process is currently broken.

## Setup

Create the Compose environment file:

```sh
cp .env.example .env
```

Edit `.env` to choose the Gradle/JDK, Node.js, Java runtime, and MongoDB image tags, or to change published ports. Compose reads `.env` automatically.

On Linux, the containers run as `ASTAPS_UID`:`ASTAPS_GID` (default `1000:1000`) and write to bind-mounted host directories. Set both to your own IDs (`id -u` and `id -g`) and create the directories before the first start; otherwise Docker creates them as root and the server cannot write its config or logs:

```sh
mkdir -p docker_volumes/astaps-run docker_volumes/astaps-dev/gradle-cache docker_volumes/astaps-dev/handbook-node-modules
```

Docker Desktop on Windows and macOS works with the defaults.

MongoDB is published on `127.0.0.1` only: port `27017` for the run deployment and `27018` for the dev one (`MONGO_RUN_PORT`, `MONGO_DEV_PORT`). Containers reach it by service name, so these ports are only for database tools on the host.

## Compile and Run

Build the server image (compiling the current checkout) and start it with its own MongoDB:

```sh
docker compose up --build
```

The server's working files, including `config.json`, are stored in `docker_volumes/astaps-run/`. The `resources/` (read-only) and writable `data/` directories are mounted from the checkout. Protocol definitions and generated files remain in the repository.

On first start, `astaps-run` uses `ASTAPS_DEFAULT_MONGO_HOST` from Compose to generate both MongoDB addresses as `mongodb://mongodb-run:27017`. Changing the published host port does not change this internal address.

If an earlier start generated `mongodb://localhost:27017` and you use the bundled MongoDB, stop `astaps-run` and edit `docker_volumes/astaps-run/config.json`. Change the loopback values in `databaseInfo.server.connectionUri` and `databaseInfo.game.connectionUri` to `mongodb://mongodb-run:27017`, then start `astaps-run` again. Keep any custom database addresses. Existing files are not updated automatically.

To start the run deployment without rebuilding:

```sh
docker compose up -d
```

To compile without starting services, run `docker compose build astaps-run`; later, `docker compose up -d` starts the compiled image. HTTP is published on port `8088` and the game server on `22101` (TCP/UDP); the exposed ports are defined in [`docker-compose.yaml`](../docker-compose.yaml).

The server image runs Java as its foreground process. With `docker compose up`, the command prompt is interactive; for a detached container, run `docker compose attach astaps-run` to enter command mode.

## Development Shell

Open a development shell with the checkout bind-mounted. The `dev` profile starts a separate MongoDB service (`mongodb-dev`) and keeps its database storage separate from the run deployment. MongoDB files, Gradle's user-home cache, and generated handbook dependencies live under `docker_volumes/astaps-dev/`.

```sh
docker compose --profile dev run --service-ports --rm astaps-dev
```

Inside the container, the checkout is mounted at `/workspace` and the working directory is set there. Run Gradle as usual (`./gradlew jar -PskipHandbook=1`).

Gradle's user-home cache persists under `docker_volumes/astaps-dev/gradle-cache`, while project outputs remain in the bind-mounted checkout. The "incompatible/stopped Daemons could not be reused" warning is harmless if Gradle recovers. Keep `config.json` under the checkout root, not inside the container filesystem, when specifying local development paths.

When running from this shell, set both `databaseInfo.server.connectionUri` and `databaseInfo.game.connectionUri` in the project-root `config.json` to `mongodb://mongodb-dev:27017`. The development profile uses a network alias matching the service name, so the host ports remain available for the run deployment.

If Gradle fails in `generateBuildMetadata` because `git rev-parse` exits with code 128, rebuild the development image and start a fresh shell. The container trusts only the mounted checkout at `/workspace`; rebuilding ensures Git trusts the directory:

```sh
docker compose --profile dev build
docker compose --profile dev run --service-ports --rm astaps-dev
```
