import { Shell } from '@3pino/app-kit-web/shell';

export type Tab = 'home' | 'lockscreen' | 'shizuku' | 'settings';

const MOBILE_QUERY = '(max-width: 767px)';

class Ui {
  readonly shell = new Shell();
  tab = $state<Tab>('home');
  isMobile = $state(typeof matchMedia === 'function' ? matchMedia(MOBILE_QUERY).matches : false);
  private layers: { close: () => void }[] = [];
  private layersChanged = $state(0);
  private changes = 0;

  constructor() {
    if (typeof matchMedia === 'function') {
      matchMedia(MOBILE_QUERY).addEventListener('change', (e) => (this.isMobile = e.matches));
    }
  }

  toast(text: string, kind: 'info' | 'error' = 'info', action?: { label: string; run: () => void }, ms: number | null = 5000) {
    return this.shell.toast(text, kind, action, ms);
  }

  confirm = (opts: Parameters<Shell['confirm']>[0]) => this.shell.confirm(opts);

  selectTab(tab: Tab) {
    this.tab = tab;
    for (const l of [...this.layers].reverse()) l.close();
  }

  pushLayer(close: () => void): () => void {
    const entry = { close };
    this.layers = [...this.layers, entry];
    this.layersChanged = ++this.changes;
    return () => {
      this.layers = this.layers.filter((l) => l !== entry);
      this.layersChanged = ++this.changes;
    };
  }

  depth(): number {
    void this.layersChanged;
    return this.layers.length + (this.tab === 'home' ? 0 : 1);
  }

  back(): boolean {
    const top = this.layers.at(-1);
    if (top) {
      this.layers = this.layers.slice(0, -1);
      this.layersChanged = ++this.changes;
      top.close();
      return true;
    }
    if (this.tab !== 'home') {
      this.selectTab('home');
      return true;
    }
    return false;
  }
}

export const ui = new Ui();
