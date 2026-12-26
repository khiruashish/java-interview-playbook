# Front end and DevOps

## JavaScript

### `var`, `let`, `const`?

`var` is function-scoped and hoisted as `undefined`. `let` and `const` are block-scoped and unusable before their declaration. `const` stops reassignment, not mutation. Declaring the same name twice works with `var` and is a SyntaxError with `let`.

### How does the event loop work?

JavaScript runs one task at a time. After each, it empties the microtask queue (promises), then takes the next macrotask (timers, I/O). So `Promise.resolve().then(f)` runs before `setTimeout(f, 0)`.

### Debounce vs throttle?

Debounce waits until the events stop (search box). Throttle runs at most once per interval (scroll).

**Count values, and flatten without `flat(Infinity)`:**

```js
const count = arr => arr.reduce((acc, x) => ({ ...acc, [x]: (acc[x] ?? 0) + 1 }), {});
const flatten = arr => arr.reduce((acc, x) => acc.concat(Array.isArray(x) ? flatten(x) : x), []);
```

## React

### How does React update the page?

State changes, components re-render to a virtual tree, React compares it with the last one and changes only the DOM nodes that differ.

### Why do list items need a `key`?

It tells React which item is which between renders. Use a stable id; an index breaks when items are inserted, removed or sorted.

### `useEffect` in one minute?

Runs after render. `[]`: after mount. `[x]`: when x changes. No array: after every render. The returned function cleans up. Do not use it for values you can calculate while rendering.

### `useMemo`, `useCallback`, `React.memo`?

They cache a value, a function and a rendered component. A memoised child still re-renders when its own state or a context it uses changes, or when it gets a new object or function as a prop. React Compiler can add much of this automatically.

### Context vs Redux?

Context avoids prop drilling for values that change rarely (theme, user); every consumer re-renders on change. Redux Toolkit suits large, frequently changing shared state. Server data belongs in RTK Query or TanStack Query. Thunks handle simple async work, sagas complex flows.

### Error boundaries in function components?

There is no hook for it: you need a class component or the `react-error-boundary` package. They do not catch errors in event handlers or async code.

### 100,000 rows without freezing?

Server-side pagination plus virtualisation (render only visible rows).

### Older React guides use `create-react-app`. Still fine?

No. It was deprecated in 2025. Use Vite, or a framework such as Next.js.

### Props vs state?

Props come from the parent and are read-only. State belongs to the component. Never change either in place: make a new array or object with spread.

!!! warning "Trap"

    Spread copies one level only; nested objects are still shared.

### Why can state look old after `setCount(count + 1)`?

The new value arrives with the next render. For several updates in a row, use `setCount(c => c + 1)`.

## Angular

Angular has [its own file](angular.md).

## Docker, Kubernetes, CI/CD

### Image vs container; `docker run` vs Compose?

An image is the template; a container is a running instance. `docker run -p 8080:80` starts one and maps host port 8080 to container port 80. Compose defines several services in one file.

### A good Dockerfile for Spring Boot?

```dockerfile
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY . .
RUN ./mvnw -q package -DskipTests

FROM eclipse-temurin:21-jre
RUN useradd --system app
USER app
COPY --from=build /src/target/*.jar /app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
```

Multi-stage keeps build tools out; do not run as root; pin versions; keep secrets out of the image. Run the tests in an earlier pipeline step.

### `CMD` vs `ENTRYPOINT`?

ENTRYPOINT is the program; CMD holds default arguments that `docker run` can replace.

### Kubernetes objects and commands?

Pod, Deployment (replicas, rolling updates), Service (stable address), Ingress, ConfigMap, Secret. `kubectl get pods`, `describe pod X`, `logs X --previous`, `rollout undo deployment/X`.

### A pod is in CrashLoopBackOff. What do you check?

`logs --previous`, then `describe` for exit code and events. Exit 137 usually means it was killed for memory. Then check config, secrets and whether the liveness probe starts too early.

### Describe a CI/CD pipeline

Push, build, unit tests, static analysis, dependency and image scan, build the image **once**, deploy to test, integration tests, approval, production by rolling, blue-green or canary, watch metrics, roll back if needed. The same image moves through every environment; only config changes.

### `git merge` vs `rebase` vs `cherry-pick`?

Merge joins histories. Rebase replays your commits on top of another branch; do not do it on a shared branch. Cherry-pick copies one commit, for example a hotfix.

### Continuous delivery vs continuous deployment?

Delivery: every build *could* go live, and a person decides. Deployment: it goes live automatically once the checks pass.

### `git revert` vs `git reset`?

`revert` adds a commit that undoes another, so it is safe on shared branches. `reset` moves the branch back and rewrites history.

### `git fetch` vs `git pull`?

`fetch` downloads. `pull` downloads, then merges or rebases into your branch.
