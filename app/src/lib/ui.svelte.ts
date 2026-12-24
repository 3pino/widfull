import { TabUi } from '@3pino/app-kit-web/shell';

export type Tab = 'home' | 'lockscreen' | 'shizuku' | 'settings';

/** A rejected Android plugin command is a `{ message }` object, not a string. */
export function errorText(e: unknown): string {
  return String((e as { message?: unknown } | null)?.message ?? e);
}

/** Screen state: toasts, confirmations, the current tab and the back layers (the shared TabUi). */
export const ui = new TabUi<Tab>('home');
