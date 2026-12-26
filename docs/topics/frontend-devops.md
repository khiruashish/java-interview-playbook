# Front end and DevOps

The JavaScript examples and the Git examples with "prints" comments were run in Node and Git. The React, TypeScript, Docker and Kubernetes samples were not.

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

## JavaScript in detail

Results marked *(tested)* were run in Node.

### `==` vs `===`?

`==` converts types first, so `0 == ''` is true. `===` does not. `null == undefined` is true but `null === undefined` is false *(tested)*. Use `===`.

### What is a closure?

A function that remembers the variables around it. With `var` in a loop, all callbacks see the last value: `3, 3, 3`. With `let`, each round has its own: `0, 1, 2` *(tested)*.

### What does `this` refer to?

In a method call, the object before the dot. Take the method out of the object and `this` is lost. `call`, `apply` and `bind` set it. Arrow functions use the `this` of the place where they were written.

### What is hoisting?

`var` exists from the start of the function with the value undefined. `let` and `const` cannot be used before their line: `ReferenceError` *(tested)*.

### `null` vs `undefined`?

`undefined`: never set. `null`: set to "nothing" on purpose. `typeof null` is `"object"`, an old mistake that stays.

### `||` vs `??`?

`||` replaces any falsy value, so `0 || 5` is 5. `??` replaces only null and undefined, so `0 ?? 5` is 0 *(tested)*.

### Shallow vs deep copy?

`{...obj}` copies one level; nested objects are shared. `structuredClone(obj)` copies everything.

### `Promise.all` vs `allSettled` vs `race` vs `any`?

`all` fails if one fails. `allSettled` waits for every result. `race` takes the first to finish, good or bad. `any` takes the first success.

### Why does `[10, 9, 1].sort()` give `[1, 10, 9]`?

It sorts as text *(tested)*. Use `sort((a, b) => a - b)`. `sort` also changes the array itself; `toSorted` does not.

### `map` vs `forEach`?

`map` returns a new array. `forEach` returns nothing.

### What is event delegation?

One listener on the parent handles clicks from all children, because events bubble up. Good for long lists.

### `localStorage` vs `sessionStorage` vs cookies?

`localStorage` stays, `sessionStorage` lasts until the tab closes, and cookies are sent with every request. Keep login tokens in an `HttpOnly` cookie, because scripts can read the other two.

### TypeScript: `interface` vs `type`? `any` vs `unknown`?

Both describe shapes; `type` can also name unions such as `'on' | 'off'`. `any` switches the checks off; `unknown` makes you check before use.

### Default vs named export?

A file has at most one default export, and the importer picks its name. Named exports are imported by name, which makes renaming and searching safer.

## React in detail

### What are the rules of hooks?

Call them only at the top level of a component or another hook, never in a condition or loop. React matches them by order.

### What is a custom hook?

A function starting with `use` that shares logic between components, such as `useDebounce`. It shares the code, not the state.

### Controlled vs uncontrolled input?

Controlled: React state holds the value. Uncontrolled: the DOM holds it and you read it with a ref. Controlled is better for checks while typing.

### What is `useRef` for?

A reference to a DOM element, or a value that stays between renders without causing one, such as a timer id.

### What is lifting state up?

When two components need the same state, move it to their nearest shared parent.

### When does a React component re-render?

When its state or a context it uses changes, or its parent re-renders. A changed prop alone is not the cause: the parent had to render to change it.

### What is a stale closure in `useEffect`?

The effect uses values from the render that created it. If you leave something out of the dependency list, it keeps seeing the old value. Follow the lint rule.
