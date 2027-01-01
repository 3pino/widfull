import { TabUi } from '@3pino/app-kit-web/shell';

export type Tab = 'home' | 'lockscreen' | 'shizuku' | 'settings';
export type SettingsSub = 'diag' | 'theme';

/** A rejected Android plugin command is a `{ message }` object, not a string. */
export function errorText(e: unknown): string {
  return String((e as { message?: unknown } | null)?.message ?? e);
}

class Ui extends TabUi<Tab> {
  settingsSub = $state<SettingsSub | null>(null);
  /** 不足している権限を表示する依頼（表示したら false に戻す） */
  permissionsRequested = $state(false);

  showPermissions() {
    this.selectTab('home');
    this.permissionsRequested = true;
  }

  protected tabChanged(tab: Tab) {
    if (tab !== 'settings') this.settingsSub = null;
  }
}

export const ui = new Ui('home');
