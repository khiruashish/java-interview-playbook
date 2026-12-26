# Angular

Many question lists online date from Angular 13 or earlier. The current version is 22, so this page gives today's answer first. The larger code samples come from a project that was built and tested on Angular 22.3; one-line snippets were not all run.

## What changed since older notes

| Notes | Now |
|---|---|
| `NgModule` for everything | Standalone components are the default (v19) |
| `*ngIf`, `*ngFor`, `*ngSwitch` | `@if`, `@for`, `@switch` (v17); the old ones are deprecated |
| `@Input()`, `@Output()` | `input()`, `output()`, `model()` also exist |
| zone.js detects changes | New projects are zoneless; signals tell Angular what changed |
| Default change detection | `OnPush` is the default in v22. The old mode is now called `Eager` |
| `HttpClientModule` | `provideHttpClient()`; in v22 `HttpClient` also worked without it |
| Class interceptors and guards | Plain functions |
| Protractor | Ended in 2023. Use Playwright or Cypress |
| Karma and Jasmine | New projects use Vitest |
| Codelyzer, TSLint | angular-eslint |
| `entryComponents`, `ngcc`, View Engine | Removed. Ivy is the only engine |
| Internet Explorer 9 to 11 | Dropped in v13 |

Your company's project may be older. Ask which version they use, and know both styles.

## Basics

### Angular vs AngularJS?

AngularJS (1.x, 2010) is JavaScript with controllers and `$scope`; support ended in 2021. Angular (2+, 2016) is a full rewrite in TypeScript built on components.

### Angular vs React?

Angular is a full framework: router, forms, HTTP client and dependency injection are included. React is a UI library, and you choose the rest.

### What is a component?

A class with a template and a selector. A small one:

```ts
@Component({
  selector: 'app-user-card',
  template: `{{ name() }} <button (click)="removed.emit()">Remove</button>`,
})
export class UserCard {
  readonly name = input.required<string>();
  readonly removed = output<void>();
}
```

### Types of data binding?

Interpolation `{{ x }}`, property `[value]="x"`, event `(click)="save()"`, two-way `[(ngModel)]="x"`. Two-way is a property binding plus an event binding.

### Types of directive?

Components (with a template), attribute directives (change look or behaviour, e.g. `ngClass`) and structural directives (add or remove elements).

### `@if` vs `[hidden]`?

`@if` removes the element and destroys its components. `[hidden]` only hides it with CSS; it stays in the DOM.

### Why does `@for` need `track`?

It tells Angular which item is which, so it reuses DOM nodes. Use an id. In the old syntax this was `trackBy`, and it was optional.

```html
@for (user of users; track user.id) { <app-user-card [name]="user.name" /> }
@empty { <p>No users</p> }
```

### Constructor vs `ngOnInit`?

Use the constructor or field initialisers for injection. Inputs are not set yet at that point; they are ready in `ngOnInit`.

### In what order do the hooks run?

constructor, `ngOnChanges` (only if inputs are bound), `ngOnInit`, `ngDoCheck`, `ngAfterContentInit`, `ngAfterContentChecked`, `ngAfterViewInit`, `ngAfterViewChecked`, and finally `ngOnDestroy`.

### How do components communicate?

Parent to child: inputs. Child to parent: outputs. Anything else: a shared service with a signal or a `BehaviorSubject`.

### What is content projection?

`<ng-content>` shows markup that the parent puts between your component's tags. Good for cards and dialogs.

### `ng-template` vs `ng-container`?

`ng-template` is not shown until something renders it. `ng-container` groups elements without adding a DOM node.

## Signals and change detection

### What is a signal?

A value that knows who reads it. `signal()` holds state, `computed()` derives a value (lazy and cached), `effect()` runs side effects. When a signal changes, Angular refreshes only the views that read it.

### Signals vs observables?

Signals are for state: there is always a current value. Observables are for events over time, cancelling and debouncing. Convert with `toSignal` and `toObservable`.

### What does `OnPush` do?

Angular checks the component only when an input reference changes, one of its events fires, a signal it reads changes, or the `async` pipe emits.

!!! warning "Trap"

    Changing a property inside an object does not update the screen. Create a new object, or use a signal.

### What did zone.js do?

It patched timers, events and promises so Angular could check the whole tree after each one. Without it, updates come from signals, events, `async` or `markForCheck()`.

### `ChangeDetectorRef`: `markForCheck` vs `detectChanges`?

`markForCheck` schedules this component and its parents for the next check. `detectChanges` checks this component and its children now.

### `ExpressionChangedAfterItHasBeenChecked`?

A value changed after Angular had already used it in the same pass, often in `ngAfterViewInit`. Set it earlier, or make it a signal or `computed`.

## Services and dependency injection

### How does DI work?

`@Injectable({ providedIn: 'root' })` gives one instance for the app, and unused services are dropped from the build. Get it with `inject(UserService)` or a constructor parameter.

!!! warning "Trap"

    Listing the service in a component's `providers` creates a new instance for each component.

### Provider types?

`useClass`, `useValue`, `useFactory`, `useExisting`. For something that is not a class, such as a URL, use an `InjectionToken`.

## RxJS

### Promise vs observable?

A promise starts at once and gives one value. An observable is lazy, can give many values, and can be cancelled.

!!! warning "Trap"

    Each subscriber to an `HttpClient` call sends its own request. Share with `shareReplay(1)`.

### `switchMap`, `mergeMap`, `concatMap`, `exhaustMap`?

| Operator | When a new value arrives | Use for |
|---|---|---|
| `switchMap` | Cancels the previous one | Search box |
| `mergeMap` | Runs both | Independent calls |
| `concatMap` | Waits its turn | Saves that must stay in order |
| `exhaustMap` | Ignores the new one | Submit button |

### Subject, BehaviorSubject, ReplaySubject?

`Subject` gives nothing to late subscribers, `BehaviorSubject` the current value, `ReplaySubject(n)` the last n.

### `forkJoin` vs `combineLatest`?

`forkJoin` emits once, with the last values, when all complete. `combineLatest` emits on every change once each has a value.

### How do you prevent memory leaks?

Use the `async` pipe or `toSignal`, or add `takeUntilDestroyed()`. Single HTTP calls complete by themselves.

### Write a search box

Very common:

```ts
readonly users$ = this.term.valueChanges.pipe(
  debounceTime(300),
  distinctUntilChanged(),
  switchMap(q => this.http.get<User[]>('/api/users', { params: { q } })
    .pipe(catchError(() => of([])))),
);
```

!!! warning "Trap"

    `catchError` belongs inside `switchMap`. Outside it, the first error ends the search for good.

## HTTP and routing

### What is an interceptor for?

Tokens, logging, error handling, retries. They run in the order you list them.

```ts
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const token = inject(AuthService).token();
  return next(token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req);
};
```

Register it with `provideHttpClient(withInterceptors([authInterceptor]))`. Requests are immutable, so you clone them. Only attach the token to your own API's URLs.

### How do guards work?

A function that returns true, false or a redirect.

```ts
export const authGuard: CanActivateFn = () =>
  inject(AuthService).loggedIn() || inject(Router).createUrlTree(['/login']);
```

!!! warning "Trap"

    A guard is for user experience, not security. The server must check every request.

### Lazy loading?

`{ path: 'users', loadComponent: () => import('./user-search').then(m => m.UserSearch) }`. For part of a page, use `@defer`.

### Where does the wildcard route go?

Last. The first match wins, so `**` at the top would catch everything.

### What is a resolver?

It loads data before the route opens. The user waits on the old page, so many teams show a loading state in the component instead.

## Forms

### Template-driven vs reactive?

Template-driven (`ngModel`) suits small forms. Reactive forms are defined in the class: typed, easy to test, good for dynamic fields. v22 also has signal forms.

### `setValue` vs `patchValue`?

`setValue` needs every field; `patchValue` accepts some.

### How do you validate?

Built-in `Validators`, your own function returning `null` or an error object, or an async validator for server checks. Validate again on the server.

### What do `touched`, `dirty` and `invalid` mean?

Focused and left; value changed by the user; fails validation. Show errors when `invalid && touched`.

## Pipes, builds, security, tests

### Pure vs impure pipe?

A pure pipe (default) runs only when its input reference changes. An impure one runs on every check, so avoid it for filtering or sorting lists.

### AOT vs JIT?

AOT compiles templates during the build: smaller, faster and errors appear early. It is the default. JIT compiles in the browser.

### How do you make an Angular app faster?

Lazy routes, `@defer`, `track`, `OnPush` with signals, `NgOptimizedImage`, virtual scrolling for long lists, and server-side rendering for the first page load.

### How does Angular prevent XSS?

It treats values as untrusted: interpolation is escaped, and `[innerHTML]` is sanitised. In a test, `<b>x</b><script>…</script>` became `<b>x</b>`.

!!! warning "Trap"

    `bypassSecurityTrustHtml` turns this off. Never use it with user input. Older notes demonstrate it with a `javascript:` URL, which is exactly the attack.

### And CSRF?

`HttpClient` copies the `XSRF-TOKEN` cookie into an `X-XSRF-TOKEN` header. The server must set the cookie and check the header.

### How do you test a component?

Create it with `TestBed`, set inputs with `componentRef.setInput`, wait for `fixture.whenStable()`, then check the DOM. For HTTP, use `provideHttpClientTesting()` and `HttpTestingController`.

### How do you upgrade?

One major version at a time: `ng update @angular/core@N @angular/cli@N`, run the tests, commit. The CLI can migrate templates to `@if` and `@for`.

Sources for v22 changes: [InfoQ on Angular 22](https://infoq.com/news/2026/08/angular-v22-released), [Ninja Squad on 22.0](https://blog.ninja-squad.com/2026/06/03/what-is-new-angular-22.0), and a new 22.3 project.
