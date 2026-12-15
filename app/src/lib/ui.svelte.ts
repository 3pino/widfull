import { TabUi } from '@3pino/app-kit-web/shell';

export type Tab = 'home' | 'lockscreen' | 'shizuku' | 'settings';

/** Screen state: toasts, confirmations, the current tab and the back layers (the shared TabUi). */
export const ui = new TabUi<Tab>('home');
