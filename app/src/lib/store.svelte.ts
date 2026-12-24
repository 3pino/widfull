import { native } from './native';
import { ui } from './ui.svelte';
import {
  createDefaultConfig,
  type InstalledApp,
  type WidfullConfig,
  type WidfullStatus,
} from './types';

class Store {
  status = $state<WidfullStatus | null>(null);
  config = $state<WidfullConfig>(createDefaultConfig());
  apps = $state<InstalledApp[]>([]);
  loading = $state(false);
  saving = $state(false);
  loaded = $state(false);

  async loadAll() {
    this.loading = true;
    try {
      const [status, config] = await Promise.all([native.status(), native.getConfig()]);
      this.status = status;
      this.config = config;
      this.loaded = true;
    } finally {
      this.loading = false;
    }
  }

  async refreshStatus() {
    this.status = await native.status();
  }

  async loadApps() {
    if (this.apps.length > 0) return this.apps;
    this.apps = await native.installedApps();
    return this.apps;
  }

  /** Applies `change` to the saved settings. False when the user cancels. */
  async saveConfig(change: (config: WidfullConfig) => WidfullConfig): Promise<boolean> {
    this.saving = true;
    try {
      // The screen still shows the defaults after a failed load: read again before saving over it.
      if (!this.loaded && !(await this.reload())) return false;
      this.config = await native.setConfig(change(this.config));
      this.loaded = true;
      return true;
    } finally {
      this.saving = false;
    }
  }

  private async reload(): Promise<boolean> {
    try {
      this.config = await native.getConfig();
      this.loaded = true;
      return true;
    } catch (e) {
      if ((e as { code?: string }).code !== 'broken_settings') throw e;
      return ui.confirm({
        title: '設定が壊れています',
        body: '保存すると初期の配置になります。',
        okLabel: '保存',
        danger: true,
      });
    }
  }
}

export const store = new Store();
