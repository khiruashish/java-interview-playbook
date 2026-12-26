### Angular vs AngularJS?
```ts
// AngularJS (old):  app.controller('Count', $scope => { $scope.n = 0; $scope.add = () => $scope.n++; });
@Component({ selector: 'app-count', template: `<button (click)="add()">Clicked {{ n() }}</button>` })
class Count {
  protected readonly n = signal(0);
  protected add() { this.n.update(x => x + 1); }
}

// try it
const page = await render(Count);
await page.click();
console.log(page.text);   // prints Clicked 1
```
In AngularJS, state sat on a shared `$scope`, and a "digest" loop compared all values again and again until nothing changed. In Angular, each component owns its state, and a signal tells exactly which view must be refreshed. If you see an AngularJS project on the job, it no longer gets security fixes, so the question is how to replace it, not how to extend it.

### Angular vs React?
| Need | Angular | React |
|---|---|---|
| Language | TypeScript, separate templates | JavaScript or TypeScript with JSX |
| Router, forms, HTTP | Included | Choose libraries |
| Sharing services | Dependency injection | Context, hooks, modules |
| Reactivity | Signals: only the readers update | The component function runs again |

A fair answer names no winner. Angular projects look alike, which helps large teams and long-lived systems. React gives more freedom, has more ready-made parts and more developers, and each project must make its own rules. Then say which one you have used and for what.

### What is a component?
```ts
@Component({
  selector: 'app-user-card',
  template: `<b>{{ name() }}</b> <button (click)="removed.emit(name())">Remove</button>`,
})
class UserCard {
  readonly name = input.required<string>();
  readonly removed = output<string>();
}

@Component({ selector: 'app-list', imports: [UserCard], template: `<app-user-card name="Asha" (removed)="last.set($event)" /> last: {{ last() }}` })
class List { protected readonly last = signal('nobody'); }

// try it
const page = await render(List);
await page.click();
console.log(page.text);   // prints AshaRemove last: Asha
```
Three parts: the selector is the name of the tag, the template is what you see, and the class holds the state. The card knows nothing about the list. It gets a name and reports a click, so it can be used anywhere and tested alone. `imports` lists what this template uses; without `UserCard` there, the build fails with "is not a known element".

### Types of data binding?
```ts
@Component({
  selector: 'app-form', imports: [FormsModule],
  template: `<input [disabled]="locked()" [(ngModel)]="name" /> <button (click)="locked.set(true)">Lock</button> <p>Hello {{ name() }}</p>`,
})
class Form { protected readonly name = signal('Asha'); protected readonly locked = signal(false); }

// try it
const page = await render(Form);
await page.type('input', 'Ravi');
console.log(page.text);                                          // prints LockHello Ravi
await page.click();
console.log((page.el.querySelector('input') as HTMLInputElement).disabled);  // prints true
```
All four are here: text, property, event and two-way. Square brackets carry data **into** the element, round ones carry events **out**, and `[( )]` does both ("banana in a box"). A frequent error is `disabled="{{ locked() }}"` or plain `disabled="false"`: the attribute is present, so the field is locked anyway.

### Types of directive?
```ts
@Directive({ selector: '[appBig]', host: { '[style.font-size.px]': '30' } })
class Big { }

@Directive({ selector: '[appIfAdmin]' })
class IfAdmin implements OnInit {
  readonly role = input.required<string>({ alias: 'appIfAdmin' });
  private readonly template = inject(TemplateRef);
  private readonly place = inject(ViewContainerRef);
  ngOnInit() { if (this.role() === 'admin') this.place.createEmbeddedView(this.template); }
}

@Component({ selector: 'app-x', imports: [Big, IfAdmin], template: `<p appBig>Big</p><button *appIfAdmin="role()">Delete</button>` })
class Page { readonly role = input('user'); }

// try it
const user = await render(Page);
const admin = await render(Page, { role: 'admin' });
console.log(user.text, '/', admin.text);                         // prints Big / BigDelete
console.log(user.el.querySelector('p')!.style.fontSize);         // prints 30px
```
`appBig` changes an element that is already there. `*appIfAdmin` decides whether the element exists; the star is a short form for putting it into an `<ng-template>`. Built-in structural directives have been replaced by `@if` and `@for`, but your own still work like this. Hiding the button is no protection: the server must refuse as well.

### `@if` vs `[hidden]`?
```ts
@Component({ selector: 'app-video', template: `video` })
class Video { constructor() { console.log('created'); inject(DestroyRef).onDestroy(() => console.log('destroyed')); } }

@Component({ selector: 'app-x', imports: [Video], template: `@if (show()) { <app-video /> } <p [hidden]="!show()">text</p>` })
class Page { readonly show = input(true); }

// try it
const page = await render(Page);           // prints created
await page.set('show', false);             // prints destroyed
console.log(page.el.querySelector('app-video') === null, page.el.querySelector('p')!.hidden);   // prints true true
```
With `@if`, the video is really gone: it stops, frees memory, and forgets where it was. With `[hidden]`, the element is still in the page, keeps its state and its timers, and anyone can read it in the browser tools. Use `[hidden]` when something is switched often and is expensive to build. A CSS rule such as `display: flex` can win over `hidden`, a surprise for many.

### Why does `@for` need `track`?
```ts
@Component({ selector: 'app-row', template: `row` })
class Row { constructor() { console.log('new row'); } }

@Component({ selector: 'app-x', imports: [Row], template: `@for (u of users(); track u.id) { <app-row /> } @empty { Nobody }` })
class Page { readonly users = input<{ id: number }[]>([]); }

// try it
const page = await render(Page, { users: [{ id: 1 }, { id: 2 }] });
// prints new row
// prints new row
await page.set('users', [{ id: 2 }, { id: 1 }, { id: 3 }]);       // the server sent the list again, with new objects
// prints new row
await page.set('users', []);
console.log(page.text);   // prints Nobody
```
All objects in the second list were new, but only one row was built, for id 3. The others were moved. Tracking by the object itself would have rebuilt all three, and a half-typed text in a row would be lost. `track $index` is fine only for lists that never change their order.

### Constructor vs `ngOnInit`?
```ts
@Component({ selector: 'app-x', template: `` })
class Page implements OnInit {
  readonly name = input('nobody');
  constructor() { console.log('constructor:', this.name()); }
  ngOnInit() { console.log('ngOnInit:', this.name()); }
}

// try it
await render(Page, { name: 'Asha' });
// prints constructor: nobody
// prints ngOnInit: Asha
```
In the constructor, the parent has not passed the value yet; with `input.required`, reading it there throws an error. Because `ngOnInit` runs only once, it misses later changes of the input. For a value that depends on an input, `computed(() => …)` is better than both: it is always right and needs no hook.

### In what order do the hooks run?
```ts
@Component({ selector: 'app-child', template: `` })
class Child implements OnChanges, OnInit, DoCheck, AfterContentInit, AfterContentChecked, AfterViewInit, AfterViewChecked, OnDestroy {
  readonly n = input(0);
  ngOnChanges() { console.log('changes'); } ngOnInit() { console.log('init'); } ngDoCheck() { console.log('check'); }
  ngAfterContentInit() { console.log('content init'); } ngAfterContentChecked() { console.log('content checked'); }
  ngAfterViewInit() { console.log('view init'); } ngAfterViewChecked() { console.log('view checked'); }
  ngOnDestroy() { console.log('destroy'); }
}

// try it
const f = TestBed.createComponent(Child);
f.componentRef.setInput('n', 1);
f.changeDetectorRef.detectChanges();
f.destroy();
// prints changes
// prints init
// prints check
// prints content init
// prints content checked
// prints view init
// prints view checked
// prints destroy
```
You do not need to recite the list. Know three: `ngOnInit` to start, `ngAfterViewInit` when the elements of the template exist, and `ngOnDestroy` to clean up. The `Checked` hooks run at every check, so slow code there makes the whole page slow. In new code, `effect`, `afterNextRender` and `DestroyRef` have taken over most of these jobs.

### How do components communicate?
```ts
@Injectable({ providedIn: 'root' })
class Basket {
  private readonly list = signal<string[]>([]);
  readonly count = computed(() => this.list().length);
  add(item: string) { this.list.update(l => [...l, item]); }
}
@Component({ selector: 'app-product', template: `<button (click)="basket.add('pen')">Buy</button>` })
class Product { protected readonly basket = inject(Basket); }
@Component({ selector: 'app-header', template: `Basket: {{ basket.count() }}` })
class Header { protected readonly basket = inject(Basket); }

// try it
const header = await render(Header); const product = await render(Product);
await product.click(); await product.click(); await header.settle();
console.log(header.text);   // prints Basket: 2
```
Header and product are not related, so passing data through every parent in between would be tiresome. Both ask for the same service instead. The list is private and only `add` can change it, so if the number is wrong, there is one place to look. For a direct parent and child, stay with inputs and outputs, because there the connection is visible in the template.

### What is content projection?
```ts
@Component({ selector: 'app-card', template: `<header><ng-content select="[title]" /></header><main><ng-content>No text</ng-content></main>` })
class Card { }
@Component({ selector: 'app-x', imports: [Card], template: `<app-card><p>Body</p><h2 title>Hello</h2></app-card><app-card />` })
class Page { }

// try it
const page = await render(Page);
console.log(page.text);   // prints HelloBodyNo text
```
The card decides where things go; the parent decides what they are. `select` sends the title into the header although it was written second. The text inside `<ng-content>` is shown when nothing was passed. Note that projected content is created even if the card does not show it; if it should be created only on demand, pass an `ng-template`.

### `ng-template` vs `ng-container`?
```ts
@Component({
  selector: 'app-x', imports: [NgTemplateOutlet],
  template: `<ng-template #hi let-name>Hi {{ name }}. </ng-template>
    <ng-container [ngTemplateOutlet]="hi" [ngTemplateOutletContext]="{ $implicit: 'Asha' }" />
    <ng-container [ngTemplateOutlet]="hi" [ngTemplateOutletContext]="{ $implicit: 'Li' }" />`,
})
class Page { }

// try it
const page = await render(Page);
console.log(page.text);                                    // prints Hi Asha. Hi Li.
console.log(page.el.querySelector('ng-container'));        // prints null
```
The template alone shows nothing; it is a recipe, and here it was used twice with different names. `ng-container` left no element behind, which matters inside tables and flex layouts, where an extra `<div>` would break the design. `let-name` without a value receives `$implicit`.

### What is a signal?
```ts
const price = signal(10), count = signal(2);
let runs = 0;
const total = computed(() => { runs++; return price() * count(); });

// try it
console.log(total(), total(), 'runs', runs);   // prints 20 20 runs 1
count.set(3);
console.log('runs', runs);                     // prints runs 1
console.log(total(), 'runs', runs);            // prints 30 runs 2
```
Read it like a cell in a spreadsheet. The second `total()` came from memory. After `count.set(3)`, nothing was calculated until somebody asked. You do not list the dependencies: they are found by running the function. This is also a trap, since a signal read only in one branch of an `if` is a dependency only while that branch runs. Do not change arrays in place; write `list.update(l => [...l, x])`.

### Signals vs observables?
```ts
@Component({ selector: 'app-x', template: `{{ seconds() }}` })
class Clock {
  private readonly ticks$ = interval(5).pipe(take(3));
  protected readonly seconds = toSignal(this.ticks$, { initialValue: -1 });
}

// try it
const page = await render(Clock);
await wait(60); await page.settle();
console.log(page.text);   // prints 2
```
The stream has events over time; the template only needs the latest value, so `toSignal` stands at the border. It subscribes for you and unsubscribes when the component goes away. A signal must have a value at once, hence `initialValue`. A useful split: signals for what **is**, RxJS for what **happens**, such as key presses, retries and web sockets.

### What does `OnPush` do?
```ts
@Component({ selector: 'app-name', template: `{{ user().name }}` })      // OnPush is the default in v22
class Name { readonly user = input.required<{ name: string }>(); }

// try it
const user = { name: 'Asha' };
const page = await render(Name, { user });
user.name = 'Ravi';
await page.set('user', user);                       // the same object
console.log(page.text);                             // prints Asha
await page.set('user', { ...user });                // a new object
console.log(page.text);                             // prints Ravi
```
Angular compares the references and not the content, because looking through every object would be slow. The first change was invisible: the most frequent "the screen does not update" bug. Copy with spread, or hold the state in a signal. In a project before v22, you write `changeDetection: ChangeDetectionStrategy.OnPush` yourself.

### What did zone.js do?
```ts
@Component({ selector: 'app-x', template: `{{ plain }} {{ sig() }}` })
class Page {
  plain = 0; readonly sig = signal(0);
  start() { setTimeout(() => { this.plain = 1; }, 5); }
  startSignal() { setTimeout(() => this.sig.set(1), 5); }
}

// try it
const page = await render(Page);
page.component.start(); await wait(20); await page.settle();
console.log(page.text);   // prints 0 0
page.component.startSignal(); await wait(20); await page.settle();
console.log(page.text);   // prints 1 1
```
In the first case, a timer changed a normal field and Angular did not know. With zone.js, `setTimeout` was replaced by a version that told Angular "something may have changed", and the 1 would have appeared. The second change was a signal, so the view was refreshed, and the forgotten `plain` came along. When you remove zone.js from an old project, search for exactly such fields.

### `ChangeDetectorRef`: `markForCheck` vs `detectChanges`?
```ts
@Component({ selector: 'app-x', template: `{{ n }}` })
class Page { n = 0; readonly cdr = inject(ChangeDetectorRef); }

// try it
const page = await render(Page);
page.component.n = 1; page.component.cdr.markForCheck();
console.log('at once:', page.text);      // prints at once: 0
await page.settle();
console.log('later:', page.text);        // prints later: 1
page.component.n = 2; page.component.cdr.detectChanges();
console.log('at once:', page.text);      // prints at once: 2
```
`markForCheck` puts a note on the door: "please look here next time". `detectChanges` does the work right now. The first is the right one after a callback from a library that knows nothing of Angular. Many `detectChanges()` calls in a project usually mean that the state should be in signals. Calling it on a destroyed component throws an error.

### `ExpressionChangedAfterItHasBeenChecked`?
```ts
// not run: shows the mistake and the cure
class Bad implements AfterViewInit {
  title = 'loading';
  ngAfterViewInit() { this.title = 'ready'; }        // the template has already shown 'loading'
}
class Good {
  private readonly box = viewChild<ElementRef>('box');
  protected readonly title = computed(() => this.box() ? 'ready' : 'loading');
}
```
In development, Angular checks twice and compares. If the second round gives something else, the screen would show an old value, so it complains. In production the second check does not happen, and the user simply sees the wrong text. `setTimeout` makes the message go away but not the cause: data flows from parent to child, and somebody changed it on the way back.

### How does DI work?
```ts
@Injectable({ providedIn: 'root' }) class Shared { n = 0; }
@Injectable() class Own { n = 0; }
@Component({ selector: 'app-x', template: ``, providers: [Own] })
class Page { readonly shared = inject(Shared); readonly own = inject(Own); }

// try it
const a = (await render(Page)).component, b = (await render(Page)).component;
a.shared.n = 5; a.own.n = 5;
console.log(b.shared.n, b.own.n);   // prints 5 0
```
Both pages got the same `Shared`, but each has its own `Own`, which also dies with the component. This is useful for the state of one dialog, and a bug if you expected a shared basket. `inject()` works only while Angular creates something (field, constructor, factory, guard); in a click handler it fails with error NG0203. The gain of DI shows in tests: you provide a fake in one line.

### Provider types?
```ts
const API_URL = new InjectionToken<string>('API_URL');
class Mailer { send() { return 'real'; } }
class FakeMailer extends Mailer { override send() { return 'fake'; } }

// try it
TestBed.configureTestingModule({ providers: [
  { provide: API_URL, useValue: '/api/v2' },
  { provide: Mailer, useClass: FakeMailer },
  { provide: 'LOG', useExisting: Mailer },
  { provide: 'USERS_URL', useFactory: () => inject(API_URL) + '/users' },
] });
console.log(TestBed.inject(API_URL), TestBed.inject(Mailer).send());             // prints /api/v2 fake
console.log(TestBed.inject('LOG' as any) === TestBed.inject(Mailer));            // prints true
console.log(TestBed.inject('USERS_URL' as any));                                 // prints /api/v2/users
```
`useExisting` gives a second name to the same object, while `useClass` would create another one. An interface cannot be a token, because TypeScript removes interfaces when it compiles; this is what `InjectionToken` is for. Text such as `'LOG'` is only to show the idea: two libraries may use the same word, so take a token object.

### Promise vs observable?
```ts
let calls = 0;
const request$ = defer(() => { calls++; return of('data'); });

// try it
console.log('before', calls);                       // prints before 0
request$.subscribe(); request$.subscribe();
console.log('two subscribers', calls);              // prints two subscribers 2
const shared$ = request$.pipe(shareReplay(1));
shared$.subscribe(); shared$.subscribe();
console.log('shared', calls);                       // prints shared 3
```
Creating the observable did nothing, and then every subscriber caused a call. `http.get(…)` behaves the same: with three `async` pipes in the template you see three requests in the network tab. And `http.post(…)` without `subscribe` sends nothing at all, a favourite interview trick. To use `await`, write `firstValueFrom(request$)`.

### `switchMap`, `mergeMap`, `concatMap`, `exhaustMap`?
```ts
const work = (x: string) => timer(x === 'a' ? 40 : 10).pipe(map(() => x));       // 'a' is slow, 'b' is quick
const clicks = () => from(['a', 'b']);

// try it
console.log('switch ', await firstValueFrom(clicks().pipe(switchMap(work), toArray())));   // prints switch  ["b"]
console.log('merge  ', await firstValueFrom(clicks().pipe(mergeMap(work), toArray())));    // prints merge   ["b","a"]
console.log('concat ', await firstValueFrom(clicks().pipe(concatMap(work), toArray())));   // prints concat  ["a","b"]
console.log('exhaust', await firstValueFrom(clicks().pipe(exhaustMap(work), toArray())));  // prints exhaust ["a"]
```
The same input and four results. Think of one waiter: `switchMap` drops the old order when a new one comes, `mergeMap` carries both and brings the quick one first, `concatMap` finishes one after the other, and `exhaustMap` does not listen while busy. Never use `switchMap` for saving: the request is cancelled in the browser, but the server may already have done the work, or not.

### Subject, BehaviorSubject, ReplaySubject?
```ts
const subject = new Subject<number>(), behavior = new BehaviorSubject(0), replay = new ReplaySubject<number>(2);

// try it
for (const s of [subject, behavior, replay]) { s.next(1); s.next(2); s.next(3); }
const seen: Record<string, number[]> = { subject: [], behavior: [], replay: [] };
subject.subscribe(x => seen['subject'].push(x)); behavior.subscribe(x => seen['behavior'].push(x)); replay.subscribe(x => seen['replay'].push(x));
console.log(seen);   // prints {"subject":[],"behavior":[3],"replay":[2,3]}
```
All three subscribed late, after 1, 2 and 3 had been sent. `Subject` is a live broadcast, `BehaviorSubject` a sign that shows the current state, and `ReplaySubject` a recording. Keep the subject private and hand out `asObservable()`, or anybody can send values. For plain state, a signal has replaced most `BehaviorSubject`s.

### `forkJoin` vs `combineLatest`?
```ts
const a$ = new Subject<string>(), b$ = new Subject<string>();

// try it
forkJoin([a$, b$]).subscribe(x => console.log('fork', x));
combineLatest([a$, b$]).subscribe(x => console.log('latest', x));
a$.next('a1');
b$.next('b1');                    // prints latest ["a1","b1"]
a$.next('a2');                    // prints latest ["a2","b1"]
b$.complete(); a$.complete();     // prints fork ["a2","b1"]
```
`forkJoin` is `Promise.all` for observables: ideal for two HTTP calls that a page needs together. If one of them fails, everything fails, so put `catchError` on each. If one never completes, as with a form's `valueChanges`, you wait for ever and see no error. `combineLatest` fits filters and lists that change while the page is open.

### How do you prevent memory leaks?
```ts
@Component({ selector: 'app-x', template: `` })
class Page {
  constructor() {
    interval(5).pipe(takeUntilDestroyed(), finalize(() => console.log('stopped'))).subscribe();
  }
}

// try it
const page = await render(Page);
await wait(20);
page.fixture.destroy();   // prints stopped
```
Without `takeUntilDestroyed`, the interval would run on after the user left the page, and each new visit would add another one. After an hour the tab is slow, and nobody knows why. It must be the **last** operator before `subscribe` (only `finalize` may follow), and outside a constructor or field it needs a `DestroyRef` as argument. The same care is due for `addEventListener` and `setInterval`.

### Write a search box
```ts
@Component({
  selector: 'app-search', imports: [ReactiveFormsModule],
  template: `<input [formControl]="term" /> @for (u of users(); track u) { <li>{{ u }}</li> }`,
})
class Search {
  private readonly http = inject(HttpClient);
  protected readonly term = new FormControl('', { nonNullable: true });
  protected readonly users = toSignal(this.term.valueChanges.pipe(
    debounceTime(20), distinctUntilChanged(),
    switchMap(q => this.http.get<string[]>('/api/users', { params: { q } }).pipe(catchError(() => of([])))),
  ), { initialValue: [] });
}

// try it
TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
const page = await render(Search), http = TestBed.inject(HttpTestingController);
await page.type('input', 'a'); await page.type('input', 'as'); await wait(40);
http.expectOne('/api/users?q=as').flush('broken', { status: 500, statusText: 'Error' });
await page.type('input', 'asha'); await wait(40);
http.expectOne('/api/users?q=asha').flush(['Asha']); await page.settle();
console.log(page.text);   // prints Asha
```
The test shows each operator at work. Two quick letters gave **one** request. The first answer was an error, and the box still worked afterwards, because `catchError` sits inside. In real life, wait about 300 ms. Talk while you write: "debounce saves calls, switchMap makes sure an old slow answer never overwrites a new one".

### What is an interceptor for?
```ts
const TOKEN = 'abc';
const auth: HttpInterceptorFn = (req, next) =>
  next(req.url.startsWith('/api/') ? req.clone({ setHeaders: { Authorization: `Bearer ${TOKEN}` } }) : req);

// try it
TestBed.configureTestingModule({ providers: [provideHttpClient(withInterceptors([auth])), provideHttpClientTesting()] });
const http = TestBed.inject(HttpClient), server = TestBed.inject(HttpTestingController);
http.get('/api/me').subscribe(); http.get('https://maps.example.com/tile').subscribe();
console.log(server.expectOne('/api/me').request.headers.get('Authorization'));                          // prints Bearer abc
console.log(server.expectOne('https://maps.example.com/tile').request.headers.get('Authorization'));    // prints null
```
The second request got no token, and that is important: otherwise you hand your user's login to a stranger's server. Interceptors run in the listed order on the way out and in reverse on the way back, like filters in Spring. For a 401, an interceptor can refresh the token and send the request again; make sure that ten failing calls start only one refresh.

### How do guards work?
```ts
@Injectable({ providedIn: 'root' }) class Auth { readonly loggedIn = signal(false); }
const authGuard: CanActivateFn = (route, state) =>
  inject(Auth).loggedIn() || inject(Router).createUrlTree(['/login'], { queryParams: { back: state.url } });
@Component({ selector: 'app-a', template: `account` }) class Account { }
@Component({ selector: 'app-l', template: `please log in` }) class Login { }

// try it
TestBed.configureTestingModule({ providers: [provideRouter([{ path: 'account', component: Account, canActivate: [authGuard] }, { path: 'login', component: Login }])] });
const harness = await RouterTestingHarness.create('/account');
console.log(TestBed.inject(Router).url);                       // prints /login?back=%2Faccount
TestBed.inject(Auth).loggedIn.set(true);
await harness.navigateByUrl('/account');
console.log(harness.routeNativeElement?.textContent);          // prints account
```
Return a `UrlTree` and not `router.navigate(…)` plus `false`: then the router makes one clean change instead of two that overlap. `back` lets you return the user to the page they wanted; accept only paths inside your app, or somebody can send your users to a foreign site. And since all JavaScript is in the user's hands, the guard is only a courtesy.

### Lazy loading?
```ts
@Component({ selector: 'app-big', template: `big page` }) class Big { }
const routes: Routes = [
  { path: 'big', loadComponent: () => { console.log('downloading'); return Promise.resolve(Big); } },   // normally: import('./big').then(m => m.Big)
];

// try it
TestBed.configureTestingModule({ providers: [provideRouter(routes)] });
const harness = await RouterTestingHarness.create();
console.log('started');                                        // prints started
await harness.navigateByUrl('/big');                           // prints downloading
console.log(harness.routeNativeElement?.textContent);          // prints big page
```
The code is fetched only when somebody opens the page. For a whole area with its own routes, use `loadChildren: () => import('./admin/routes')`. Inside a page, `@defer (on viewport) { <app-chart /> } @placeholder { … }` does the same for a heavy part further down. If you import the same component normally in just one place, it lands in the main bundle and the effect is gone; look at the build output.

### Where does the wildcard route go?
```ts
@Component({ selector: 'app-h', template: `home` }) class Home { }
@Component({ selector: 'app-u', template: `users` }) class Users { }
@Component({ selector: 'app-n', template: `not found` }) class NotFound { }

// try it
TestBed.configureTestingModule({ providers: [provideRouter([
  { path: '', component: Home, pathMatch: 'full' }, { path: 'users', component: Users }, { path: '**', component: NotFound },
])] });
const harness = await RouterTestingHarness.create('/users');
console.log(harness.routeNativeElement?.textContent);          // prints users
await harness.navigateByUrl('/typo');
console.log(harness.routeNativeElement?.textContent);          // prints not found
```
The router reads the list from the top and takes the first match; it does not look for the best one. For the same reason, `users/new` must stand before `users/:id`, or "new" is taken as an id. The empty path matches the beginning of **every** URL, so redirects from it need `pathMatch: 'full'`.

### What is a resolver?
```ts
const userResolver: ResolveFn<string> = route => timer(10).pipe(map(() => 'user ' + route.paramMap.get('id')));
@Component({ selector: 'app-u', template: `{{ user() }}` }) class UserPage { readonly user = input<string>(); }

// try it
TestBed.configureTestingModule({ providers: [provideRouter([{ path: 'users/:id', component: UserPage, resolve: { user: userResolver } }], withComponentInputBinding())] });
const harness = await RouterTestingHarness.create('/users/7');
console.log(harness.routeNativeElement?.textContent);          // prints user 7
```
The component gets the finished value as an input and needs no "loading" state. The price: after the click, nothing seems to happen until the data is there, so users click again. If the resolver fails, the navigation is cancelled without a message, unless you handle the error. A resolver suits small, quick data that the page cannot do without.

### Template-driven vs reactive?
```ts
@Component({ selector: 'app-t', imports: [FormsModule], template: `<form #f="ngForm"><input name="email" [(ngModel)]="email" required /></form>` })
class TemplateForm { protected readonly email = signal(''); }

@Component({ selector: 'app-r', imports: [ReactiveFormsModule], template: `<form [formGroup]="form"><input formControlName="email" /></form>` })
class ReactiveForm { readonly form = inject(NonNullableFormBuilder).group({ email: ['', [Validators.required, Validators.email]] }); }

// try it
const page = await render(ReactiveForm);
await page.type('input', 'asha');
console.log(page.component.form.valid, page.component.form.value);     // prints false {"email":"asha"}
await page.type('input', 'asha@x.com');
console.log(page.component.form.valid);                                // prints true
```
In the first form, the rules are in the HTML; in the second, in the class, where a test can check them without rendering anything. `form.value.email` has the type `string`, and a typing error in the name does not compile. For login or a newsletter box, both are fine. Do not mix `ngModel` and `formControlName` on one field.

### `setValue` vs `patchValue`?
```ts
const form = new FormGroup({ name: new FormControl('Asha'), city: new FormControl('Pune') });

// try it
form.patchValue({ city: 'Goa' });
console.log(form.value);                                               // prints {"name":"Asha","city":"Goa"}
try { form.setValue({ city: 'Agra' } as any); } catch { console.log('setValue wants every field'); }   // prints setValue wants every field
```
`setValue` is strict, and that is its use: if the server adds or drops a field, you find out at once. `patchValue` ignores names it does not know, so a typing error stays hidden. Both emit `valueChanges`; if you set a value inside such a handler, add `{ emitEvent: false }`, or you may build an endless loop.

### How do you validate?
```ts
const noSpaces: ValidatorFn = c => /\s/.test(c.value) ? { spaces: true } : null;
const free: AsyncValidatorFn = c => timer(5).pipe(map(() => c.value === 'asha' ? { taken: true } : null));

// try it
const name = new FormControl('', { nonNullable: true, validators: [Validators.required, noSpaces], asyncValidators: free });
console.log(name.errors);                          // prints {"required":true}
name.setValue('a b'); console.log(name.errors);    // prints {"spaces":true}
name.setValue('asha'); console.log(name.status);   // prints PENDING
await wait(20); console.log(name.errors);          // prints {"taken":true}
```
A validator returns `null` for "fine", which people often get the wrong way round. The async one ran only after the others had passed, so there is no request for an empty field. While it is `PENDING`, the form is neither valid nor invalid, so a button with `[disabled]="!form.valid"` is locked, while `[disabled]="form.invalid"` is not.

### What do `touched`, `dirty` and `invalid` mean?
```ts
@Component({ selector: 'app-x', imports: [ReactiveFormsModule], template: `<input [formControl]="name" /> @if (name.invalid && name.touched) { <p>Please enter a name</p> }` })
class Page { readonly name = new FormControl('', Validators.required); }

// try it
const page = await render(Page);
console.log(page.component.name.invalid, page.text === '');                     // prints true true
page.el.querySelector('input')!.dispatchEvent(new Event('blur')); await page.settle();
console.log(page.text);                                                         // prints Please enter a name
console.log(page.component.name.dirty);                                         // prints false
```
The field was invalid from the start, but the message came only after the user had been there. Greeting somebody with five red messages is unfriendly. On submit, call `form.markAllAsTouched()`, so that all problems appear at once. `dirty` is good for the question "You have unsaved changes. Leave anyway?".

### Pure vs impure pipe?
```ts
let pureRuns = 0;
@Pipe({ name: 'adults' }) class Adults implements PipeTransform { transform(l: number[]) { pureRuns++; return l.filter(a => a >= 18).length; } }
@Component({ selector: 'app-x', imports: [Adults], template: `{{ ages() | adults }} {{ other() }}` })
class Page { readonly ages = input<number[]>([]); readonly other = input(0); }

// try it
const ages = [10, 20];
const page = await render(Page, { ages });
await page.set('other', 1); await page.set('other', 2);
console.log(page.text, 'runs', pureRuns);          // prints 1 2 runs 1
ages.push(30); await page.set('other', 3);
console.log(page.text);                            // prints 1 3
await page.set('ages', [...ages]);
console.log(page.text);                            // prints 2 3
```
The page was drawn four times, the pipe ran once: that is why a pipe beats a method call in the template. The price is seen in the middle: `push` did not change the reference, so the result stayed old. `pure: false` would "fix" it by running at every check; for a list of 10,000 rows the page would crawl. Use `computed` for filtering and sorting.

### AOT vs JIT?
```text
$ ng build
✘ [ERROR] NG9: Property 'nmae' does not exist on type 'User'.
    src/app/user.html:3:12  <b>{{ user().nmae }}</b>
```
That is the best argument for AOT: a typing error in a template stops the build, and does not appear as an empty space in production. The browser also does not have to download the compiler and gets ready JavaScript, so the page starts sooner. JIT was used in development until Angular 9; today you meet it only in special cases, such as templates created at run time.

### How do you make an Angular app faster?
```html
<img ngSrc="hero.jpg" width="800" height="400" priority />      <!-- loads first, no jumping layout -->

@defer (on viewport) { <app-chart [data]="data()" /> }          <!-- its code is loaded when it scrolls into view -->
@placeholder { <div class="box"></div> }

<cdk-virtual-scroll-viewport itemSize="40">                     <!-- 10,000 rows, about 20 in the page -->
  <div *cdkVirtualFor="let r of rows">{{ r.name }}</div>
</cdk-virtual-scroll-viewport>
```
First ask: slow to **start** or slow to **use**? For the start, look at the bundle size (`ng build` prints it) and load less. For use, record a click with the Angular DevTools profiler; usually one method in a template or a huge list is to blame. Give numbers: "main bundle from 1.9 MB to 600 KB by lazy routes and replacing moment.js".

### How does Angular prevent XSS?
```ts
@Component({ selector: 'app-x', template: `<p>{{ text }}</p><div [innerHTML]="text"></div>` })
class Page { readonly text = `<b>hi</b><img src="x" onerror="steal()">`; }

// try it
const page = await render(Page);
console.log(page.el.querySelector('p')!.textContent);          // prints <b>hi</b><img src="x" onerror="steal()">
console.log(page.el.querySelector('div')!.innerHTML);          // prints <b>hi</b><img src="x">
```
Interpolation showed the text as text. `[innerHTML]` kept the harmless bold and removed `onerror`, the part that would have run. You lose this protection if you go around Angular: `element.nativeElement.innerHTML = …`, `bypassSecurityTrustHtml`, or a template built from user input. A `Content-Security-Policy` header is a second line of defence.

### And CSRF?
```ts
// not run: set-up
provideHttpClient(withXsrfConfiguration({ cookieName: 'XSRF-TOKEN', headerName: 'X-XSRF-TOKEN' }))
// Spring Security:  http.csrf(c -> c.spa())
```
A foreign page can make your browser **send** the cookie to the bank, but it cannot **read** it. So a request that also carries the cookie's value in a header must come from your own page. Angular adds the header only for POST, PUT and the like, and only to your own origin. If you send a token in the `Authorization` header and use no cookies, this attack does not work in the first place.

### How do you test a component?
```ts
@Component({ selector: 'app-greet', template: `<p>Hello {{ name() }}</p><button (click)="left.emit()">Bye</button>` })
class Greet { readonly name = input.required<string>(); readonly left = output<void>(); }

// try it
const fixture = TestBed.createComponent(Greet);
fixture.componentRef.setInput('name', 'Asha');
let left = 0; fixture.componentInstance.left.subscribe(() => left++);
await fixture.whenStable();
console.log(fixture.nativeElement.querySelector('p').textContent);   // prints Hello Asha
fixture.nativeElement.querySelector('button').click();
console.log(left);                                                   // prints 1
```
Test what goes in and what comes out: the input, the page and the output. Do not test private methods, or each clean-up of the code breaks the tests. A good test reads like a sentence: "given the name Asha, it greets Asha". Put calculations into plain functions, which need no `TestBed` at all.

### How do you upgrade?
```bash
ng version
ng update                                          # shows what can be updated
ng update @angular/core@21 @angular/cli@21         # one major version at a time
npm test && git commit -am "Angular 21"
ng update @angular/core@22 @angular/cli@22
ng generate @angular/core:control-flow             # *ngIf -> @if, whenever you like
```
Each step brings scripts that change your code, and they expect the version before; this is why you must not jump. Usually Angular is not what holds you up, but an old component library that does not support the new version. So check those first. The site `angular.dev/update-guide` gives a list for your pair of versions. Update every six months in small steps, and it stays easy.

### What is TypeScript, and why does Angular use it?
```ts
interface User { id: number; name: string; email?: string }
const label = (u: User) => `${u.name} <${u.email ?? 'no email'}>`;

// try it
console.log(label({ id: 1, name: 'Asha' }));         // prints Asha <no email>
const fromServer = JSON.parse('{"id":"one"}') as User;
console.log(typeof fromServer.id);                   // prints string
```
`label({ id: 1 })` would not compile, as the name is missing. The last lines show the limit: types exist only while compiling. `as User` is a promise that nobody checks, and the "number" was a text. Data from outside must be checked at run time, by hand or with a library such as Zod.

### What does the Angular CLI do?
```bash
ng new shop --style=scss --ssr=false
ng generate component user-card      # short: ng g c user-card
ng serve --open                      # rebuilds at each save
ng build                             # optimised files in dist/
ng add @angular/material             # installs a library and sets it up
```
Its real worth is that all projects look the same, and that `ng update` can change them by script. The configuration is in `angular.json`. If a build works on your machine and not in the pipeline, use `npm ci` there and the same Node version. Under the hood, new projects are built with esbuild and served with Vite.

### How does an Angular app start?
```ts
// not run: main.ts
bootstrapApplication(App, {
  providers: [
    provideRouter(routes, withComponentInputBinding()),
    provideHttpClient(withInterceptors([authInterceptor])),
    provideAppInitializer(() => inject(Settings).load()),       // the app waits for this
  ],
}).catch(err => console.error(err));
```
The browser loads `index.html`, which contains only `<app-root></app-root>` and the scripts. `main.ts` runs, creates the root injector from the providers, creates `App`, and puts it into that tag. Then the router looks at the URL and loads the first page. If the page stays white, open the console: an error before this point leaves `<app-root>` empty.

### What is a template reference variable?
```ts
@Component({ selector: 'app-x', template: `<input #box value="hi" /><button (click)="said.set(box.value)">Say</button> {{ said() }}` })
class Page {
  protected readonly said = signal('');
  private readonly box = viewChild.required<ElementRef<HTMLInputElement>>('box');
  constructor() { afterNextRender(() => this.box().nativeElement.focus()); }
}

// try it
const page = await render(Page);
await page.click();
console.log(page.text);   // prints Say hi
```
In the template, `box` is simply the input element, so reading its value needs no binding. In the class you need `viewChild`, and only after the first drawing, hence `afterNextRender`. Setting the focus is a fair use. For changing text or classes, use bindings and not the element. On a component, `#x` gives you the component object.

### `viewChild` vs `contentChild`?
```ts
@Component({ selector: 'app-tab', template: `` }) class Tab { readonly title = input(''); }
@Component({ selector: 'app-tabs', imports: [Tab], template: `<app-tab title="own" /><ng-content />` })
class Tabs {
  readonly inView = viewChild(Tab);
  readonly inContent = contentChild(Tab);
}
@Component({ selector: 'app-x', imports: [Tabs, Tab], template: `<app-tabs><app-tab title="from parent" /></app-tabs>` })
class Page { readonly tabs = viewChild.required(Tabs); }

// try it
const tabs = (await render(Page)).component.tabs();
console.log(tabs.inView()?.title(), '/', tabs.inContent()?.title());   // prints own / from parent
```
Ask: who wrote the tag? If it is in my own template, it is a view child. If my user put it between my tags, it is a content child. `viewChildren` and `contentChildren` return all of them, for instance every tab, so that a tab bar can show their titles. Older code has `@ViewChild` and `@ContentChild`.

### What is `@let`?
```ts
@Component({ selector: 'app-x', template: `@let total = price() * count(); @if (total > 100) { Free delivery ({{ total }}) } @else { {{ total }} + 5 delivery }` })
class Page { readonly price = input(30); readonly count = input(2); }

// try it
const page = await render(Page);
console.log(page.text);          // prints 60 + 5 delivery
await page.set('count', 4);
console.log(page.text);          // prints Free delivery (120)
```
The name is known from its line downwards and only inside its block, and an event handler cannot assign to it. It is also handy with `@let user = user$ | async;`, which subscribes once where people used to write the pipe three times. If the expression grows, or if you want to test it, use a `computed` in the class.

### How do you loop with an index?
```ts
@Component({ selector: 'app-x', template: `@for (c of cities; track c; let i = $index, last = $last) { {{ i + 1 }}. {{ c }}{{ last ? '' : ',' }} }` })
class Page { readonly cities = ['Pune', 'Goa', 'Agra']; }

// try it
console.log((await render(Page)).text);   // prints 1. Pune, 2. Goa, 3. Agra
```
In nested loops, `$index` belongs to the inner one, so give the outer index a name with `let`. For striped rows, CSS `:nth-child(even)` is simpler than `$even`. In old templates you see the same as `*ngFor="let c of cities; let i = index; let last = last"`.

### What do `?.`, `??` and `!` do in a template?
```ts
@Component({ selector: 'app-x', template: `{{ user()?.address?.city ?? 'unknown' }}` })
class Page { readonly user = input<{ address?: { city: string } } | null>(null); }

// try it
const page = await render(Page);
console.log(page.text);                                    // prints unknown
await page.set('user', { address: { city: 'Pune' } });
console.log(page.text);                                    // prints Pune
```
The user is still null while the request is running, so without `?.` the page would fail in the first moment. `user()!.name` compiles and then breaks at run time. If a template is full of question marks, it is cleaner to write one `@if (user(); as u) { … }` around it: inside the block, `u` is certainly there.

### How do you chain pipes and give them arguments?
```ts
@Component({ selector: 'app-x', imports: [DatePipe, UpperCasePipe, CurrencyPipe], template: `{{ day | date: 'dd MMM' | uppercase }}, {{ 1234.5 | currency: 'EUR' }}` })
class Page { readonly day = new Date(2026, 11, 24); }

// try it
console.log((await render(Page)).text);   // prints 24 DEC, €1,234.50
```
First the date became text, then the text became capitals; the other way round would fail. The number format follows the app's language: with `LOCALE_ID` set to `de` you would see `1.234,50 €`. In a longer expression, put brackets around the pipe: `(name | uppercase) + '!'`.

### How do you write your own pipe?
```ts
@Pipe({ name: 'shorten' })
class ShortenPipe implements PipeTransform {
  transform(text: string | null, max = 10): string {
    if (!text) return '';
    return text.length > max ? text.slice(0, max) + '…' : text;
  }
}
@Component({ selector: 'app-x', imports: [ShortenPipe], template: `{{ 'Interview questions' | shorten }} / {{ 'Interview questions' | shorten: 5 }}` })
class Page { }

// try it
console.log(new ShortenPipe().transform(null) === '');   // prints true
console.log((await render(Page)).text);                  // prints Interview … / Inter…
```
A pipe is a plain class with one method, so you can test it without Angular, as in the first line. Handle `null`, because data is often not there yet. What stands left of `|` is the first argument, and the values after the colon follow. Do not send HTTP requests from a pipe.

### How do you write an attribute directive?
```ts
@Directive({
  selector: '[appHighlight]',
  host: { '(mouseenter)': 'on.set(true)', '(mouseleave)': 'on.set(false)', '[style.background]': 'on() ? color() : ""' },
})
class Highlight {
  readonly color = input('yellow', { alias: 'appHighlight' });
  protected readonly on = signal(false);
}
@Component({ selector: 'app-x', imports: [Highlight], template: `<p appHighlight="pink">text</p>` })
class Page { }

// try it
const page = await render(Page), p = page.el.querySelector('p')!;
p.dispatchEvent(new Event('mouseenter')); await page.settle();
console.log(p.style.background);          // prints pink
p.dispatchEvent(new Event('mouseleave')); await page.settle();
console.log(p.style.background === '');   // prints true
```
`host` describes the element on which the directive sits: which events to hear and which properties to set. The alias allows `appHighlight="pink"` in place of two attributes. Good uses in practice: focus on opening, a click outside a menu, hiding a button without permission. For a mere hover colour, CSS `:hover` is enough; say so.

### How do you build a two-way binding for your own component?
```ts
@Component({ selector: 'app-stepper', template: `<button (click)="value.set(value() + 1)">+</button>` })
class Stepper { readonly value = model(0); }
@Component({ selector: 'app-x', imports: [Stepper], template: `<app-stepper [(value)]="count" /> {{ count() }}` })
class Page { readonly count = signal(5); }

// try it
const page = await render(Page);
await page.click();
console.log(page.text);   // prints + 6
```
`model` is an input that the child may also write to; Angular adds an output named `valueChange` by itself. In the parent you pass the signal, not its value: `count` and not `count()`. Use it for things that are like an input field, such as a date picker. For business data, an event is clearer: "the child asks, the parent decides".

### How do you show a component chosen at run time?
```ts
@Component({ selector: 'app-text', template: `text: {{ value() }}` }) class TextField { readonly value = input(''); }
@Component({ selector: 'app-stars', template: `stars: {{ '*'.repeat(+value()) }}` }) class StarField { readonly value = input(''); }
@Component({ selector: 'app-x', imports: [NgComponentOutlet], template: `<ng-container *ngComponentOutlet="types[kind()]; inputs: { value: value() }" />` })
class Field {
  readonly kind = input<'text' | 'stars'>('text'); readonly value = input('');
  protected readonly types = { text: TextField, stars: StarField };
}

// try it
console.log((await render(Field, { kind: 'text', value: 'hi' })).text);     // prints text: hi
console.log((await render(Field, { kind: 'stars', value: '3' })).text);     // prints stars: ***
```
This suits forms or dashboards whose layout comes from the server: "field 1 is a text, field 2 is stars". The map from name to component is also a safety check, since the server cannot name just anything. With two or three fixed choices, a simple `@switch` is easier to read, and the compiler checks its inputs.

### What does `:host` do in CSS?
```css
:host           { display: block; padding: 8px; }    /* the <app-card> element itself */
:host(.active)  { border: 2px solid green; }         /* when the parent sets class="active" */
p               { color: grey; }                     /* only the <p> in THIS component */
```
A component's own tag is `display: inline` by default, and so width and margins seem to have no effect; `:host { display: block }` is the first line in many components. Angular adds an attribute such as `_ngcontent-abc` to your elements and rules, and thus styles stay inside. To let a parent choose colours, use CSS variables: `color: var(--card-color, black)`. `::ng-deep` breaks through the border and is deprecated.

### How do you use animations?
```ts
// not run: needs a real browser to see the movement
@Component({
  selector: 'app-note',
  template: `@if (open()) { <p animate.enter="fade-in" animate.leave="fade-out">Saved</p> }`,
  styles: `.fade-in { animation: fade 200ms } .fade-out { animation: fade 200ms reverse } @keyframes fade { from { opacity: 0 } }`,
})
class Note { readonly open = input(false); }
```
The interesting part is `animate.leave`: normally `@if` removes the element at once, and there is nothing left to animate. Angular waits here until the CSS animation has finished. Animate `opacity` and `transform`, which are smooth, rather than `width` or `top`. Respect people who switched motion off: `@media (prefers-reduced-motion: reduce)`.

### Is `@Injectable` needed on every service?
```ts
@Injectable({ providedIn: 'root' }) class Clock { now() { return '10:00'; } }
@Injectable({ providedIn: 'root' }) class Greeter {
  private readonly clock = inject(Clock);
  greet() { return `It is ${this.clock.now()}`; }
}

// try it
console.log(TestBed.inject(Greeter).greet());   // prints It is 10:00
```
A class without it can still be used if you list it under `providers` and it injects nothing through the constructor. But that is a rule with exceptions, so always writing it is simpler. With `providedIn: 'root'`, the service is created at the first use, and if nobody uses it, it does not even get into the bundle.

### How are injectors arranged?
```ts
const COLOR = new InjectionToken<string>('color');
@Component({ selector: 'app-leaf', template: `{{ color }} ` }) class Leaf { readonly color = inject(COLOR); }
@Component({ selector: 'app-box', imports: [Leaf], template: `<app-leaf />`, providers: [{ provide: COLOR, useValue: 'red' }] }) class Box { }
@Component({ selector: 'app-x', imports: [Leaf, Box], template: `<app-leaf /><app-box />` }) class Page { }

// try it
TestBed.configureTestingModule({ providers: [{ provide: COLOR, useValue: 'blue' }] });
console.log((await render(Page)).text);   // prints blue red
```
The same `Leaf` got two colours, depending on where it stands. Angular asks upwards from the element, like CSS inheritance: `Box` had an answer, so the root was not asked. This is how a whole part of a page can get its own settings. `NullInjectorError: No provider for X` means that nobody on the way up knew it.

### How do you make a dependency optional?
```ts
class Logger { log() { return 'logged'; } }
@Component({ selector: 'app-x', template: `` })
class Page { private readonly logger = inject(Logger, { optional: true }); save() { return this.logger?.log() ?? 'no logger'; } }

// try it
console.log((await render(Page)).component.save());   // prints no logger
```
Useful in a library: it works alone, and better if the app provides a logger. TypeScript now says `Logger | null`, so you cannot forget the check. `skipSelf` starts the search at the parent, for example so that a nested menu finds the outer one and not itself. If your own app always needs the service, do not make it optional; an early error is better.

### How do you keep state in a larger app?
```ts
interface Todo { id: number; text: string; done: boolean }
@Injectable({ providedIn: 'root' })
class TodoStore {
  private readonly state = signal<Todo[]>([]);
  readonly todos = this.state.asReadonly();
  readonly open = computed(() => this.state().filter(t => !t.done).length);
  add(text: string) { this.state.update(l => [...l, { id: l.length + 1, text, done: false }]); }
  toggle(id: number) { this.state.update(l => l.map(t => t.id === id ? { ...t, done: !t.done } : t)); }
}

// try it
const store = TestBed.inject(TodoStore);
store.add('learn signals'); store.add('sleep'); store.toggle(1);
console.log(store.open(), store.todos().map(t => t.done));   // prints 1 [true,false]
```
Components can read everything and change nothing except through `add` and `toggle`. This gives you most of what people want from NgRx, in fifteen lines. NgRx adds a log of every action, going back in time and strict rules, with much more code; its smaller SignalStore is in between. Do not put everything in a store: whether a menu is open belongs to the menu.

### `effect()`: when should you not use it?
```ts
const country = signal('IN');
const cities: Record<string, string[]> = { IN: ['Pune', 'Goa'], DE: ['Bonn', 'Ulm'] };
const city = linkedSignal(() => cities[country()][0]);         // follows the country, and can be changed

// try it
city.set('Goa');
console.log(city());        // prints Goa
country.set('DE');
console.log(city());        // prints Bonn
```
With an effect ("when the country changes, set the city") there would be a moment with Germany and Goa together, and Angular would have to draw twice. `linkedSignal` has no such moment. A good effect talks to the outside: `effect(() => localStorage.setItem('country', country()))`. A signal you want to read without depending on it goes into `untracked()`.

### What is a `resource`?
```ts
@Component({ selector: 'app-x', template: `@if (user.isLoading()) { loading } @else if (user.error()) { failed } @else { {{ user.value() }} }` })
class Page {
  readonly id = input(1);
  protected readonly user = resource({
    params: () => ({ id: this.id() }),
    loader: async ({ params }) => { await wait(20); if (params.id === 9) throw new Error('gone'); return `user ${params.id}`; },
  });
}

// try it
const page = await render(Page);
await wait(40); await page.settle(); console.log(page.text);                          // prints user 1
await page.set('id', 2); await wait(40); await page.settle(); console.log(page.text); // prints user 2
await page.set('id', 9); await wait(40); await page.settle(); console.log(page.text); // prints failed
```
All three states every screen needs are there, and changing the id was enough to load again. Pass `abortSignal`, which the loader also receives, to `fetch`, so that old requests are really cancelled. Look at `error()` before `value()`: reading the value of a failed resource throws. It is meant for reading; to save, use a normal HTTP call and then `user.reload()`.

### Cold vs hot observable?
```ts
let starts = 0;
const cold$ = defer(() => { starts++; return interval(5).pipe(take(2)); });

// try it
cold$.subscribe(); cold$.subscribe();
console.log('cold starts', starts);          // prints cold starts 2
starts = 0;
const hot$ = cold$.pipe(share());
hot$.subscribe(); hot$.subscribe();
console.log('hot starts', starts);           // prints hot starts 1
```
A cold observable is a film on demand: everybody starts at the beginning. A hot one is live television: if you switch on late, you missed the start. `share()` stops when the last viewer leaves. `shareReplay(1)` also gives latecomers the last value, but keeps the source running, unless you write `shareReplay({ bufferSize: 1, refCount: true })`.

### Which RxJS creation functions do you use?
```ts
const show = async (name: string, o: Observable<unknown>) => console.log(name, await firstValueFrom(o.pipe(toArray())));

// try it
await show('of', of([1, 2]));                                  // prints of [[1,2]]
await show('from', from([1, 2]));                              // prints from [1,2]
await show('promise', from(Promise.resolve('x')));             // prints promise ["x"]
await show('timer', timer(5));                                 // prints timer [0]
await show('interval', interval(2).pipe(take(3)));             // prints interval [0,1,2]
```
The first two lines are the usual question: `of` sends the array as one value, `from` sends each element. `defer` runs its function only when somebody subscribes, so `defer(() => of(Date.now()))` gives a fresh time to each. `timer(0, 5000)` starts at once and then repeats, which is better than `interval` for polling.

### How do you handle HTTP errors?
```ts
@Injectable({ providedIn: 'root' })
class Users {
  private readonly http = inject(HttpClient);
  readonly message = signal('');
  load() {
    return this.http.get<string[]>('/api/users').pipe(
      retry({ count: 2, delay: 5 }),
      catchError((e: HttpErrorResponse) => { this.message.set(e.status === 0 ? 'You appear to be offline' : `Server error ${e.status}`); return of([]); }),
    );
  }
}

// try it
TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
const users = TestBed.inject(Users), server = TestBed.inject(HttpTestingController);
const result = firstValueFrom(users.load());
for (let i = 0; i < 3; i++) { server.expectOne('/api/users').flush('', { status: 503, statusText: 'busy' }); await wait(15); }
console.log(await result, users.message());   // prints [] Server error 503
```
Three requests went out: the first and two repeats. Do not repeat a 400 or 404, since the answer will not change; `delay` can be a function that checks the status. And never repeat a POST blindly. General cases, such as "session expired", belong in an interceptor, and the message for this page belongs here.

### What happens to a stream after an error?
```ts
const parse = (s: string) => { if (s === 'x') throw new Error('bad'); return s; };

// try it
from(['1', 'x', '2']).pipe(map(parse), catchError(() => of('replaced')), toArray()).subscribe(r => console.log('outside', r));
// prints outside ["1","replaced"]
from(['1', 'x', '2']).pipe(mergeMap(s => of(s).pipe(map(parse), catchError(() => of('replaced')))), toArray()).subscribe(r => console.log('inside ', r));
// prints inside  ["1","replaced","2"]
```
In the first line, the 2 never arrived: an error ends a stream for good. In the second, each value has a small stream of its own, and only that one ended. It is the same reason why the search box needs `catchError` inside `switchMap`. If a button "works once and then never again", look for this.

### How do you read headers or the status of a response?
```ts
// try it
TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
const http = TestBed.inject(HttpClient), server = TestBed.inject(HttpTestingController);
http.get<string[]>('/api/users', { observe: 'response' }).subscribe(r => console.log(r.status, r.headers.get('X-Total'), r.body));
server.expectOne('/api/users').flush(['Asha'], { headers: { 'X-Total': '42' } });
// prints 200 42 ["Asha"]
```
By default you get only the body, which is right in most cases. The total number for a page of results or an `ETag` are typical reasons for the whole response. If the header is visible in the browser's network tab but `null` in your code, it is CORS: the server must name it in `Access-Control-Expose-Headers`. For a file, add `responseType: 'blob'`.

### How do you get upload progress?
```ts
// not run: progress events need a real upload
upload(file: File) {
  const body = new FormData();
  body.append('file', file);
  this.http.post('/api/files', body, { reportProgress: true, observe: 'events' }).subscribe(e => {
    if (e.type === HttpEventType.UploadProgress) this.percent.set(Math.round(100 * e.loaded / (e.total ?? e.loaded)));
    if (e.type === HttpEventType.Response) this.done.set(true);
  });
}
```
Do not set the `Content-Type` yourself: the browser adds it together with the "boundary" between the parts, and by hand the server cannot read the file. 100% means the bytes have left the browser, not that the server has finished, so show "processing…" after that. Unsubscribing cancels the upload, which gives you a Cancel button for free.

### What do `router-outlet`, `routerLink` and `routerLinkActive` do?
```ts
@Component({ selector: 'app-a', template: `page A` }) class A { }
@Component({ selector: 'app-shell', imports: [RouterOutlet, RouterLink, RouterLinkActive], template: `<a routerLink="/a" routerLinkActive="on">A</a> <main><router-outlet /></main>` })
class Shell { }

// try it
TestBed.configureTestingModule({ providers: [provideRouter([{ path: 'a', component: A }])] });
const page = await render(Shell);
await page.click('a'); await wait(20); await page.settle();
console.log(page.text, '|', page.el.querySelector('a')!.className);   // prints Apage A | on
```
The page A was placed **behind** the outlet as its neighbour, not inside it, which matters for CSS. With a normal `href="/a"`, the browser would load the whole app again and all state would be lost. For the start page, add `[routerLinkActiveOptions]="{ exact: true }"`, or the link "/" is marked on every page.

### How do you read a route parameter?
```ts
@Component({ selector: 'app-u', template: `{{ id() }} / {{ once }}` })
class UserPage { readonly id = input.required<string>(); readonly once = inject(ActivatedRoute).snapshot.paramMap.get('id'); }

// try it
TestBed.configureTestingModule({ providers: [provideRouter([{ path: 'users/:id', component: UserPage }], withComponentInputBinding())] });
const harness = await RouterTestingHarness.create('/users/7');
await harness.navigateByUrl('/users/8');
console.log(harness.routeNativeElement?.textContent);   // prints 8 / 7
```
The page was not created again, only its input changed, and so the snapshot still says 7. "The next button changes the URL but not the page" is this bug. The parameter is always text; for a number, write `input.required({ transform: numberAttribute })`. The binding also delivers query parameters and resolved data by name.

### Path parameter vs query parameter?
```ts
// try it
TestBed.configureTestingModule({ providers: [provideRouter([{ path: '**', children: [] }])] });
const router = TestBed.inject(Router);
await router.navigate(['/users', 7], { queryParams: { page: 2, sort: 'name' } });
console.log(router.url);                                                              // prints /users/7?page=2&sort=name
await router.navigate([], { queryParams: { page: 3 }, queryParamsHandling: 'merge' });
console.log(router.url);                                                              // prints /users/7?page=3&sort=name
```
Without `users/7` there is no page; without `page=2` there still is. Filters in the URL are worth the trouble: the user can go back, reload, and send the link to a colleague. `merge` keeps the other options. Do not put names, emails or tokens into a URL, because it ends up in logs and in the history.

### What are child routes and named outlets?
```ts
@Component({ selector: 'app-user', imports: [RouterOutlet], template: `User: <router-outlet />` }) class User { }
@Component({ selector: 'app-orders', template: `orders` }) class Orders { }
@Component({ selector: 'app-profile', template: `profile` }) class Profile { }

// try it
TestBed.configureTestingModule({ providers: [provideRouter([{ path: 'user/:id', component: User, children: [
  { path: '', component: Profile }, { path: 'orders', component: Orders } ] }])] });
const harness = await RouterTestingHarness.create('/user/7');
console.log(harness.routeNativeElement?.textContent);        // prints User: profile
await harness.navigateByUrl('/user/7/orders');
console.log(harness.routeNativeElement?.textContent);        // prints User: orders
```
The frame `User` stays, and only the inner part changes, so its data is not loaded again when you switch the tab. A child does not get the parent's `:id` by default; use `withRouterConfig({ paramsInheritanceStrategy: 'always' })`. Named outlets give URLs like `/user/7(side:help)`. They are rare; a dialog or a query parameter is mostly simpler.

### Which guards are there?
```ts
interface HasChanges { dirty(): boolean }
const askFirst: CanDeactivateFn<HasChanges> = page => !page.dirty() || (console.log('ask the user'), false);
@Component({ selector: 'app-e', template: `edit` }) class Edit implements HasChanges { dirty() { return true; } }
@Component({ selector: 'app-h', template: `home` }) class Home { }

// try it
TestBed.configureTestingModule({ providers: [provideRouter([{ path: 'edit', component: Edit, canDeactivate: [askFirst] }, { path: 'home', component: Home }])] });
await RouterTestingHarness.create('/edit');
await TestBed.inject(Router).navigateByUrl('/home');         // prints ask the user
console.log(TestBed.inject(Router).url);                     // prints /edit
```
In a real app, the guard opens a dialog and returns its answer as a promise. It does not fire when the user closes the tab; for that, there is the browser's `beforeunload` event. `canMatch` differs from `canActivate`: if it says no, the router goes on searching, so the same path can lead admins and users to different pages.

### How do you react to route changes?
```ts
@Injectable({ providedIn: 'root' })
class PageViews {
  constructor() {
    inject(Router).events.pipe(filter(e => e instanceof NavigationEnd), takeUntilDestroyed())
      .subscribe(e => console.log('view', e.urlAfterRedirects));
  }
}

// try it
TestBed.configureTestingModule({ providers: [provideRouter([{ path: 'old', redirectTo: 'new' }, { path: 'new', children: [] }])] });
TestBed.inject(PageViews);
await TestBed.inject(Router).navigateByUrl('/old');   // prints view /new
```
`NavigationStart` is good for a progress bar, and `NavigationCancel` and `NavigationError` must switch it off again; this is often forgotten. Page titles need no code of this kind, since a route has a `title` property. The service must be created by somebody at the start, for example with `provideAppInitializer`, or it hears nothing.

### What is `<base href>` for?
```bash
ng build --base-href /shop/
# index.html:  <base href="/shop/">      then main.js is loaded from /shop/main.js,
#                                        and routerLink="/cart" becomes /shop/cart
```
A white page after the release, with 404 for all `.js` files, is mostly a wrong base. The slash at the end is needed: with `/shop`, the browser cuts off the last part and looks in `/`. Write asset paths without a leading slash (`images/logo.png`), or they ignore the base. The server must return `index.html` under this path too.

### A deep link gives 404 on refresh. Why?
```nginx
location / {
    try_files $uri $uri/ /index.html;     # not a file? then let Angular decide
}
```
While you click around, the router only changes the address, and the server is not asked. On refresh, the browser asks the server for `/users/7`, and there is no such file. In Spring Boot, a controller can forward such paths to `/index.html`; leave out `/api`, or a wrong API address returns HTML with status 200, and your JSON code fails with "Unexpected token <".

### FormControl, FormGroup, FormArray, FormBuilder?
```ts
@Component({ selector: 'app-x', template: `` })
class Page {
  private readonly fb = inject(NonNullableFormBuilder);
  readonly form = this.fb.group({
    name: ['Asha', Validators.required],                              // a control
    address: this.fb.group({ city: ['Pune'] }),                       // a group in a group
    phones: this.fb.array([this.fb.control('123')]),                  // a list
  });
}

// try it
const { form } = (await render(Page)).component;
console.log(form.getRawValue());                 // prints {"name":"Asha","address":{"city":"Pune"},"phones":["123"]}
form.controls.address.disable();
console.log(form.value);                         // prints {"name":"Asha","phones":["123"]}
```
The form is a tree, and the state goes upwards: one invalid field makes the whole form invalid. The last line is a well-known trap: a disabled field is **missing** from `value`. If the server needs it, use `getRawValue()`. With the non-nullable builder, `reset()` goes back to the first values and the type stays `string`.

### How do you check two fields together?
```ts
function sameAs(first: string, second: string) {
  return (group: AbstractControl): ValidationErrors | null =>
    group.get(first)?.value === group.get(second)?.value ? null : { different: true };
}
const form = new FormGroup({ password: new FormControl('abc'), again: new FormControl('abd') }, { validators: sameAs('password', 'again') });

// try it
console.log(form.errors, form.controls.again.errors);          // prints {"different":true} null
form.controls.again.setValue('abc');
console.log(form.valid);                                       // prints true
```
The error is on the **group** and not on the field, so in the template you ask for `form.hasError('different')`. If the validator were on the second field, it would not run again when the first one changes. Show the message only when `again` has been touched. "Start date before end date" works in just the same way.

### How do you add fields while the user works?
```ts
@Component({
  selector: 'app-x', imports: [ReactiveFormsModule],
  template: `<form [formGroup]="form"><div formArrayName="phones">@for (c of phones.controls; track c; let i = $index) { <input [formControlName]="i" /><button type="button" (click)="phones.removeAt(i)">x</button> }</div></form>`,
})
class Page {
  private readonly fb = inject(NonNullableFormBuilder);
  readonly form = this.fb.group({ phones: this.fb.array(['111']) });
  readonly phones = this.form.controls.phones;
}

// try it
const page = await render(Page);
page.component.phones.push(new FormControl('222', { nonNullable: true }));
await page.click();                                            // removes the first one
console.log(page.component.form.value, page.el.querySelectorAll('input').length);   // prints {"phones":["222"]} 1
```
Track the control itself, never `$index`: otherwise, after deleting the first row, the texts and the cursor end up in the wrong rows. `type="button"` matters too, because a button inside a form submits it by default. If each row has several fields, fill the array with groups.

### How do you keep async validation cheap?
```ts
let requests = 0;
const free: AsyncValidatorFn = c => timer(15).pipe(switchMap(() => { requests++; return of(c.value === 'asha' ? { taken: true } : null); }));

// try it
const name = new FormControl('', { asyncValidators: free });
for (const text of ['a', 'as', 'ash', 'asha']) name.setValue(text);
await wait(40);
console.log(requests, name.errors);   // prints 1 {"taken":true}
```
Four letters, one request. At every change, Angular unsubscribes from the last validation, so the timer of the first three never came to its end. `debounceTime` does not work here, because the validator is called anew each time. This check is only a help: two people can choose the same name in the same second, so the unique constraint in the database must have the last word.

### Which CSS classes does Angular put on a field?
```ts
@Component({ selector: 'app-x', imports: [ReactiveFormsModule], template: `<input [formControl]="c" />` })
class Page { readonly c = new FormControl('', Validators.required); }

// try it
const page = await render(Page), input = page.el.querySelector('input')!;
console.log(input.className);          // prints ng-untouched ng-pristine ng-invalid
await page.type('input', 'x');
console.log(input.className);          // prints ng-untouched ng-dirty ng-valid
```
With one rule, all fields get a red border at the right time: `input.ng-invalid.ng-touched { border-color: red }`. The `<form>` element has these classes as well, so without the word `input` in the rule the whole form turns red. Colour alone is not enough for everyone: add a text and `aria-invalid`.

### How do you reset a form?
```ts
const plain = new FormGroup({ name: new FormControl('Asha') });
const strict = new FormGroup({ name: new FormControl('Asha', { nonNullable: true }) });

// try it
for (const f of [plain, strict]) { f.controls.name.setValue('Ravi'); f.markAsDirty(); f.reset(); console.log(f.value, f.dirty); }
// prints {"name":null} false
// prints {"name":"Asha"} false
```
The normal control became null, not `''`, and that is a surprise if the code then calls `name.trim()`. With `nonNullable`, it returns to its start value. After saving, call `form.reset(savedValue)`: the text stays, and "unsaved changes" is switched off. After a failed save, do not reset, or the user must type everything again.

### How do you make your own input work with forms?
```ts
@Component({
  selector: 'app-stars', template: `<button type="button" [disabled]="off()" (click)="pick(value() + 1)">{{ value() }} stars</button>`,
  providers: [{ provide: NG_VALUE_ACCESSOR, useExisting: forwardRef(() => Stars), multi: true }],
})
class Stars implements ControlValueAccessor {
  protected readonly value = signal(0); protected readonly off = signal(false);
  private changed: (n: number) => void = () => { }; private touched: () => void = () => { };
  writeValue(n: number | null) { this.value.set(n ?? 0); }                  // form -> screen
  registerOnChange(fn: (n: number) => void) { this.changed = fn; }          // screen -> form
  registerOnTouched(fn: () => void) { this.touched = fn; }
  setDisabledState(off: boolean) { this.off.set(off); }
  protected pick(n: number) { this.value.set(n); this.changed(n); this.touched(); }
}
@Component({ selector: 'app-x', imports: [Stars, ReactiveFormsModule], template: `<app-stars [formControl]="rating" />` })
class Page { readonly rating = new FormControl(3); }

// try it
const page = await render(Page);
console.log(page.text);                                               // prints 3 stars
await page.click();
console.log(page.component.rating.value, page.component.rating.touched);   // prints 4 true
```
Now `app-stars` can be used like any `<input>`, with validators and all. The two usual mistakes: calling `changed` inside `writeValue`, which makes a loop, and forgetting `touched`, after which the error message never appears. `writeValue` gets `null` on reset, so handle it. With signal forms in v22, a component needs only a `value = model()` for this.

### What is Ivy?
```text
@Component({ template: `<p>{{ name }}</p>` }) class X { }

becomes roughly:

static ɵcmp = defineComponent({ template: (rf, ctx) => {
    if (rf & 1) { elementStart(0, 'p'); text(1); elementEnd(); }      // create, once
    if (rf & 2) { advance(); textInterpolate(ctx.name); }             // update, at each check
} })
```
The template becomes plain functions, and only those that are used land in the bundle ("tree shaking"). A component no longer needs to know the module it lives in, and this made standalone components possible. In an interview, one sentence is enough: "Ivy is the compiler since version 9, and there is no other any more."

### What are SSR and hydration?
```ts
// not run: app.routes.server.ts
export const serverRoutes: ServerRoute[] = [
  { path: '', renderMode: RenderMode.Prerender },            // once, at build time
  { path: 'products/:id', renderMode: RenderMode.Server },   // for each request
  { path: 'account/**', renderMode: RenderMode.Client },     // as before, in the browser
];
```
The user sees the page before the JavaScript has arrived. Clicks in that short time are recorded and replayed (`withEventReplay()`). The HTML from server and browser must be the same: a random number or the current time in a template gives a "hydration mismatch". An internal tool behind a login gains nothing from SSR, so say that you would not use it there.

### How do you use different settings per environment?
```ts
interface Config { apiUrl: string }
@Injectable({ providedIn: 'root' })
class Settings {
  private readonly http = inject(HttpClient);
  private config?: Config;
  async load() { this.config = await firstValueFrom(this.http.get<Config>('config.json')); }
  get apiUrl() { return this.config!.apiUrl; }
}

// try it
TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
const settings = TestBed.inject(Settings), loading = settings.load();
TestBed.inject(HttpTestingController).expectOne('config.json').flush({ apiUrl: 'https://test.example.com' });
await loading;
console.log(settings.apiUrl);   // prints https://test.example.com
```
With `environment.ts`, the address is baked in, so each environment needs its own build, and what you tested is not what you release. With `config.json`, the same image goes everywhere and only this file differs. Everything in it can be read by any user. "The API key is in the environment file" is therefore no protection at all.

### What are service workers for in Angular?
```ts
// not run: needs a production build and HTTPS
export class App {
  constructor() {
    const updates = inject(SwUpdate);
    updates.versionUpdates.pipe(filter(e => e.type === 'VERSION_READY'), takeUntilDestroyed())
      .subscribe(() => { if (confirm('A new version is ready. Reload?')) document.location.reload(); });
  }
}
```
It sits between the page and the network and answers from its store, so the app opens in a tunnel too. The other side: after a release, people still see the **old** version at first, and "I cannot see the fix" lands in support. Hence this message. What is cached is decided in `ngsw-config.json`; be careful with API data. To test, use a production build, as `ng serve` does not turn it on by default.

### When do you use a web worker?
```ts
// not run: needs a real browser
// ng generate web-worker prime
const worker = new Worker(new URL('./prime.worker', import.meta.url));
worker.onmessage = ({ data }) => this.result.set(data);
worker.postMessage({ upTo: 10_000_000 });

// prime.worker.ts
addEventListener('message', ({ data }) => postMessage(countPrimes(data.upTo)));
```
JavaScript has one thread for the page: a loop of two seconds means two seconds in which nothing scrolls or reacts. `async` does **not** help, as it only waits and does not calculate somewhere else. Messages are copied, which takes time for large data; an `ArrayBuffer` can be handed over instead. Waiting for a server needs no worker, only heavy calculation does.

### How do you translate an app?
```html
<h1 i18n="page title|Shown at the top@@homeTitle">Welcome</h1>
<p i18n>{count(), plural, =0 {No messages} =1 {One message} other {{{ count() }} messages}}</p>
```
Never build sentences from pieces such as "You have " + n + " messages": word order and plurals differ between languages. The built-in way makes one build for each language, which is fast, but switching needs a reload. Transloco or ngx-translate load texts while running and switch at once. Dates, numbers and currencies must follow the language as well, and German texts are about a third longer, so buttons need room.

### What are Angular elements?
```ts
// not run: needs @angular/elements
const app = await createApplication({ providers: [provideHttpClient()] });
customElements.define('shop-rating', createCustomElement(Rating, { injector: app.injector }));
// any page, even PHP or WordPress:  <shop-rating product="7"></shop-rating>
```
Inputs become attributes and outputs become DOM events. It is a way to bring new parts into an old application step by step, or to give a widget to partners. The cost is that the Angular runtime comes along, a lot for one small button. Always choose a name with a hyphen; the browser standard demands it.

### What is an Angular library?
```bash
ng generate library ui
ng build ui                              # dist/ui, in the Angular Package Format
npm publish dist/ui --registry https://npm.example.com
```
`public-api.ts` decides what others may use; everything else can change freely. Angular must be a `peerDependency`, or the app ends up with two copies of it and strange injection errors. Changing a button for ten applications needs care: version numbers with meaning, a change log, and a page that shows all parts (Storybook). If all apps are in one repository, you do not need to publish at all.

### What is a micro front end?
```ts
// not run: the shell application, with Native Federation
export const routes: Routes = [
  { path: 'orders',  loadChildren: () => loadRemoteModule('orders', './routes').then(m => m.routes) },
  { path: 'billing', loadChildren: () => loadRemoteModule('billing', './routes').then(m => m.routes) },
];
```
The orders team can release on Tuesday without asking anyone, and the shell loads its newest version. In return, you must settle who owns the login, how the design stays the same, and what happens when the parts need different Angular versions. A failing part must not take the page with it. With one or two teams, lazy routes in one application give nearly the same with far less trouble.

### What are test harnesses?
```ts
// not run: needs @angular/material
const loader = TestbedHarnessEnvironment.loader(fixture);
const select = await loader.getHarness(MatSelectHarness.with({ selector: '#country' }));
await select.open();
await select.clickOptions({ text: 'India' });
expect(await select.getValueText()).toBe('India');
```
Without it, your test would search for `.mat-mdc-select-panel .mdc-list-item`, and the next Material version would break it although nothing is wrong. The harness is kept up to date by the people who write the component. It also waits for Angular by itself, so there are no forgotten `whenStable` calls. Libraries inside a company can offer their own.

### Which old questions can you skip?
```ts
// not run: how the same thing looked before and looks now
@NgModule({ declarations: [App, UserCard], imports: [BrowserModule, HttpClientModule], bootstrap: [App] })
export class AppModule { }
platformBrowserDynamic().bootstrapModule(AppModule);

bootstrapApplication(App, { providers: [provideHttpClient()] });     // today: each component imports what it uses
```
Learn to **read** the old form, because many companies still have it, but answer with the new one. A good sentence in the interview: "In modules, you declared each component once and exported it; since version 19, components are standalone by default, and modules are only needed for old libraries." Then nobody can ask you much more about `forRoot`.
