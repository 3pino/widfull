<script lang="ts">
  import { onMount, untrack } from 'svelte';
  import House from '@lucide/svelte/icons/house';
  import LayoutGrid from '@lucide/svelte/icons/layout-grid';
  import Settings from '@lucide/svelte/icons/settings';
  import Terminal from '@lucide/svelte/icons/terminal';
  import NavBar, { type NavBarItem } from '@3pino/ui-kit-web/NavBar.svelte';
  import { watchTabSlide } from '@3pino/ui-kit-web/slide.svelte';
  import { updateRestart } from '@3pino/app-kit-web/core/updateRestart';
  import { startAppShell } from '@3pino/app-kit-web/shell';
  import ConfirmDialog from '@3pino/app-kit-web/shell/ConfirmDialog.svelte';
  import Toasts from '@3pino/app-kit-web/shell/Toasts.svelte';
  import { showUpdateBadge, UPDATE_BADGE_LABEL } from '@3pino/app-kit-web/updater';
  import Home from './components/Home.svelte';
  import LockEditor from './components/LockEditor.svelte';
  import SettingsPage from './components/Settings.svelte';
  import ShizukuPage from './components/ShizukuPage.svelte';
  import { isAndroid } from './lib/native';
  import { permissionState } from './lib/permissionState.svelte';
  import { store } from './lib/store.svelte';
  import { errorText, ui, type Tab } from './lib/ui.svelte';
  import { updater } from './lib/updater.svelte';

  // Brought back after an update: the tab and the settings sub-page
  updateRestart.tabs(ui);
  const settingsSub = () => ui.settingsSub;
  // The same getter in the background: it only reads, and nothing changes the sub-page while the app is away.
  updateRestart.screen('settingsSub', settingsSub, (sub) => (ui.settingsSub = sub), settingsSub);

  onMount(() => {
    void store.loadAll().catch((e) => ui.toast(errorText(e), 'error'));

    const syncStatus = () => {
      if (document.visibilityState === 'visible') {
        void store.refreshStatus().catch(() => {});
      }
    };
    // 画面に戻ったら、外で変わった設定（共有ストレージのコピー）を取り込む。壊れた設定は、保存するときに扱う
    const syncConfig = () => {
      if (document.visibilityState === 'visible') void store.refreshConfig().catch(() => {});
    };

    const timer = setInterval(syncStatus, 1500);
    document.addEventListener('visibilitychange', syncStatus);
    document.addEventListener('visibilitychange', syncConfig);
    window.addEventListener('focus', syncStatus);

    return () => {
      clearInterval(timer);
      document.removeEventListener('visibilitychange', syncStatus);
      document.removeEventListener('visibilitychange', syncConfig);
      window.removeEventListener('focus', syncStatus);
    };
  });

  // 権限の不足は、ナビの印と Pinohub の通知で伝える。読み込む前の既定の設定の一覧を渡さないように、読めてから始める
  const ready = $derived(store.loaded && store.status !== null);
  $effect(() => {
    if (!isAndroid || !ready) return;
    return untrack(() => permissionState.start(() => ui.showPermissions()));
  });
  // 必要な設定が変わったら確認し直す
  const neededKey = $derived(permissionState.needed.map((p) => p.id).join());
  $effect(() => {
    void neededKey;
    untrack(() => permissionState.refresh());
  });

  // Viewport, zoom, context menu, update watch, external links, developer tools (Ctrl+Shift+I / F12),
  // back (Alt+Left and Android's back), and back cancelling a confirmation.
  startAppShell({
    nav: ui,
    depthKey: 'widfullDepth',
    update: {
      updater,
      keyPrefix: 'widfull',
      notify: (version) =>
        ui.toast(`新しいバージョン v${version} があります`, 'info', {
          label: '設定を開く',
          run: () => ui.selectTab('settings'),
        }),
    },
    confirmLayer: { request: () => ui.shell.confirmReq, pushLayer: (close) => ui.pushLayer(close) },
  });

  const lacking = $derived(permissionState.missing.length > 0 ? '権限' : null);
  const items = $derived<NavBarItem[]>([
    { id: 'home', label: 'Home', icon: House, alert: lacking },
    { id: 'lockscreen', label: 'Lockscreen', icon: LayoutGrid },
    { id: 'shizuku', label: 'Shizuku', icon: Terminal },
    { id: 'settings', label: 'Settings', icon: Settings, alert: showUpdateBadge(updater.state) ? UPDATE_BADGE_LABEL : null },
  ]);

  let mainEl = $state<HTMLElement>();
  watchTabSlide({
    host: () => mainEl,
    tab: () => ui.tab,
    order: () => items.map((i) => i.id),
    vertical: () => !ui.isMobile,
  });
</script>

<div class="shell" class:shell-mobile={ui.isMobile}>
  <main class="shell-main" bind:this={mainEl}>
    {#if ui.tab === 'home'}
      <Home />
    {:else if ui.tab === 'lockscreen'}
      <LockEditor />
    {:else if ui.tab === 'shizuku'}
      <ShizukuPage />
    {:else}
      <SettingsPage {updater} />
    {/if}
  </main>
  <NavBar
    id="nav-bar"
    class="app-nav-bar {ui.isMobile ? '' : 'nav-bar-side'}"
    label="ナビゲーション"
    {items}
    selected={ui.tab}
    onselect={(id) => (id === 'home' && lacking ? ui.showPermissions() : ui.selectTab(id as Tab))}
  />
</div>
<Toasts toasts={ui.shell.toasts} dismiss={(id) => ui.shell.dismiss(id)} />
<ConfirmDialog request={ui.shell.confirmReq} />
