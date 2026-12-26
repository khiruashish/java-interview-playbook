# Angular

Many question lists online date from Angular 13 or earlier. The current version is 22, so this page gives today's answer first. The larger code samples come from a project that was built and tested on Angular 22.3; one-line snippets were not all run.

In the examples, the part after `// try it` is a small test, and `// prints` shows its output. `render(…)` creates a component in that test; `page.text`, `page.click()`, `page.type()` and `page.set()` read it, click, type and change an input. Imports are left out. Blocks marked "not run" were not tested.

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

## Templates in detail

Samples from here on were built and tested on Angular 22.3, except where a one-line snippet is only mentioned in the text.

### What is TypeScript, and why does Angular use it?

JavaScript with types, checked before the code runs. It finds mistakes early, helps the editor, and Angular checks your templates with it too.

### What does the Angular CLI do?

`ng new` creates a project, `ng serve` runs it, `ng generate component x` adds files, `ng test`, `ng build` and `ng update` do what they say.

### How does an Angular app start?

`main.ts` calls `bootstrapApplication(App, appConfig)`. The config lists app-wide providers: router, HTTP, interceptors. Older apps bootstrap an `AppModule`.

### What is a template reference variable?

`<input #box>` gives the element a name to use in the template. In the class, read it with `viewChild<ElementRef>('box')`, available after the view exists.

### `viewChild` vs `contentChild`?

`viewChild` finds something in the component's own template. `contentChild` finds something the parent put between its tags.

### What is `@let`?

A variable inside the template: `@let total = price() * count();`. Useful when you need a value twice.

### How do you loop with an index?

`@for (item of items; track item.id; let i = $index, last = $last)`. There are also `$first`, `$even`, `$odd` and `$count`.

### What do `?.`, `??` and `!` do in a template?

`user?.name` stops at null, `?? 'none'` gives a fallback, and `!` tells the compiler "this is not null". The last one hides mistakes, so avoid it.

### How do you chain pipes and give them arguments?

`{{ title | shorten: 6 | uppercase }}`. They run from left to right, and arguments follow a colon.

### How do you write your own pipe?

```ts
@Pipe({ name: 'shorten' })
export class ShortenPipe implements PipeTransform {
  transform(text: string, max = 10): string {
    return text.length > max ? text.slice(0, max) + '…' : text;
  }
}
```

### How do you write an attribute directive?

```ts
@Directive({
  selector: '[appHighlight]',
  host: {
    '(mouseenter)': 'on.set(true)',
    '(mouseleave)': 'on.set(false)',
    '[style.background]': 'on() ? color() : ""',
  },
})
export class Highlight {
  readonly color = input('yellow', { alias: 'appHighlight' });
  protected readonly on = signal(false);
}
```

Use it as `<p appHighlight="pink">`. Older code uses `@HostListener` and `@HostBinding`.

### How do you build a two-way binding for your own component?

`readonly value = model(0);` in the child, `[(value)]="count"` in the parent. Before `model`, you needed an input `value` and an output called `valueChange`.

### How do you show a component chosen at run time?

`<ng-container *ngComponentOutlet="panel; inputs: { name: 'Ann' }" />`, or `ViewContainerRef.createComponent(Panel)`. The old `entryComponents` list is gone.

### What does `:host` do in CSS?

It styles the component's own element. Styles are scoped to the component by default (`ViewEncapsulation.Emulated`), so they do not leak out.

### How do you use animations?

With plain CSS and `animate.enter` / `animate.leave` in new projects. The `@angular/animations` package with `trigger`, `state` and `transition` is deprecated.

## Services, state and errors

### Is `@Injectable` needed on every service?

Yes, always add it. It lets Angular inject things into the service, and `providedIn: 'root'` registers it.

### How are injectors arranged?

Angular looks in the element's own injector, then its parents, then the environment (route and root). The first match wins; if none is found, you get `NullInjectorError`.

### How do you make a dependency optional?

`inject(Logger, { optional: true })` gives null instead of an error. `self` and `skipSelf` limit where Angular looks.

### How do you keep state in a larger app?

A service with private signals and public read-only ones is enough for most apps. NgRx suits large teams that want strict rules, history and dev tools.

### `effect()`: when should you not use it?

To copy one signal into another: use `computed`, or `linkedSignal` if the copy must also be changeable. Use effects for things outside Angular, such as local storage or a chart library.

### What is a `resource`?

A signal-based way to load data: it reloads when its inputs change, cancels the old request, and exposes `value()`, `isLoading()` and `error()`. `httpResource` does this for HTTP reads.

### Cold vs hot observable?

Cold: each subscriber starts its own run, as with HTTP. Hot: everyone shares one source, as with a Subject. `share()` turns cold into hot.

### Which RxJS creation functions do you use?

`of`, `from` (array or promise), `fromEvent`, `interval`, `timer` and `defer`.

### How do you handle HTTP errors?

```ts
this.http.get<User[]>('/api/users').pipe(
  retry({ count: 2, delay: 500 }),
  catchError((e: HttpErrorResponse) => {
    this.message.set(e.status === 0 ? 'You appear to be offline' : `Server error ${e.status}`);
    return of([]);
  }),
);
```

Status 0 means the browser got no answer: no network, or blocked by CORS. For errors nobody caught, provide your own `ErrorHandler`.

### What happens to a stream after an error?

It ends. `catchError` replaces it with another observable; it does not bring the old one back.

### How do you read headers or the status of a response?

`http.get('/a', { observe: 'response' })`, then `r.headers.get('X-Total')`. For a header from another origin, the server must allow it with `Access-Control-Expose-Headers`.

### How do you get upload progress?

`http.post(url, file, { reportProgress: true, observe: 'events' })` sends events with `loaded` and `total`.

## Router in detail

### What do `router-outlet`, `routerLink` and `routerLinkActive` do?

`router-outlet` marks where the page appears. `routerLink` navigates without reloading. `routerLinkActive="on"` adds a CSS class to the current link.

### How do you read a route parameter?

With `provideRouter(routes, withComponentInputBinding())`, the parameter arrives as an input: `readonly id = input.required<string>();`. Otherwise use `ActivatedRoute.paramMap`.

!!! warning "Trap"

    `route.snapshot` is read once. Going from user 7 to user 8 reuses the component, so the snapshot stays old.

### Path parameter vs query parameter?

`/users/7` says which thing. `?page=2&sort=name` holds options. `[routerLink]="['/users', id]" [queryParams]="{ page: 2 }"`.

### What are child routes and named outlets?

Child routes render inside a parent's own outlet, for tabs. Named outlets show two independent parts, such as a side panel.

### Which guards are there?

`canActivate`, `canActivateChild`, `canDeactivate` (warn about unsaved changes) and `canMatch`, which can stop the lazy code from being downloaded.

### How do you react to route changes?

`router.events.pipe(filter(e => e instanceof NavigationEnd))`, for example to record page views.

### What is `<base href>` for?

It is the start of all the app's URLs. For an app under `/shop/`, build with `--base-href /shop/`.

### A deep link gives 404 on refresh. Why?

The server looks for a real file. Set it to return `index.html` for unknown paths. Hash URLs (`/#/users`) avoid the problem but look worse.

## Forms in detail

### FormControl, FormGroup, FormArray, FormBuilder?

A control is one field, a group is an object of fields, an array is a list of fields that can grow, and the builder is a shorter way to write them.

### How do you check two fields together?

Put the validator on the group:

```ts
export function sameAs(first: string, second: string) {
  return (group: AbstractControl): ValidationErrors | null =>
    group.get(first)?.value === group.get(second)?.value ? null : { different: true };
}
// fb.group({ password: [''], again: [''] }, { validators: sameAs('password', 'again') })
```

### How do you add fields while the user works?

A `FormArray`: `phones.push(fb.control(''))`, shown with `@for (c of phones.controls; track c)`.

### How do you keep async validation cheap?

Use `updateOn: 'blur'`, or wait with `timer(300)` before the request. Async validators run only after the normal ones pass.

### Which CSS classes does Angular put on a field?

`ng-valid`/`ng-invalid`, `ng-touched`/`ng-untouched`, `ng-dirty`/`ng-pristine` and `ng-pending`.

### How do you reset a form?

`form.reset()` clears the values and the touched and dirty marks. Pass an object to set new starting values.

### How do you make your own input work with forms?

Implement `ControlValueAccessor`: `writeValue`, `registerOnChange`, `registerOnTouched`, `setDisabledState`.

## Builds and larger topics

### What is Ivy?

The compiler and renderer since Angular 9. It compiles each component alone, which gives smaller bundles and faster builds. It is the only one now.

### What are SSR and hydration?

The server sends finished HTML, so the first page shows quickly and search engines can read it. Hydration then makes that HTML interactive without drawing it again. It was called Angular Universal.

!!! warning "Trap"

    `window` and `localStorage` do not exist on the server. Use `afterNextRender` for code that needs the browser.

### How do you use different settings per environment?

`ng generate environments`, plus file replacement in `angular.json`. To use one build everywhere, load a `config.json` at start-up with `provideAppInitializer`. Never put secrets in front-end code.

### What are service workers for in Angular?

`ng add @angular/pwa` caches files so the app opens offline and faster. Tell users when a new version is ready.

### When do you use a web worker?

For heavy calculation that would freeze the page. It has no access to the DOM and talks through messages.

### How do you translate an app?

Built-in: mark texts with `i18n`, extract with `ng extract-i18n`, and build one version per language. Libraries such as Transloco switch language while running.

### What are Angular elements?

Angular components packed as custom HTML elements, so they work on pages without Angular.

### What is an Angular library?

Shared components that several apps use: `ng generate library ui`, published to a private npm registry. In a monorepo, tools such as Nx manage this.

### What is a micro front end?

Each team builds and releases its own part of the page, often with Module or Native Federation. It costs speed and consistency, so use it only for several independent teams.

### What are test harnesses?

Helpers for testing Angular Material and your own components through what the user does, not through CSS classes.

### Which old questions can you skip?

| Topic | One line if asked |
|---|---|
| NgModule types, `forRoot`, `declarations` | How apps were grouped before standalone components |
| `BrowserModule` vs `CommonModule` | The first belongs in the root module only |
| `entryComponents`, `ngcc`, metadata files, macros | View Engine details, gone since Ivy |
| NgZone, NoopZone, zone hooks | Needed only in apps that still use zone.js |
| `static: true` on ViewChild | Not needed with `viewChild()` |
| Differential loading, polyfills for IE | IE support ended in v13 |
| Codelyzer, Protractor, Web Tracing Framework | Discontinued tools |
| Bazel, schematics, CLI builders | Tooling; ask only if the job is about it |
| NgUpgrade | For moving old AngularJS apps step by step |
