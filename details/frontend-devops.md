### `var`, `let`, `const`?
```js
if (true) { var a = 1; let b = 2; }
console.log(a, typeof b);            // prints 1 undefined
const list = [1];
list.push(2);                        // allowed: the array changes, the name does not
console.log(list);                   // prints [ 1, 2 ]
try { list = []; } catch (e) { console.log(e.name); }   // prints TypeError
```
`var a` escaped from the block, and `b` did not. `const` protects the name, not the content; for that there is `Object.freeze`, one level deep. In daily work: `const` by default, `let` when the value must change, `var` never. Then a reader sees at once which names change.

### How does the event loop work?
```js
console.log('1 start');
setTimeout(() => console.log('5 timer'), 0);
Promise.resolve().then(() => console.log('3 promise')).then(() => console.log('4 second then'));
console.log('2 end');
// prints 1 start
// prints 2 end
// prints 3 promise
// prints 4 second then
// prints 5 timer
```
This is the most common JavaScript question, so practise saying why. The normal code runs to its end first. Then **all** promise callbacks run, also those added meanwhile. Only then comes the next timer, even with 0 ms. It follows that a loop of two seconds blocks everything, clicks and drawing too, and that `await` is only a nicer way to write `then`.

### Debounce vs throttle?
```js
const debounce = (f, ms) => { let t; return (...a) => { clearTimeout(t); t = setTimeout(() => f(...a), ms); }; };
const throttle = (f, ms) => { let last = -Infinity; return (...a) => { if (Date.now() - last >= ms) { last = Date.now(); f(...a); } }; };
const search = debounce(q => console.log('search', q), 50);
const scroll = throttle(y => console.log('scroll', y), 1000);
for (const q of ['j', 'ja', 'java']) search(q);
for (const y of [10, 20, 30]) scroll(y);
// prints scroll 10
// prints search java
```
Three key presses gave one search, with the last text. Three scroll events gave one call, with the first position. Writing `debounce` by hand is a frequent task. The point is the closure: `t` lives on between the calls. In React, create it once (`useMemo` or `useRef`), or every render gets a new one and nothing is delayed.

### How does React update the page?
```jsx
function Counter() {
  const [n, setN] = useState(0);
  return <div><h1>Shop</h1><button onClick={() => setN(n + 1)}>{n}</button></div>;
}
// before: div > [h1 "Shop", button "0"]
// after:  div > [h1 "Shop", button "1"]      only the text in the button is touched
```
"Render" means calling your function; it does not mean changing the page. React calls `Counter` again, compares the two trees, and changes one text. So a render is mostly cheap, and you need not avoid each one. If an element changes its **type** (`div` to `section`), React throws the whole part away and builds it anew, including the state inside.

### Why do list items need a `key`?
```jsx
{todos.map((t, i) => <li key={i}><input defaultValue={t.text} /></li>)}       // bad
{todos.map(t => <li key={t.id}><input defaultValue={t.text} /></li>)}         // good
```
Delete the first of three rows. With the index, the keys were 0, 1, 2 and are now 0, 1. So React believes the **last** row is gone, and the texts typed by the user stand in the wrong rows. With an id, it removes the right one. `Math.random()` as key is worst of all: each render builds every row again. A new key is also a neat trick to reset a form: `<Form key={user.id} />`.

### `useEffect` in one minute?
```jsx
useEffect(() => {
  const stop = new AbortController();
  fetch(`/api/users/${id}`, { signal: stop.signal })
    .then(r => r.json()).then(setUser)
    .catch(e => { if (e.name !== 'AbortError') setError(e); });
  return () => stop.abort();             // before the next run, and when the component goes
}, [id]);
```
Without the clean-up: the user clicks 7, then 8; the answer for 7 comes late and overwrites 8. In development, Strict Mode runs every effect twice on purpose, in order to show missing clean-up. An effect is meant for things outside React. `const full = first + ' ' + last` needs none, nor does the reaction to a click. For loading data, TanStack Query saves you all this.

### `useMemo`, `useCallback`, `React.memo`?
```jsx
const Row = React.memo(function Row({ item, onPick }) { return <li onClick={() => onPick(item.id)}>{item.name}</li>; });

function List({ items, query }) {
  const visible = useMemo(() => items.filter(i => i.name.includes(query)), [items, query]);
  const pick = useCallback(id => console.log(id), []);
  return <ul>{visible.map(i => <Row key={i.id} item={i} onPick={pick} />)}</ul>;
}
```
The three only work together. Without `useCallback`, `pick` is a new function each time, so `Row` sees a changed prop and its `memo` is useless. Do not put them everywhere: they cost memory and make code harder to read. Measure with the React Profiler first. If the project uses React Compiler, leave them out.

### Context vs Redux?
```jsx
const Theme = createContext('light');
<Theme value="dark"><App /></Theme>;                  // React 19; before: <Theme.Provider value=…>
const theme = useContext(Theme);

const cart = createSlice({
  name: 'cart', initialState: { items: [] },
  reducers: { added: (state, action) => { state.items.push(action.payload); } },   // Immer makes a copy
});
const count = useSelector(s => s.cart.items.length);  // renders again only if the number changes
```
The last line is the real difference: with context, every reader renders again at any change, while `useSelector` picks out one value. Context is a way to **pass** data, not a store. Ask first where the data comes from: lists from the server belong in a query library, and then often so little is left that `useState` and one context are enough.

### Error boundaries in function components?
```jsx
import { ErrorBoundary } from 'react-error-boundary';

<ErrorBoundary fallback={<p>The chart could not be shown.</p>} onError={(e, info) => report(e, info)}>
  <Chart />
</ErrorBoundary>
```
Without a boundary, one error while drawing removes the **whole** page and leaves it white. Put one around the app and one around each risky part, so the rest goes on working. An error in `onClick` or after `await` does not arrive here; use `try/catch` and show it through state. In development you see the red overlay anyway; look at a production build.

### 100,000 rows without freezing?
```js
const rows = Array.from({ length: 100_000 }, (_, i) => `row ${i}`);
const visible = (scrollTop, height, rowHeight) => {
  const first = Math.max(0, Math.floor(scrollTop / rowHeight) - 2);
  return rows.slice(first, first + Math.ceil(height / rowHeight) + 4);
};
const shown = visible(400_000, 600, 40);
console.log(shown.length, shown[0]);   // prints 19 row 9998
```
That is the whole idea of a virtual list: from the scroll position, calculate which rows can be seen, and draw only those, 19 and not 100,000. A tall empty box keeps the scroll bar right. In practice, use `@tanstack/react-virtual`. But also ask why: nobody reads 100,000 rows. Search, filters and pages from the server are the better answer.

### Older React guides use `create-react-app`. Still fine?
```bash
npm create vite@latest shop -- --template react-ts
cd shop && npm install && npm run dev
```
Vite starts in under a second, because it hands files to the browser as they are and bundles only for production. When you move an old project: `index.html` goes to the main folder, `REACT_APP_URL` becomes `VITE_URL` and is read through `import.meta.env`, and Jest is usually replaced by Vitest. If you need rendering on the server, take Next.js or React Router's framework mode.

### Props vs state?
```js
const state = { name: 'Asha', address: { city: 'Pune' } };
const copy = { ...state, name: 'Li' };
copy.address.city = 'Goa';                                            // the trap
console.log(state.name, state.address.city);                          // prints Asha Goa
const right = { ...state, address: { ...state.address, city: 'Agra' } };
console.log(state.address.city, right.address.city);                  // prints Goa Agra
```
Changing the copy changed the original too, because both share the same `address`. React compares by reference: if you change an object in place and set it again, it sees nothing new and does not draw. Props are like the arguments of a function, state is its memory. If a value can be worked out from props, do not copy it into state, or the two will drift apart.

### Why can state look old after `setCount(count + 1)`?
```jsx
function add() {
  setCount(count + 1); setCount(count + 1);       // count is 0 in both: the result is 1
  setCount(c => c + 1); setCount(c => c + 1);     // each gets the latest value: +2
  console.log(count);                             // still the old value
}
```
Each render has its own `count`, a constant that never changes, like a photo. `setCount` orders a new photo. React also collects several changes and draws once ("batching"). If you need the new value right away, calculate it first: `const next = count + 1; setCount(next); save(next);`.

### Image vs container; `docker run` vs Compose?
```bash
docker build -t shop:1.0 .                                    # Dockerfile -> image
docker run -d --name shop1 -p 8080:8080 shop:1.0              # image -> container
docker run -d --name shop2 -p 8081:8080 shop:1.0              # a second one from the same image
docker compose up -d                                          # all services from compose.yaml
```
For a Java developer: an image is the class, a container the object. Whatever a container writes into its own file system disappears with it, so data goes into a volume. Compose saves you from typing long `run` commands and creates a network in which the services find each other by name. It is made for one machine; for several, there is Kubernetes.

### A good Dockerfile for Spring Boot?
```dockerfile
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY .mvn mvnw pom.xml ./
RUN ./mvnw -q dependency:go-offline              # cached until pom.xml changes
COPY src src
RUN ./mvnw -q package -DskipTests && java -Djarmode=tools -jar target/app.jar extract --layers --destination out

FROM eclipse-temurin:25-jre
RUN useradd --system app
USER app
WORKDIR /app
COPY --from=build /src/out/dependencies/ ./
COPY --from=build /src/out/application/ ./
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
```
This goes a step further than the short version. The libraries (about 60 MB) sit in a layer of their own and change rarely, so a new release uploads only your few hundred kilobytes. Copying `pom.xml` before `src` keeps the downloaded libraries in the cache. Add a `.dockerignore` with `target` and `.git`. The square brackets in `ENTRYPOINT` matter, too: without them a shell stands in between, and Java never gets the stop signal.

### `CMD` vs `ENTRYPOINT`?
```dockerfile
ENTRYPOINT ["java", "-jar", "/app.jar"]
CMD ["--spring.profiles.active=test"]
# docker run app                                  java -jar /app.jar --spring.profiles.active=test
# docker run app --spring.profiles.active=prod    java -jar /app.jar --spring.profiles.active=prod
# docker run --entrypoint sh -it app              a shell, for looking around
```
Whatever you write after the image name replaces `CMD` and is added to `ENTRYPOINT`. With only `CMD ["java", …]`, `docker run app sh` would start a shell in place of the program, which is handy for tools and base images. Kubernetes has other names for the same things: `command` is the entry point, `args` is the CMD.

### Kubernetes objects and commands?
```yaml
apiVersion: apps/v1
kind: Deployment
metadata: { name: shop }
spec:
  replicas: 3
  selector: { matchLabels: { app: shop } }
  template:
    metadata: { labels: { app: shop } }
    spec:
      containers:
        - name: shop
          image: registry.example.com/shop:1.4.2
          ports: [ { containerPort: 8080 } ]
          envFrom: [ { configMapRef: { name: shop-config } }, { secretRef: { name: shop-secret } } ]
          readinessProbe: { httpGet: { path: /actuator/health/readiness, port: 8080 } }
```
You do not say "start three copies" but "there should be three". If one dies, Kubernetes sees two and starts another. The labels hold it all together: a Service finds its pods through `app: shop`, and a typing error there is the most common reason for "no endpoints". A Secret is only Base64, not encrypted, so restrict who may read it. Never use the tag `latest`: you cannot go back to it.

### A pod is in CrashLoopBackOff. What do you check?
```bash
kubectl get pods                         # RESTARTS 7, CrashLoopBackOff
kubectl logs shop-7d9f --previous        # what the dead one said last
kubectl describe pod shop-7d9f           # Last State: Terminated, Reason: OOMKilled, Exit Code: 137
kubectl get events --sort-by=.lastTimestamp
kubectl rollout undo deployment/shop     # did it start with the last release? go back first
```
The name only says: it starts, dies, and Kubernetes waits longer each time before it tries again. Exit code 1 is an error in the application, such as a missing variable; 137 is mostly memory; 143 a normal stop, often after a failed liveness probe. If there are no logs at all, it did not get as far as Java: wrong image, wrong command or missing rights. `ImagePullBackOff` is something else: name or login of the registry.

### Describe a CI/CD pipeline
```yaml
stages: [test, image, deploy-test, deploy-prod]

test:
  script: ./mvnw -B verify
image:
  script:
    - docker build -t $REGISTRY/shop:$CI_COMMIT_SHA .
    - docker push $REGISTRY/shop:$CI_COMMIT_SHA
deploy-test:
  script: ./deploy.sh test $CI_COMMIT_SHA && ./smoke-test.sh test
deploy-prod:
  script: ./deploy.sh prod $CI_COMMIT_SHA
  when: manual                                   # a person presses the button
  rules: [ { if: $CI_COMMIT_BRANCH == "main" } ]
```
The image carries the commit's id, so for each running version you know exactly which code is in it, and prod gets the very thing that was tested. In the interview, tell the way of one change: "I push, after eight minutes the tests are green, a colleague reviews, merge, ten minutes later it is on test, one click for production, and we watch the error rate for half an hour." Name how you go back, since that is the usual next question.

### `git merge` vs `rebase` vs `cherry-pick`?
```bash
git init -q; echo a > f; git add f; git commit -qm base
git switch -qc feature; echo b > g; git add g; git commit -qm feature
git switch -q main; echo c > h; git add h; git commit -qm main-work
git switch -qc merged; git merge -q --no-ff -m merge feature; git rev-list --count HEAD    # prints 4
git switch -q feature; git rebase -q main; git log --format=%s | paste -sd, -              # prints feature,main-work,base
```
Merging gave four commits: three plus the merge commit. After the rebase there are three in one line, as if the feature had been started today. The rebased commit has a **new id**, and that is why you must not do it on a branch others work on: their history would no longer fit. A good habit: rebase your own branch before the review, merge into main. If something went wrong: `git rebase --abort`.

### Continuous delivery vs continuous deployment?
```yaml
deploy-prod:
  environment: production       # in GitHub, "required reviewers" on this environment = delivery
  needs: smoke-test             # without them = deployment
```
Technically, there is one button between them. But without that button, you need to trust your tests, a way to notice trouble within minutes, and feature flags, so that unfinished code can go live switched off. Banks often stay with delivery because a second person must approve. That is a rule and no weakness; the pipeline can still be ready at any time.

### `git revert` vs `git reset`?
```bash
git init -q; for i in 1 2 3; do echo $i > f; git add f; git commit -qm "c$i"; done
git revert --no-edit HEAD > /dev/null
echo "$(cat f) $(git rev-list --count HEAD)"      # prints 2 4
git reset -q --hard HEAD~2
echo "$(cat f) $(git rev-list --count HEAD)"      # prints 2 2
```
Both brought the file back to 2. Revert did it with a **fourth** commit, so colleagues simply pull. Reset removed commits, and pushing that needs `--force`, which can wipe out other people's work; if you must, use `--force-with-lease`. `--soft` keeps the changes staged, good for joining your last commits into one; `--hard` also throws away work you have not committed.

### `git fetch` vs `git pull`?
```bash
git init -q server; (cd server; echo 1 > f; git add f; git commit -qm one)
git clone -q server mine 2>/dev/null
(cd server; echo 2 > f; git commit -qam two)
cd mine; git fetch -q
cat f                                              # prints 1
git log --oneline main..origin/main | wc -l | tr -d ' '   # prints 1
git pull -q; cat f                                 # prints 2
```
After `fetch`, your file was unchanged, but you could already see that one commit was waiting. `pull` then changed your files. If you both have new commits, `pull` makes a merge commit; `git config --global pull.rebase true` avoids those little "Merge branch main" commits. Before a risky step, fetch and look first.

### `==` vs `===`?
```js
console.log(0 == '', 0 == '0', '' == '0');        // prints true true false
console.log([] == false, NaN == NaN);             // prints true false
console.log(null == undefined, null == 0);        // prints true false
console.log({} === {}, Object.is(NaN, NaN));      // prints false true
```
Look at the first line: 0 equals both texts, but they do not equal each other. Nobody wants to remember such rules, hence `===`. The one accepted exception is `x == null`, which checks for null and undefined at once. Two objects are equal only if they are the same object, however alike they look.

### What is a closure?
```js
const counter = () => { let n = 0; return { add: () => ++n, get: () => n }; };
const a = counter(), b = counter();
a.add(); a.add(); b.add();
console.log(a.get(), b.get(), a.n);               // prints 2 1 undefined
const old = [], now = [];
for (var i = 0; i < 3; i++) old.push(() => i);
for (let j = 0; j < 3; j++) now.push(() => j);
console.log(old.map(f => f()), now.map(f => f())); // prints [ 3, 3, 3 ] [ 0, 1, 2 ]
```
`counter` finished long ago, yet its `n` lives on, one for each call, and nobody outside can touch it: private state without a class. In the loop, `var` gives a single `i` for all functions, and by the time they run it is 3. With `let`, every round has its own. Closures are everywhere: event handlers, debounce, React hooks. They can also hold on to memory if a forgotten listener keeps a large object.

### What does `this` refer to?
```js
const user = {
  name: 'Asha',
  hi() { return this?.name; },
  later() { return [1].map(() => this.name)[0]; },
};
const f = user.hi;
console.log(user.hi(), f(), f.call({ name: 'Li' }), user.later());   // prints Asha undefined Li Asha
const bound = user.hi.bind(user);
console.log(bound());                                                // prints Asha
```
It does not matter where the function was written, only how it is **called**. `f()` has nothing before a dot, so `this` is undefined (in old, non-strict scripts it was the window). This happens whenever you pass a method on: `button.addEventListener('click', user.hi)`. The arrow function in `later` has no `this` of its own and takes that of `later`. For the same reason, do not write object methods as arrow functions.

### What is hoisting?
```js
console.log(v);                                          // prints undefined
var v = 1;
console.log(sum(1, 2));                                  // prints 3
function sum(a, b) { return a + b; }
try { console.log(k); } catch (e) { console.log(e.name); }   // prints ReferenceError
let k = 1;
try { twice(2); } catch (e) { console.log(e.name); }         // prints TypeError
var twice = x => 2 * x;
```
Before running, JavaScript goes through the code and notes all names. Function declarations are ready completely, `var` only as `undefined`, and `let` is noted but locked until its line ("temporal dead zone"). The last case is the one people miss: `twice` exists, but it is still undefined, so it is not a function yet.

### `null` vs `undefined`?
```js
const user = { name: 'Asha', phone: null };
console.log(user.phone, user.email);                       // prints null undefined
console.log(JSON.stringify({ a: null, b: undefined }));    // prints {"a":null}
const size = (n = 10) => n;
console.log(size(undefined), size(null));                  // prints 10 null
```
The difference becomes real when you send data. `undefined` fields disappear from the JSON, so the server sees "not sent", while `null` arrives as "please empty it". For a PATCH, those are two different wishes. Default values also apply only to `undefined`. In your own code, choose one of them for "nothing" and stay with it.

### `||` vs `??`?
```js
const show = s => `${s.volume || 50} / ${s.volume ?? 50}`;
console.log(show({ volume: 0 }));     // prints 50 / 0
console.log(show({}));                // prints 50 / 50
const settings = { theme: '' };
settings.theme ??= 'dark'; settings.lang ??= 'en';
console.log(settings);                // prints { theme: '', lang: 'en' }
```
The user switched the sound off, and with `||` it comes back at 50: a real bug that is hard to notice. Falsy values are `0`, `''`, `false`, `NaN`, `null` and `undefined`. In JSX there is a similar trap: `{items.length && <List />}` shows a "0" when the list is empty; write `items.length > 0 &&`.

### Shallow vs deep copy?
```js
const a = { tags: ['x'], when: new Date(0) };
const shallow = { ...a }, deep = structuredClone(a), json = JSON.parse(JSON.stringify(a));
a.tags.push('y');
console.log(shallow.tags.length, deep.tags.length);                  // prints 2 1
console.log(deep.when instanceof Date, typeof json.when);            // prints true string
```
The shallow copy got the "y" too, because it holds the same array. The old trick with JSON turned the date into a text; it also loses `undefined`, and fails on circles. `structuredClone` handles these, but not functions, and class instances lose their methods. For state in React you seldom need a deep copy: copy only the levels on the way to the change.

### `Promise.all` vs `allSettled` vs `race` vs `any`?
```js
const ok = (v, ms) => new Promise(r => setTimeout(r, ms, v));
const bad = ms => new Promise((_, no) => setTimeout(no, ms, new Error('bad')));
console.log(await Promise.all([ok('a', 20), ok('b', 5)]));                                        // prints [ 'a', 'b' ]
console.log(await Promise.all([ok('a', 20), bad(5)]).catch(e => e.message));                      // prints bad
console.log((await Promise.allSettled([ok('a', 20), bad(5)])).map(r => r.status));                // prints [ 'fulfilled', 'rejected' ]
console.log(await Promise.race([bad(5), ok('a', 20)]).catch(e => e.message));                     // prints bad
console.log(await Promise.any([bad(5), ok('a', 20)]));                                            // prints a
```
`all` keeps the order of the list, not the order of finishing. When one fails, the others go on running; you just do not see their results. For a dashboard with five boxes, `allSettled` is right, so that one broken box does not empty the page. A classic mistake is `for (const id of ids) await load(id)`, which waits for each in turn; use `Promise.all(ids.map(load))`.

### Why does `[10, 9, 1].sort()` give `[1, 10, 9]`?
```js
const n = [10, 9, 1];
console.log(n.toSorted(), n.toSorted((a, b) => a - b), n);     // prints [ 1, 10, 9 ] [ 1, 9, 10 ] [ 10, 9, 1 ]
const people = [{ n: 'Zoë' }, { n: 'Émile' }, { n: 'adam' }];
console.log(people.toSorted((a, b) => a.n.localeCompare(b.n)).map(p => p.n));   // prints [ 'adam', 'Émile', 'Zoë' ]
```
As text, "10" stands before "9", since "1" comes before "9". The function must return a **number**: negative, zero or positive. `(a, b) => a > b` returns true or false and sorts wrongly. For names, use `localeCompare`; otherwise capitals come first and É after Z. In React, `sort` on a state array is a bug, because it changes the array in place.

### `map` vs `forEach`?
```js
const prices = [10, 20];
console.log(prices.map(p => p * 2), prices.forEach(p => p * 2));     // prints [ 20, 40 ] undefined
const load = async p => p + 1;
console.log(await Promise.all(prices.map(load)));                    // prints [ 11, 21 ]
console.log(['1', '2', '3'].map(parseInt));                          // prints [ 1, NaN, NaN ]
```
Use `map` to turn values into others, and `for…of` or `forEach` to do something. `forEach` does not wait for `async` functions, so code after it runs too early. The last line is a famous puzzle: `map` also passes the index, and `parseInt('2', 1)` takes it as the number base. Write `map(Number)`.

### What is event delegation?
```js
// not run: needs a browser
document.querySelector('#todos').addEventListener('click', event => {
  const button = event.target.closest('button[data-id]');
  if (!button) return;                       // clicked beside a button
  remove(button.dataset.id);
});
```
One listener serves 1,000 rows, and rows that are added later as well. `target` is the innermost element, perhaps the icon inside the button, hence `closest`. `currentTarget` is the list itself. A few events, such as `focus`, do not bubble; use `focusin`. React does this for you: it has one listener at the root, so you may calmly write `onClick` on each row.

### `localStorage` vs `sessionStorage` vs cookies?
```js
// not run: needs a browser
localStorage.setItem('settings', JSON.stringify({ theme: 'dark' }));       // text only, about 5 MB
const settings = JSON.parse(localStorage.getItem('settings') ?? '{}');
// Set-Cookie: SESSION=abc; HttpOnly; Secure; SameSite=Lax; Path=/          sent by the server
```
Why not the token in `localStorage`? One harmful script, perhaps in a library deep down, reads it with a single line and sends it away. It cannot read an `HttpOnly` cookie. Cookies in turn need protection against CSRF, where `SameSite` does a good part. `sessionStorage` belongs to one tab, which suits a half-filled form. Larger data goes into IndexedDB.

### TypeScript: `interface` vs `type`? `any` vs `unknown`?
```ts
interface User { name: string }
type Result = { ok: true; user: User } | { ok: false; error: string };

function show(r: Result) { return r.ok ? r.user.name : r.error; }        // TypeScript knows which is which

function length(x: unknown) {
  if (typeof x === 'string') return x.length;                            // allowed after the check
  // return x.length;                                                    // error: 'x' is of type 'unknown'
  return 0;
}
```
The type `Result` makes a wrong state impossible: there is no "ok without a user". This "discriminated union" is what interviewers like to hear about. `any` spreads: whatever you take out of it is `any` again. Use `unknown` for JSON and for `catch (e)`. Interfaces with the same name are merged, which is useful for extending libraries and surprising elsewhere.

### Default vs named export?
```ts
// price.ts
export const TAX = 0.19;
export function gross(net: number) { return net * (1 + TAX); }
export default class PriceList { }

// other files
import PriceList from './price';              // any name works, also a wrong one
import { gross, TAX as RATE } from './price'; // the name must exist
```
With named exports, the editor finds every use, and a typing error does not compile. Default exports are needed where a tool expects them, for example `React.lazy(() => import('./Page'))` or pages in Next.js. Many teams therefore have the rule "named, unless the framework wants a default".

### What are the rules of hooks?
```jsx
function Profile({ user }) {
  if (!user) return null;                    // wrong: the hook below is sometimes skipped
  const [open, setOpen] = useState(false);
}
function ProfileFixed({ user }) {
  const [open, setOpen] = useState(false);   // hooks first, always the same number
  if (!user) return null;
}
```
React does not know the name `open`; it only knows "first hook, second hook". If one is skipped, every later one gets the state of its neighbour. React then stops with "Rendered fewer hooks than expected". The ESLint plugin finds this at once. The new `use()` is an exception and may stand inside an `if`.

### What is a custom hook?
```jsx
function useDebounce(value, ms) {
  const [late, setLate] = useState(value);
  useEffect(() => { const t = setTimeout(() => setLate(value), ms); return () => clearTimeout(t); }, [value, ms]);
  return late;
}
function Search() {
  const [text, setText] = useState('');
  const query = useDebounce(text, 300);           // use this for the request
  return <input value={text} onChange={e => setText(e.target.value)} />;
}
```
If two components use it, each has its own timer and its own value, for the hook shares only the code. The name must begin with `use`, so that the lint rules know what it is. A good custom hook hides a "how" (timers, subscriptions, storage) behind a "what". If the function calls no hooks, make it a normal function.

### Controlled vs uncontrolled input?
```jsx
const [email, setEmail] = useState('');
<input value={email} onChange={e => setEmail(e.target.value.trim())} />          // controlled

<form action={data => save(data.get('email'))}><input name="email" /></form>     // uncontrolled, React 19
```
Controlled: the screen shows what the state says, always. So you can check, change or block while the user types. Uncontrolled: less code and fewer renders, enough for a simple form. `value` without `onChange` gives a field in which one cannot type. The warning "changing an uncontrolled input to be controlled" means the value was `undefined` at first; start with `''`.

### What is `useRef` for?
```jsx
const input = useRef(null);
const timer = useRef(0);
<input ref={input} />
<button onClick={() => input.current.focus()}>Edit</button>
<button onClick={() => { clearTimeout(timer.current); timer.current = setTimeout(save, 500); }}>Save</button>
```
A ref is a box that stays the same between renders. Putting something into it does **not** draw the page again, and that is the test: must the user see the change? Then state. Is it only for the code? Then a ref. Do not read or write `current` while rendering, only in handlers and effects.

### What is lifting state up?
```jsx
function Page() {
  const [query, setQuery] = useState('');
  return <>
    <SearchBox value={query} onChange={setQuery} />
    <Results query={query} />
  </>;
}
```
If both children kept their own copy, they would sooner or later disagree. Now there is one truth, and it lies in `Page`. Move it only as high as needed: state at the very top makes the whole app render at every letter. If you pass a value through five levels that do not use it, think of context, or pass the finished children in as `children`.

### When does a React component re-render?
```jsx
function Page() {
  const [text, setText] = useState('');
  return <><input onChange={e => setText(e.target.value)} /><SlowChart /></>;   // SlowChart renders at every letter
}
function Better() { return <><TextBox /><SlowChart /></>; }                     // the state moved into TextBox
```
`SlowChart` has no props at all and still renders each time, because its parent did. The best cure is often not `memo` but moving the state down, as in `Better`. To see what renders and why, switch on "Highlight updates" in the React DevTools. A render without a change in the DOM is usually harmless; worry only when it takes milliseconds.

### What is a stale closure in `useEffect`?
```jsx
useEffect(() => {
  const t = setInterval(() => setCount(count + 1), 1000);      // count is 0 for ever: shows 1 and stops there
  return () => clearInterval(t);
}, []);

useEffect(() => {
  const t = setInterval(() => setCount(c => c + 1), 1000);     // needs no count from outside
  return () => clearInterval(t);
}, []);
```
The function was made in the first render, and it remembers the `count` of that day. Three ways out: the form with `c => c + 1`, adding the value to the list (then the timer starts anew each time), or a ref for "always the latest". Do not silence the lint rule with a comment; it is right nearly always.
