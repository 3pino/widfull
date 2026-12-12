import { native } from './native';
import {
  createDefaultConfig,
  type FullwidConfig,
  type FullwidStatus,
  type InstalledApp,
} from './types';

class Store {
  status = $state<FullwidStatus | null>(null);
  config = $state<FullwidConfig>(createDefaultConfig());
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

  async saveConfig(next: FullwidConfig) {
    this.saving = true;
    try {
      this.config = await native.setConfig(next);
    } finally {
      this.saving = false;
    }
  }
}

export const store = new Store();
