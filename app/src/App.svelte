<script lang="ts">
  import { onMount, untrack } from 'svelte';
  import House from '@lucide/svelte/icons/house';
  import LayoutGrid from '@lucide/svelte/icons/layout-grid';
  import Settings from '@lucide/svelte/icons/settings';
  import Terminal from '@lucide/svelte/icons/terminal';
  import NavBar, { type NavBarItem } from '@3pino/ui-kit-web/NavBar.svelte';
  import { isBackKey, startBackNav } from '@3pino/app-kit-web/core/backNav';
  import { startContextMenuGuard } from '@3pino/app-kit-web/core/contextMenu';
  import { externalLinkHref } from '@3pino/app-kit-web/core/externalLink';
  import { isTauri } from '@3pino/app-kit-web/core/platform';
  import { startViewportSync, startZoomGuard } from '@3pino/app-kit-web/core/viewport';
  import ConfirmDialog from '@3pino/app-kit-web/shell/ConfirmDialog.svelte';
  import Toasts from '@3pino/app-kit-web/shell/Toasts.svelte';
  import { showUpdateBadge, startUpdateWatch, UPDATE_BADGE_LABEL } from '@3pino/app-kit-web/updater';
  import { openUrl } from '@tauri-apps/plugin-opener';
  import Home from './components/Home.svelte';
  import LockEditor from './components/LockEditor.svelte';
  import SettingsPage from './components/Settings.svelte';
  import ShizukuPage from './components/ShizukuPage.svelte';
  import { isAndroid } from './lib/native';
  import { store } from './lib/store.svelte';
  import { ui, type Tab } from './lib/ui.svelte';
  import { updater } from './lib/updater.svelte';

  onMount(() => {
    const stopViewport = startViewportSync();
    const stopZoom = startZoomGuard();
    const stopMenu = startContextMenuGuard();
    const stopUpdate = startUpdateWatch({
      updater,
      keyPrefix: 'widfull',
      notify: (version) =>
        ui.toast(`新しいバージョン v${version} があります`, 'info', {
          label: '設定を開く',
          run: () => ui.selectTab('settings'),
        }),
    });
    void store.loadAll().catch((e) => ui.toast(String(e), 'error'));

    const syncStatus = () => {
      if (document.visibilityState === 'visible') {
        void store.refreshStatus().catch(() => {});
      }
    };
    const timer = setInterval(syncStatus, 1500);
    document.addEventListener('visibilitychange', syncStatus);
    window.addEventListener('focus', syncStatus);

    return () => {
      clearInterval(timer);
      document.removeEventListener('visibilitychange', syncStatus);
      window.removeEventListener('focus', syncStatus);
      stopViewport();
      stopZoom();
      stopMenu();
      stopUpdate();
    };
  });

  onMount(() => {
    const onClick = (e: MouseEvent) => {
      const href = externalLinkHref(e, location.origin);
      if (!href) return;
      e.preventDefault();
      void openUrl(href);
    };
    document.addEventListener('click', onClick);
    return () => document.removeEventListener('click', onClick);
  });

  onMount(() => {
    if (!isTauri() || isAndroid) return;
    const onKey = (e: KeyboardEvent) => {
      const ctrlShiftI = e.ctrlKey && e.shiftKey && (e.key === 'I' || e.key === 'i');
      if (!ctrlShiftI && e.key !== 'F12') return;
      e.preventDefault();
      void import('@tauri-apps/api/core').then(({ invoke }) => invoke('open_devtools'));
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  });

  onMount(() => {
    if (isAndroid) return;
    const onKey = (e: KeyboardEvent) => {
      if (!isBackKey(e) || !ui.back()) return;
      e.preventDefault();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  });

  $effect(() => {
    const req = ui.shell.confirmReq;
    if (!req) return;
    return ui.pushLayer(() => req.resolve(false));
  });

  $effect(() => {
    if (!isAndroid) return;
    const nav = startBackNav({ depth: () => ui.depth(), back: () => ui.back() }, history, window, {
      depthKey: 'widfullDepth',
    });
    $effect(() => {
      void ui.depth();
      untrack(() => nav.sync());
    });
    return () => nav.stop();
  });

  const items = $derived<NavBarItem[]>([
    { id: 'home', label: 'Home', icon: House },
    { id: 'lockscreen', label: 'Lockscreen', icon: LayoutGrid },
    { id: 'shizuku', label: 'Shizuku', icon: Terminal },
    { id: 'settings', label: 'Settings', icon: Settings, alert: showUpdateBadge(updater.state) ? UPDATE_BADGE_LABEL : null },
  ]);
</script>

<div class="shell" class:shell-mobile={ui.isMobile}>
  <main class="shell-main">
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
    onselect={(id) => ui.selectTab(id as Tab)}
  />
</div>
<Toasts toasts={ui.shell.toasts} dismiss={(id) => ui.shell.dismiss(id)} />
<ConfirmDialog request={ui.shell.confirmReq} />
