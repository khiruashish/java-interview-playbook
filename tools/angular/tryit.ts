import { Type } from '@angular/core';
import { TestBed } from '@angular/core/testing';
export async function render<T>(type: Type<T>, inputs: Record<string, unknown> = {}) {
  const fixture = TestBed.createComponent(type);
  for (const [k, v] of Object.entries(inputs)) fixture.componentRef.setInput(k, v);
  await fixture.whenStable();
  const el = fixture.nativeElement as HTMLElement;
  return {
    el, fixture, component: fixture.componentInstance,
    get text() { return (el.textContent ?? '').replace(/\s+/g, ' ').trim(); },
    async settle() { await fixture.whenStable(); },
    async click(selector = 'button') { (el.querySelector(selector) as HTMLElement).click(); await fixture.whenStable(); },
    async set(name: string, value: unknown) { fixture.componentRef.setInput(name, value); await fixture.whenStable(); },
    async type(selector: string, text: string) { const i = el.querySelector(selector) as HTMLInputElement; i.value = text; i.dispatchEvent(new Event('input')); await fixture.whenStable(); },
  };
}
export const wait = (ms: number) => new Promise(r => setTimeout(r, ms));
