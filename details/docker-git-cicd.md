### Container vs virtual machine?
```bash
docker run --rm alpine uname -r        # the kernel of the host (or of Docker Desktop's small VM)
docker run --rm alpine ps              # only one or two processes: the container sees nothing else
```
A container is an ordinary process that the kernel has put behind walls: *namespaces* limit what it sees, and *cgroups* limit what it uses. So it starts as fast as a process. A virtual machine first boots a whole system. Because containers share the kernel, a hole in it concerns them all; for code from strangers, use VMs or a sandbox such as gVisor.

### Can a Windows host run Linux containers?
```bash
docker version --format '{{.Server.Os}}/{{.Server.Arch}}'     # linux/amd64, or linux/arm64 on a new Mac
docker buildx build --platform linux/amd64,linux/arm64 -t shop:1.0 .
```
The same goes for a Mac: Docker Desktop runs a small Linux in the background. The more frequent problem today is the **processor**: an image built on an ARM Mac fails on an Intel server with "exec format error". The second line builds for both. Folders shared from the host are slower on Windows and Mac, because they must cross into the VM.

### What are image layers?
```dockerfile
COPY pom.xml .
RUN mvn dependency:go-offline     # from the cache, as long as pom.xml is the same
COPY src src                      # changes at every commit: everything below runs again
RUN mvn package
```
As soon as one layer changes, all layers after it are built anew. If you wrote `COPY . .` first, each changed comma would download all libraries again. A second consequence: deleting a file in a later layer does not make the image smaller and does not hide it. A password that was once copied in stays readable in the old layer.

### Why does a container stop at once?
```bash
docker run -d ubuntu                    # ends at once: bash has nothing to do without a terminal
docker ps -a                            # STATUS: Exited (0)
docker logs <id>
docker run -it --entrypoint sh shop:1.0 # look around inside
```
Exit code 0 means "finished normally": the main process was simply done. This also happens if a script starts the server with `&` in the background and then ends. 1 is an error of the program, 127 "command not found", 137 killed, often for memory. Do not add `sleep infinity` to keep it alive; find out why the program ends.

### Volume vs bind mount?
```bash
docker run -d -v pgdata:/var/lib/postgresql/data postgres:17        # volume: Docker decides where
docker run -d -v "$PWD/config":/app/config:ro shop:1.0              # bind mount: your folder, read-only
docker volume ls
```
Delete the database container and start a new one: with the volume, the data is still there. `docker compose down` keeps volumes, `down -v` deletes them, and this has cost many people their test data. With bind mounts, watch the rights: a file made by root in the container belongs to root on your disk as well.

### How do containers talk to each other?
```bash
docker network create shop
docker run -d --network shop --name db postgres:17
docker run -d --network shop -e DB_URL=jdbc:postgresql://db:5432/app shop:1.0
```
The name `db` works through Docker's own DNS, but only in a network you made; in the default one it does not. No `-p` is needed for traffic between containers, so do not open the database to the outside. To reach a program on your own computer from inside a container, use `host.docker.internal`.

### `EXPOSE` vs `-p`?
```bash
docker run -p 8080:80 nginx              # host 8080 -> container 80; everybody in your network can reach it
docker run -p 127.0.0.1:8080:80 nginx    # only this computer
docker run -P nginx                      # opens every EXPOSEd port on a random host port
```
Remember the order as "outside:inside". If the page does not open, first check which address the program listens on: a server bound to `127.0.0.1` inside the container cannot be reached even with `-p`; it must be `0.0.0.0`. Many development servers have this problem. "Port is already allocated" means that something else uses the **host** port.

### `COPY` vs `ADD`?
```dockerfile
COPY target/app.jar /app.jar                     # does what it says
ADD  rootfs.tar.gz /                             # unpacks a local archive
RUN  curl -fsSL https://example.com/tool.tgz -o t.tgz && echo "<sha256>  t.tgz" | sha256sum -c && tar xzf t.tgz && rm t.tgz
```
`ADD` does different things depending on the file, and surprises are not welcome in a build. For downloads, the last line has two advantages: it checks the file, and it deletes the archive in the same layer. `COPY --from=build` takes files from an earlier stage, which `ADD` does not do. `.dockerignore` works for both.

### Commands you should know?
```bash
docker ps -a                                      # also the stopped ones
docker logs -f --tail 100 shop
docker exec -it shop sh                           # look inside a running container
docker inspect shop --format '{{.State.ExitCode}} {{.State.OOMKilled}}'
docker stats --no-stream                          # CPU and memory
docker system df && docker system prune           # what uses the disk; then clean up
```
Learn them as a story: "the container is gone (`ps -a`), what did it say (`logs`), why did it end (`inspect`), what does it look like inside (`exec`)". Slim images may have no shell; then `docker debug` or an extra container helps. `prune` deletes stopped containers, too, so read its question before you say yes.

### How do you limit a container's memory?
```bash
docker run --rm -m 512m eclipse-temurin:25 java -XX:MaxRAMPercentage=75 -XX:+PrintFlagsFinal -version | grep MaxHeapSize
# about 384 MB
```
Without the setting, Java takes only a quarter of the memory as heap: 128 MB of 512, and you pay for the rest in vain. But never give it 100%: threads, classes and network buffers live outside the heap. If they pass the limit, the kernel kills the process: exit code 137, with no `OutOfMemoryError` in the log. If there **is** such an error in the log, the heap was too small.

### How does Spring Boot build an image without a Dockerfile?
```bash
./mvnw spring-boot:build-image -Dspring-boot.build-image.imageName=registry.example.com/shop:1.0
```
It uses "buildpacks": they choose a Java version, split the layers well, do not run as root and set the memory options. The gain comes with 50 services: one place to update the base, and no 50 Dockerfiles, each a bit different. The first build is slow and needs Docker. Jib needs no Docker at all, which helps in pipelines. You keep a Dockerfile when you need special system packages.

### Docker Compose example?
```bash
docker compose up -d --build        # start, building what changed
docker compose logs -f app
docker compose exec db psql -U postgres app
docker compose down                 # stop and remove; the volume "data" stays
```
These are the commands for the file above. New people on the team need just the first one to have everything running, and that is the best reason for Compose. With `spring-boot-docker-compose` as a dependency, Spring Boot even starts the services by itself and sets the connection. For automatic tests, Testcontainers suits better, because every run begins clean.

### Liveness vs readiness vs startup probe?
```yaml
startupProbe:   { httpGet: { path: /actuator/health/liveness,  port: 8080 }, periodSeconds: 5, failureThreshold: 30 }   # up to 150 s
livenessProbe:  { httpGet: { path: /actuator/health/liveness,  port: 8080 }, periodSeconds: 10 }
readinessProbe: { httpGet: { path: /actuator/health/readiness, port: 8080 }, periodSeconds: 5 }
```
Liveness asks "are you beyond help?", and the cure is a restart. Readiness asks "can you take guests now?", and the cure is waiting. Without a startup probe, a slow Java application gets killed again and again before it is up: a CrashLoopBackOff although nothing is wrong. During an update, readiness makes sure that a new pod gets requests only when it can answer them.

### ClusterIP vs NodePort vs LoadBalancer?
```yaml
apiVersion: networking.k8s.io/v1
kind: Ingress
metadata: { name: shop }
spec:
  tls: [ { hosts: [shop.example.com], secretName: shop-tls } ]
  rules:
    - host: shop.example.com
      http:
        paths:
          - { path: /api, pathType: Prefix, backend: { service: { name: api, port: { number: 80 } } } }
          - { path: /,    pathType: Prefix, backend: { service: { name: web, port: { number: 80 } } } }
```
Both services behind it are plain ClusterIPs. Ten services with type LoadBalancer would be ten load balancers on the bill; one Ingress serves them all and also handles HTTPS. An Ingress does nothing without a controller in the cluster. The Gateway API is its successor. For a quick look from your computer: `kubectl port-forward svc/api 8080:80`.

### Requests vs limits?
```yaml
resources:
  requests: { cpu: 250m, memory: 512Mi }     # used to find a place
  limits:   { memory: 512Mi }                # no more than this
```
The request is like a reservation in a restaurant: the seat counts as taken, even if you come late. If all pods ask for too much, machines stand half empty and new pods stay `Pending`. For Java, set request and limit for memory equal. Many teams set no CPU limit, because it slows the application down even when the machine is idle, and the start of a Java application suffers most.

### Deployment vs StatefulSet vs DaemonSet?
```text
Deployment    shop-7d9f-x2k, shop-7d9f-p8q     any may be replaced, in any order
StatefulSet   db-0, db-1, db-2                 fixed names, own disk each, started one by one
DaemonSet     logs on node A, logs on node B   exactly one per machine
Job, CronJob  runs to the end, then stops      nightly report, database migration
```
If `db-1` dies, it comes back as `db-1` with the same disk; its neighbours know it by that name. Most companies still prefer a managed database outside the cluster, since a StatefulSet gives you the disk but not backups or failover. For that you need an operator. With a CronJob, set `concurrencyPolicy: Forbid`, or a slow run overlaps the next.

### Git vs GitHub or GitLab?
```bash
git init -q shop; cd shop; echo hi > a; git add a; git commit -qm "first"
git log --oneline | wc -l | tr -d ' '     # prints 1
git remote | wc -l | tr -d ' '            # prints 0
```
We have a commit and a full history, without any server. Every clone holds the complete history, so you can work on a train, and a lost server can be restored from any laptop. What GitHub adds is work with others: pull requests, rights, issues, pipelines. A pull request is not a Git feature at all.

### What are the three areas in Git?
```bash
git init -q; echo one > a; git add a; git commit -qm first
echo two > a; git add a; echo three > a
git status --short            # prints MM a
git show :a                   # prints two
git show HEAD:a               # prints one
cat a                         # prints three
```
The same file in three versions: "one" in the repository, "two" in the staging area, "three" in the folder. A commit now would save "two", not what you see in the editor; this surprises many. Staging lets you turn a messy afternoon into two clean commits: `git add -p` asks for each piece of a change. `git diff` shows folder against staging, `git diff --staged` staging against the last commit.

### Fork vs clone vs branch?
```bash
git clone https://github.com/you/library.git               # your fork -> your computer
git remote add upstream https://github.com/owner/library.git
git switch -c fix-typo
git push -u origin fix-typo                                # to your fork; then open a pull request
git fetch upstream && git rebase upstream/main             # keep up with the original
```
Inside a company you usually have write access, so a branch is enough. In open source you have none, hence the fork. A branch in Git is only a small file with the id of a commit, so making one costs nothing and takes no time. In old SVN it was an expensive copy, and older people remember that.

### How do you solve a merge conflict?
```bash
git init -q; echo "price = 10" > f; git add f; git commit -qm base
git switch -qc other; echo "price = 12" > f; git commit -qam other
git switch -q main; echo "price = 11" > f; git commit -qam main
git merge other > /dev/null || true
grep -c '^[<=>]\{7\}' f                  # prints 3
echo "price = 12" > f; git add f; git commit -qm "merge: use the new price"
git status --short | wc -l | tr -d ' '   # prints 0
```
Between `<<<<<<<` and `=======` is your side, and up to `>>>>>>>` the other. In a rebase it is the other way round: "ours" is the branch you rebase onto. The honest rule: do not choose by feeling, ask the person who wrote the other side. After solving, run the tests, because two changes can fit together as text and still be wrong together. Small branches merged daily avoid most conflicts.

### How do you undo things?
```bash
git init -q; echo 1 > a; git add a; git commit -qm one; echo 2 > a; git commit -qam two
echo oops > a; git restore a; cat a                    # prints 2
git reset -q --hard HEAD~1; cat a                      # prints 1
git reset -q --hard "$(git reflog --format=%h | sed -n 2p)"; cat a   # prints 2
```
The last line brought back a commit that seemed lost. `git reflog` is a diary of where your branch stood, and Git keeps such commits for weeks. So nearly everything that was **committed** can be saved. What you never committed, and then removed with `restore` or `reset --hard`, is gone; your editor's local history may be the last hope. So: when in doubt, commit first.

### What is `git stash`?
```bash
git init -q; echo 1 > a; git add a; git commit -qm one
echo half > a; echo new > b
git stash push -q -u -m "half done"
cat a; ls | wc -l | tr -d ' '          # prints 1
# prints 1
git stash pop -q; cat a b | paste -sd, -   # prints half,new
```
Without `-u`, the new file `b` would have stayed behind. A stash is easy to forget: after two months you have twelve of them and know none. For anything longer than an hour, a commit "WIP" on your branch is better, since it can also be pushed. If you often switch because of an urgent fix, look at `git worktree`: a second folder with another branch.

### GitFlow vs trunk-based development?
```java
boolean newCheckout = Boolean.parseBoolean(System.getProperty("feature.new-checkout", "false"));
System.out.println(newCheckout ? "new checkout" : "old checkout"); // prints old checkout
```
In trunk-based work, half-finished code goes to main too, but sleeps behind a flag like this. Switching it on is a setting and not a release, and switching it off again is the fastest way back. The price: flags must be removed later, or the code fills up with dead branches. GitFlow suits software with several supported versions, for example an app that customers install. For a website, its many branches only slow you down.

### You pushed a password. What now?
```bash
# 1. change the password or revoke the key, before anything else
# 2. then clean up
git filter-repo --path config/secrets.yml --invert-paths
git push --force --all
# 3. make sure it does not happen again
echo "config/secrets.yml" >> .gitignore
```
A new commit that deletes the file does not help, as the old one can still be read. Robots find keys on GitHub within minutes, so the order is important: a changed password makes everything after that unhurried. Rewriting the history changes all commit ids, and every colleague must clone again. Tell the security team openly; hiding it is worse than the mistake.

### How do you find the commit that broke something?
```bash
git init -q; for i in 1 2 3 4 5 6 7 8; do [ $i -ge 6 ] && echo broken > f || echo "ok $i" > f; git add f; git commit -q --allow-empty -m "commit $i"; done
git bisect start HEAD HEAD~7 > /dev/null
git bisect run sh -c '! grep -q broken f' > /dev/null
git log -1 --format=%s refs/bisect/bad     # prints commit 6
```
Eight commits, three tests; for a thousand commits it would be ten. The script says 0 for good and anything else for bad, so it can be a unit test: `git bisect run ./mvnw -q test -Dtest=PriceTest`. It works well only if every commit builds, one more reason for small, clean commits. `git bisect reset` brings you back.

### What is Jenkins, and what is a Jenkinsfile?
```groovy
stage('Checks') {
  parallel {
    stage('Unit tests') { steps { sh './mvnw -B test' } }
    stage('Lint')       { steps { sh 'npm run lint' } }
  }
}
stage('Production') {
  input { message 'Release to production?' }
  steps { withCredentials([string(credentialsId: 'deploy-token', variable: 'TOKEN')]) { sh './deploy.sh prod' } }
}
```
Before Jenkinsfiles, people clicked jobs together in the web page, and nobody could say who changed what. As a file in Git, the pipeline is reviewed like code, and an old branch still has its old pipeline. A "multibranch" job finds new branches by itself. Use single quotes for commands with secrets: in double quotes Groovy inserts the value, and it may show up in the log.

### Controller vs agent in Jenkins?
```groovy
pipeline {
  agent { docker { image 'maven:3.9-eclipse-temurin-25' } }     // a clean machine for every build
  stages { stage('Test') { steps { sh 'mvn -B verify' } } }
}
```
A build runs foreign code: libraries, plug-ins, scripts from pull requests. On the controller it could read all stored passwords, so set the number of its executors to 0. With a container as agent, no build finds the leftovers of the one before, and "it works only on agent 3" is over. Older texts say master and slave; the terms were changed.

### Declarative vs scripted pipeline?
```groovy
// declarative                                  // scripted
pipeline {                                      node {
  agent any                                       try {
  stages { stage('Test') {                          stage('Test') { sh './mvnw verify' }
    steps { sh './mvnw verify' } } }              } finally {
  post { always { junit '**/*.xml' } }              junit '**/*.xml'
}                                                 }
                                                }
```
In the declarative form, `post`, `when` and `options` are ready, and mistakes are found before the start. In the scripted one you write ordinary Groovy with `try/finally`. For a few lines of logic inside a declarative pipeline, there is `script { … }`. If that grows, move it into a shared library or, better, a shell script that you can also run on your own computer.

### Jenkins vs GitHub Actions vs GitLab CI?
| Question | Jenkins | GitHub Actions, GitLab CI |
|---|---|---|
| Who runs the server? | You | They do, or you |
| Set-up | Install, plug-ins, updates | One YAML file |
| Special wishes | A plug-in for almost anything | Ready-made actions, own runners |
| Risk | Old plug-ins with holes | Foreign actions; limits on minutes |

For a new project, take what belongs to your Git server. Jenkins stays where it already runs, or where builds must not leave the company's network. Keep the pipeline thin, whichever you use: if it only calls `./mvnw verify` and `./deploy.sh`, moving takes a day. Pin foreign actions to a commit id, since a tag can be moved to harmful code.

### What does a GitHub Actions workflow look like?
```yaml
on:
  push: { branches: [main] }
  pull_request:
permissions: { contents: read }                         # as little as possible
concurrency: { group: ci-${{ github.ref }}, cancel-in-progress: true }
jobs:
  test:
    runs-on: ubuntu-latest
    strategy: { matrix: { java: [21, 25] } }            # two jobs at the same time
    steps:
      - uses: actions/checkout@v7
      - uses: actions/setup-java@v6
        with: { distribution: temurin, java-version: '${{ matrix.java }}', cache: maven }
      - run: ./mvnw -B verify
```
An *event* starts a *workflow*, which has *jobs*, which have *steps*. Jobs run at the same time on separate machines and share no files; `needs:` puts them in order, and artifacts pass files on. `concurrency` stops the old run when you push again. This site is built by such a workflow as well: it first runs the examples and then publishes.

### What is a runner?
```yaml
jobs:
  deploy:
    runs-on: [self-hosted, linux, prod-network]     # a machine of your own, chosen by its labels
```
Hosted runners are new for each job and then thrown away. A runner of your own can reach the internal network and keeps its cache, but it also keeps what the last job left behind. Never use one for a public repository: anybody could open a pull request and have their code run in your network. If a registration token has leaked, reset it and check the list of runners for strangers.

### Where do pipeline secrets go?
```yaml
permissions: { id-token: write, contents: read }
steps:
  - uses: aws-actions/configure-aws-credentials@v6
    with:
      role-to-assume: arn:aws:iam::111122223333:role/deploy-shop      # no key stored anywhere
      aws-region: eu-central-1
  - run: ./deploy.sh
```
GitHub signs a short proof: "this is the main branch of this repository". AWS checks it and gives a key that is valid for an hour. What does not exist cannot be stolen. In the role, limit it to your repository **and** branch. The tool masks secrets in the log, but only the exact text; Base64 of it would be visible.

### What does SonarQube do?
```java
static boolean same(String a, String b) { return a == b; }             // bug: compares references
void main() {
    System.out.println(same("x", new String("x")));                    // prints false
    System.out.println(Objects.equals("x", new String("x")));          // prints true
}
```
Sonar finds this kind of mistake without running the program. The most useful idea is "clean as you code": the gate looks only at **new** code, for example 80% coverage of what you changed, so an old project need not be repaired first. Coverage tells you what was run, not what was checked: a test without an assertion counts too. If you think a finding is wrong, mark it with a reason instead of bending the code.

### What does Maven do?
```bash
./mvnw clean verify                          # everything up to verify, integration tests too
./mvnw dependency:tree -Dincludes=com.fasterxml.jackson.core
./mvnw -pl orders -am test                   # only the module "orders" and what it needs
./mvnw versions:display-dependency-updates
```
Calling a phase runs all phases before it, so `package` includes the tests. When two libraries bring different versions of a third, the **nearest** in the tree wins, not the newest; this explains many a `NoSuchMethodError`. The cure is a line in `dependencyManagement`. `install` puts the result into your local folder, `deploy` onto the company's server. Use the wrapper (`mvnw`), so everyone has the same version.

### Maven scopes?
```xml
<dependency><groupId>org.postgresql</groupId><artifactId>postgresql</artifactId><scope>runtime</scope></dependency>
<dependency><groupId>jakarta.servlet</groupId><artifactId>jakarta.servlet-api</artifactId><scope>provided</scope></dependency>
<dependency><groupId>org.junit.jupiter</groupId><artifactId>junit-jupiter</artifactId><scope>test</scope></dependency>
```
| Scope | To compile | In tests | In the finished package |
|---|---|---|---|
| compile | yes | yes | yes |
| provided | yes | yes | no |
| runtime | no | yes | yes |
| test | no | yes | no |

The scope protects you: with `runtime`, nobody can write code against PostgreSQL's own classes by accident. A `ClassNotFoundException` only on the server often means `provided`, though the server does not provide it. `import` works only in `dependencyManagement` and takes over a whole list of versions, such as Spring Boot's.
