<script lang="ts">
  import { onMount, untrack } from 'svelte';
  import Button from '@3pino/ui-kit-web/Button.svelte';
  import Loader from '@3pino/ui-kit-web/Loader.svelte';
  import Modal from '@3pino/ui-kit-web/Modal.svelte';
  import SegmentedButton from '@3pino/ui-kit-web/SegmentedButton.svelte';
  import TextInput from '@3pino/ui-kit-web/TextInput.svelte';
  import type { Area } from '../lib/grid';
  import { native } from '../lib/native';
  import { store } from '../lib/store.svelte';
  import {
    ACTION_CATALOG,
    ARTWORKS,
    createItemId,
    HOUR_CYCLES,
    KIND_LABELS,
    normalizeItem,
    SHIZUKU_TEXT,
    type ActionId,
    type AppShortcut,
    type Artwork,
    type HourCycle,
    type InstalledApp,
    type ShizukuState,
    type LockItem,
    type LockItemKind,
  } from '../lib/types';
  import { errorText, ui } from '../lib/ui.svelte';

  let {
    initial,
    area,
    columns,
    rows,
    onclose,
    onsave,
    ondelete,
  }: {
    initial: LockItem | null;
    /** The cells the item takes, which the preview changes. */
    area: Area;
    columns: number;
    rows: number;
    onclose: () => void;
    onsave: (item: LockItem) => void;
    ondelete?: (item: LockItem) => void;
  } = $props();

  const init = untrack(() => initial);
  const isNew = init === null;
  let kind = $state<LockItemKind>(init?.kind ?? 'app');
  let label = $state(init?.label ?? KIND_LABELS[init?.kind ?? 'app']);
  let packageName = $state(init?.packageName ?? '');
  let activityName = $state(init?.activityName ?? '');
  let actionId = $state<ActionId>(init?.actionId ?? 'flashlight');
  let shellCommand = $state(init?.shellCommand ?? '');
  let appWidgetId = $state<number | undefined>(init?.appWidgetId);
  let widgetProvider = $state(init?.widgetProvider ?? '');
  let shortcut = $state(
    init?.kind === 'shortcut' ? { packageName: init.packageName ?? '', id: init.shortcutId ?? '' } : null,
  );
  let hourCycle = $state<HourCycle | ''>(init?.hourCycle ?? '');
  let artwork = $state<Artwork>(init?.artwork ?? 'small');
  let appQuery = $state('');
  let loadingApps = $state(false);
  /** Null until they are read */
  let shortcuts = $state.raw<AppShortcut[] | null>(null);
  /** Why they cannot be read */
  let shortcutError = $state('');

  /** Whether one of the [names] has what is typed into the search field */
  function found(...names: string[]) {
    const q = appQuery.trim().toLowerCase();
    return names.some((name) => name.toLowerCase().includes(q));
  }
  const filteredApps = $derived(store.apps.filter((a) => found(a.label, a.packageName)));
  const filteredShortcuts = $derived(shortcuts?.filter((s) => found(s.label, s.appLabel, s.packageName)) ?? []);

  onMount(() => {
    if (kind === 'app') void ensureApps();
    if (kind === 'shortcut') void loadShortcuts();
  });

  // Read each time the dialog shows them: apps add and remove their shortcuts as they are used
  async function loadShortcuts() {
    shortcutError = '';
    try {
      shortcuts = await native.shortcuts();
    } catch (e) {
      const state = (e as { code?: string }).code as ShizukuState | undefined;
      shortcutError = (state && SHIZUKU_TEXT[state]) || errorText(e);
    }
  }

  async function ensureApps() {
    if (store.apps.length > 0) return;
    loadingApps = true;
    try {
      await store.loadApps();
    } catch (e) {
      ui.toast(errorText(e), 'error');
    } finally {
      loadingApps = false;
    }
  }

  function changeKind(next: LockItemKind) {
    kind = next;
    if (isNew) label = next === 'dismiss' ? '閉じる' : KIND_LABELS[next];
    if (next === 'app') void ensureApps();
    if (next === 'shortcut' && !shortcuts) void loadShortcuts();
  }

  function pickApp(app: InstalledApp) {
    packageName = app.packageName;
    activityName = app.activityName;
    label = app.label;
  }

  function pickShortcut(picked: AppShortcut) {
    shortcut = { packageName: picked.packageName, id: picked.id };
    label = picked.label;
  }

  function pickAction(id: ActionId) {
    actionId = id;
    const found = ACTION_CATALOG.find((a) => a.id === id);
    if (found) label = found.label;
  }

  async function bindWidget() {
    try {
      const res = await native.bindAppWidget();
      if (res.cancelled || !res.appWidgetId) return;
      appWidgetId = res.appWidgetId;
      widgetProvider = res.provider ?? `Widget #${res.appWidgetId}`;
      label = widgetProvider;
      ui.toast(`ウィジェット「${widgetProvider}」を紐付けました`);
    } catch (e) {
      ui.toast(errorText(e), 'error');
    }
  }

  function submit() {
    if (kind === 'app' && !packageName.trim()) {
      ui.toast('起動するアプリを選択してください', 'error');
      return;
    }
    if (kind === 'shortcut' && !shortcut?.id) {
      ui.toast('ショートカットを選択してください', 'error');
      return;
    }
    if (kind === 'app_widget' && !appWidgetId) {
      ui.toast('Android ウィジェットを選択してください', 'error');
      return;
    }
    const built = normalizeItem(
      {
        id: initial?.id ?? createItemId(kind),
        kind,
        label,
        col: area.col,
        row: area.row,
        colSpan: area.colSpan,
        rowSpan: area.rowSpan,
        packageName: kind === 'app' ? packageName.trim() : kind === 'shortcut' ? shortcut?.packageName : undefined,
        activityName: kind === 'app' ? activityName.trim() : undefined,
        shortcutId: kind === 'shortcut' ? shortcut?.id : undefined,
        hourCycle: kind === 'clock' ? hourCycle || undefined : undefined,
        artwork: kind === 'music' ? artwork : undefined,
        actionId: kind === 'action' ? actionId : undefined,
        shellCommand: kind === 'action' && actionId === 'shizuku_cmd' ? shellCommand : undefined,
        appWidgetId: kind === 'app_widget' ? appWidgetId : undefined,
        widgetProvider: kind === 'app_widget' ? widgetProvider : undefined,
      },
      columns,
      rows,
    );
    onsave(built);
  }
</script>

{#snippet pick(icon: string | undefined, name: string, note: string, selected: boolean, onpick: () => void)}
  <button type="button" class="app-pick-btn" class:selected onclick={onpick}>
    {#if icon}
      <img class="app-pick-icon" src="data:image/png;base64,{icon}" alt="" />
    {:else}
      <span class="app-pick-icon"></span>
    {/if}
    <span class="app-pick-name">
      <span>{name}</span>
      <span class="small muted">{note}</span>
    </span>
  </button>
{/snippet}

<Modal title={isNew ? 'アイテムを追加' : 'アイテムを編集'} {onclose} width={480}>
  <div class="field">
    <span class="small muted">種類</span>
    <div class="row row-wrap">
      {#each Object.entries(KIND_LABELS) as [k, text] (k)}
        <Button
          variant={kind === k ? 'primary' : 'default'}
          onclick={() => changeKind(k as LockItemKind)}
        >
          {text}
        </Button>
      {/each}
    </div>
  </div>

  <div class="field">
    <label class="small muted" for="item-label">表示名</label>
    <TextInput id="item-label" bind:value={label} placeholder="ラベル名" />
  </div>

  {#if kind === 'clock'}
    <div class="field">
      <span class="small muted">時刻の表示</span>
      <SegmentedButton label="時刻の表示" bind:value={hourCycle} options={HOUR_CYCLES} />
    </div>
  {:else if kind === 'music'}
    <div class="field">
      <span class="small muted">画像</span>
      <SegmentedButton label="画像" bind:value={artwork} options={ARTWORKS} />
    </div>
  {:else if kind === 'shortcut'}
    <div class="field">
      <label class="small muted" for="shortcut-search">ショートカット選択</label>
      <TextInput id="shortcut-search" bind:value={appQuery} placeholder="名前やアプリ名で検索" />
      <div class="scroll app-list">
        {#if shortcutError}
          <p class="small muted">{shortcutError}</p>
        {:else if !shortcuts}
          <Loader center label="ショートカットを読み込み中" />
        {:else if filteredShortcuts.length === 0}
          <p class="small muted">見つかりません</p>
        {:else}
          {#each filteredShortcuts as s (s.packageName + ':' + s.id)}
            {@render pick(
              s.icon,
              s.label,
              s.appLabel,
              shortcut?.packageName === s.packageName && shortcut.id === s.id,
              () => pickShortcut(s),
            )}
          {/each}
        {/if}
      </div>
    </div>
  {:else if kind === 'app'}
    <div class="field">
      <label class="small muted" for="app-search">アプリ選択</label>
      <TextInput id="app-search" bind:value={appQuery} placeholder="アプリ名やパッケージ名で検索" />
      <div class="scroll app-list">
        {#if loadingApps}
          <Loader center label="アプリ一覧を読み込み中" />
        {:else if filteredApps.length === 0}
          <p class="small muted">見つかりません</p>
        {:else}
          {#each filteredApps as app (app.packageName + ':' + app.activityName)}
            {@render pick(app.icon, app.label, app.packageName, packageName === app.packageName, () => pickApp(app))}
          {/each}
        {/if}
      </div>
    </div>
  {:else if kind === 'action'}
    <div class="field">
      <span class="small muted">アクション</span>
      <div class="row row-wrap">
        {#each ACTION_CATALOG as opt (opt.id)}
          <Button
            variant={actionId === opt.id ? 'primary' : 'default'}
            onclick={() => pickAction(opt.id)}
          >
            {opt.label}
          </Button>
        {/each}
      </div>
    </div>
    {#if actionId === 'shizuku_cmd'}
      <div class="field">
        <label class="small muted" for="shizuku-cmd">shell コマンド</label>
        <TextInput id="shizuku-cmd" bind:value={shellCommand} placeholder="例: cmd statusbar expand-notifications" />
      </div>
    {/if}
  {:else if kind === 'app_widget'}
    <div class="field">
      <span class="small muted">Android ウィジェット</span>
      <div class="row row-wrap">
        <Button variant="primary" onclick={bindWidget}>ウィジェットを選択</Button>
        <span class="small muted">{appWidgetId ? widgetProvider || `ID: ${appWidgetId}` : '未選択'}</span>
      </div>
    </div>
  {/if}

  <div class="row">
    {#if !isNew && ondelete && initial}
      <Button variant="danger" onclick={() => ondelete(initial)}>削除</Button>
    {/if}
    <span class="grow"></span>
    <Button onclick={onclose}>キャンセル</Button>
    <Button variant="primary" onclick={submit}>保存</Button>
  </div>
</Modal>
