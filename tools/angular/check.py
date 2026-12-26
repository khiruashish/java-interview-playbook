"""Runs the Angular examples in details/angular.md as tests and compares what they print.

python3 tools/angular/check.py <folder of a new Angular project>
Make the project with: npx @angular/cli new demo --defaults
Only src/app/ex and src/app/tryit.ts in that project are written. Not part of the GitHub workflow.
"""
import json
import re
import shutil
import subprocess
import sys
from pathlib import Path

root = Path(__file__).resolve().parents[2]
here = Path(sys.argv[1])
out = here / "src/app/ex"
out.mkdir(exist_ok=True)
shutil.copy(Path(__file__).with_name("tryit.ts"), here / "src/app/tryit.ts")
for f in out.glob('*.ts'): f.unlink()
names={'@angular/core':'''Component Directive Pipe PipeTransform Injectable InjectionToken inject signal computed effect linkedSignal input output model viewChild contentChild ElementRef TemplateRef ViewContainerRef ChangeDetectorRef ChangeDetectionStrategy DestroyRef Type ViewEncapsulation OnInit OnDestroy OnChanges AfterViewInit AfterContentInit DoCheck AfterContentChecked AfterViewChecked resource afterNextRender untracked Injector EnvironmentInjector ErrorHandler provideAppInitializer forwardRef SecurityContext runInInjectionContext booleanAttribute Input Output EventEmitter''',
'@angular/common':'NgTemplateOutlet NgComponentOutlet NgClass AsyncPipe UpperCasePipe DatePipe CurrencyPipe Location',
'@angular/forms':'FormControl FormGroup FormArray FormBuilder Validators ReactiveFormsModule FormsModule AbstractControl ValidationErrors NG_VALUE_ACCESSOR ControlValueAccessor AsyncValidatorFn ValidatorFn NonNullableFormBuilder',
'@angular/router':'provideRouter Router RouterOutlet RouterLink RouterLinkActive ActivatedRoute CanActivateFn CanDeactivateFn CanMatchFn ResolveFn NavigationEnd withComponentInputBinding Routes',
'@angular/router/testing':'RouterTestingHarness',
'@angular/common/http':'HttpClient provideHttpClient withInterceptors HttpInterceptorFn HttpErrorResponse HttpContext HttpContextToken httpResource HttpEventType HttpHeaders',
'@angular/common/http/testing':'provideHttpClientTesting HttpTestingController',
'@angular/core/testing':'TestBed','@angular/core/rxjs-interop':'toSignal toObservable takeUntilDestroyed',
'@angular/platform-browser':'DomSanitizer',
'rxjs':'Observable Subject BehaviorSubject ReplaySubject of from fromEvent interval timer defer forkJoin combineLatest firstValueFrom map filter switchMap mergeMap concatMap exhaustMap delay take tap share shareReplay catchError retry throwError debounceTime distinctUntilChanged toArray startWith scan finalize',
'../tryit':'render wait'}
allnames={n:m for m,l in names.items() for n in l.split()}
jobs=[]
for part in re.split(r'^### ',(root/'details/angular.md').read_text(),flags=re.M)[1:]:
    q=part.split('\n',1)[0]
    for code in re.findall(r'```ts\n(.*?)```',part,re.S):
        if code.startswith('// not run'): continue
        i=len(jobs); decl,_,tryit=code.partition('// try it\n'); used={}
        bare=set(re.findall(r'\b[A-Za-z_]\w*\b',code)); declared=set(re.findall(r'\b(?:class|const|function|interface|type|let)\s+(\w+)',decl))
        for n in bare:
            if n in allnames and n not in declared: used.setdefault(allnames[n],[]).append(n)
        want=[x.rstrip() for x in re.findall(r'// prints ?(.*)$',code,re.M)]
        src=''.join(f"import {{ {', '.join(sorted(v))} }} from '{m}';\n" for m,v in used.items())
        src+=decl+f'''
it({json.dumps(q)}, async () => {{
  const lines: string[] = []; const old = console.log;
  console.log = (...a: unknown[]) => {{ lines.push(a.map(x => typeof x === 'object' && x !== null ? JSON.stringify(x) : String(x)).join(' ')); }};
  try {{
{tryit}
  }} finally {{ console.log = old; }}
  expect(lines).toEqual({json.dumps(want,ensure_ascii=False)});
}});
'''
        (out/f'e{i:03}.spec.ts').write_text(src); jobs.append(q)
print(len(jobs),'examples')
r=subprocess.run(['npx','ng','test','--watch=false','--include=src/app/ex/*.spec.ts'],cwd=here,capture_output=True,text=True,timeout=170)
t=re.sub(r'\x1b\[[0-9;]*m','',r.stdout+r.stderr); print('exit',r.returncode); print(t[-1500:] if r.returncode==0 else t[:9000])
sys.exit(r.returncode)
