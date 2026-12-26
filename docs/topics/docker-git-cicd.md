# Docker, Git and CI/CD

Kubernetes, Dockerfile and rollback basics are in [Front end and DevOps](frontend-devops.md#docker-kubernetes-cicd). The Git examples with `# prints` were run; the Docker, Kubernetes, Jenkins and workflow files were not.

## Docker

### Container vs virtual machine?

A virtual machine has its own operating system and takes minutes and gigabytes. A container shares the host's kernel and starts in seconds. The virtual machine is isolated more strongly.

### Can a Windows host run Linux containers?

Yes, inside a small Linux virtual machine that Docker Desktop manages. A container always needs a kernel of its own kind.

### What are image layers?

Each Dockerfile instruction makes a layer, and unchanged layers come from the cache. So copy what changes rarely first: dependencies before source code.

### Why does a container stop at once?

It lives only as long as its main process. If that ends or runs in the background, the container exits. Look at `docker logs`.

### Volume vs bind mount?

A volume is managed by Docker and keeps data after the container is gone. A bind mount shows a folder of the host, handy during development.

### How do containers talk to each other?

On the same user-made network, by container name: `jdbc:postgresql://db:5432/app`. Inside a container, `localhost` is the container itself.

### `EXPOSE` vs `-p`?

`EXPOSE` is only a note in the image. `-p 8080:80` opens host port 8080 and sends it to port 80 in the container.

### `COPY` vs `ADD`?

`COPY` copies files. `ADD` can also unpack archives and download URLs. Use `COPY` unless you need that.

### Commands you should know?

`docker ps -a`, `docker logs -f app`, `docker exec -it app sh`, `docker build -t app:1.0 .`, `docker image history app`, `docker stats`, `docker system prune`.

### How do you limit a container's memory?

`docker run -m 512m`. Java sees this limit; set `-XX:MaxRAMPercentage=75` so the heap leaves room for everything else.

### How does Spring Boot build an image without a Dockerfile?

`mvn spring-boot:build-image`, or with Google's Jib plugin.

### Docker Compose example?

```yaml
services:
  app:
    build: .
    ports: ["8080:8080"]
    environment:
      SPRING_DATASOURCE_URL: jdbc:postgresql://db:5432/app
    depends_on:
      db: { condition: service_healthy }
  db:
    image: postgres:17
    environment: { POSTGRES_DB: app, POSTGRES_PASSWORD_FILE: /run/secrets/db }
    secrets: [db]
    volumes: ["data:/var/lib/postgresql/data"]
    healthcheck: { test: ["CMD", "pg_isready", "-U", "postgres"], interval: 5s }
volumes: { data: {} }
secrets: { db: { file: ./db-password.txt } }
```

!!! warning "Trap"

    `depends_on` alone waits only until the container has started, not until the database is ready. That is what the health check is for.

## Kubernetes extras

### Liveness vs readiness vs startup probe?

Liveness restarts a stuck pod. Readiness stops traffic to a pod that is not ready. Startup gives slow apps time before the other two begin.

!!! warning "Trap"

    Do not check the database in the liveness probe. If the database goes down, Kubernetes restarts every pod and makes things worse.

### ClusterIP vs NodePort vs LoadBalancer?

ClusterIP: reachable only inside the cluster (default). NodePort: a port on every machine. LoadBalancer: a cloud load balancer. For web traffic, use one Ingress or Gateway in front of many services.

### Requests vs limits?

The request is what a pod is promised and is used to place it. The limit is the most it may use: above the memory limit it is killed, above the CPU limit it is slowed down.

### Deployment vs StatefulSet vs DaemonSet?

Deployment: copies that are all alike, for web services. StatefulSet: fixed names and disks, for databases. DaemonSet: one pod on each machine, for log collectors.

## Git

### Git vs GitHub or GitLab?

Git is the version control tool on your machine. GitHub and GitLab host repositories and add reviews, issues and pipelines.

### What are the three areas in Git?

Working folder, staging area (`git add`), and repository (`git commit`). `git push` then sends the commits to the server.

### Fork vs clone vs branch?

A fork is your own copy on the server. A clone is a copy on your machine. A branch is a separate line of work inside one repository.

### How do you solve a merge conflict?

Open the marked files, choose or combine both sides, remove the markers, run the tests, `git add`, and continue the merge or rebase. `git merge --abort` starts over.

### How do you undo things?

| Situation | Command |
|---|---|
| Discard changes in a file | `git restore file` |
| Take a file out of staging | `git restore --staged file` |
| Fix the last commit, not pushed yet | `git commit --amend` |
| Undo a pushed commit | `git revert <id>` |
| Find a commit you lost | `git reflog` |

### What is `git stash`?

It puts unfinished work aside so you can switch branches. `git stash pop` brings it back.

### GitFlow vs trunk-based development?

GitFlow has long-lived develop and release branches, for planned releases. Trunk-based means short branches merged to main every day, behind feature flags. It suits continuous delivery.

### You pushed a password. What now?

Change the password first: assume someone has it. Then remove it from the history with `git filter-repo`, and turn on secret scanning.

### How do you find the commit that broke something?

`git bisect` tests commits by halving the range. `git blame file` shows who last changed each line, and why, through the commit.

## CI/CD tools

### What is Jenkins, and what is a Jenkinsfile?

Jenkins runs pipelines on your own servers. The Jenkinsfile keeps the pipeline in Git, next to the code.

```groovy
pipeline {
  agent any
  stages {
    stage('Test')  { steps { sh './mvnw -B verify' } }
    stage('Image') { steps { sh 'docker build -t app:$GIT_COMMIT .' } }
    stage('Deploy') { when { branch 'main' } steps { sh './deploy.sh test $GIT_COMMIT' } }
  }
  post { always { junit 'target/surefire-reports/*.xml' } }
}
```

### Controller vs agent in Jenkins?

The controller plans the work and shows the results. Agents run the builds. Do not run builds on the controller.

### Declarative vs scripted pipeline?

Declarative has a fixed structure and is easier to read. Scripted is free Groovy code, for unusual cases.

### Jenkins vs GitHub Actions vs GitLab CI?

Jenkins: your own server, many plugins, more upkeep. GitHub Actions and GitLab CI: built in, set up with a YAML file in the repository, with hosted or your own runners.

### What does a GitHub Actions workflow look like?

```yaml
name: build
on: [push]
jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with: { distribution: temurin, java-version: 25, cache: maven }
      - run: ./mvnw -B verify
```

### What is a runner?

The machine that runs the jobs. A runner registration token lets a machine join your project, so treat it like a password.

### Where do pipeline secrets go?

In the tool's secret store, or better, no stored secret at all: the pipeline gets a short-lived cloud role through OpenID Connect. Never print them in a log.

### What does SonarQube do?

It finds bugs, weak spots and duplicated code, and shows test coverage. A quality gate can stop the build.

### What does Maven do?

It manages libraries and builds the project in fixed phases: validate, compile, test, package, verify, install, deploy. `mvn dependency:tree` shows which library brought in which.

### Maven scopes?

`compile` (default), `provided` (the server supplies it), `runtime` (such as a JDBC driver), `test`, and `import` for BOM files.
