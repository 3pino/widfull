import { native } from './native';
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

  async saveConfig(next: WidfullConfig) {
    this.saving = true;
    try {
      this.config = await native.setConfig(next);
    } finally {
      this.saving = false;
    }
  }
}

export const store = new Store();
