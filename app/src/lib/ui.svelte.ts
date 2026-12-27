import { TabUi } from '@3pino/app-kit-web/shell';

export type Tab = 'home' | 'lockscreen' | 'shizuku' | 'settings';
/** The sub-pages of Settings */
export type SettingsSub = 'diag';

/** A rejected Android plugin command is a `{ message }` object, not a string. */
export function errorText(e: unknown): string {
  return String((e as { message?: unknown } | null)?.message ?? e);
}

/** Screen state: toasts, confirmations, the current tab and the back layers (the shared TabUi), and the settings sub-page. */
class Ui extends TabUi<Tab> {
  settingsSub = $state<SettingsSub | null>(null);
  /** 不足している権限を表示する依頼の数。ホームが、その行を開く */
  permissionsRequested = $state(0);

  showPermissions() {
    this.selectTab('home');
    this.permissionsRequested += 1;
  }

  protected tabChanged(tab: Tab) {
    if (tab !== 'settings') this.settingsSub = null;
  }
}

export const ui = new Ui('home');
