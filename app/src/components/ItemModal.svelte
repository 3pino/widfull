<script lang="ts">
  import { onMount, untrack } from 'svelte';
  import Button from '@3pino/ui-kit-web/Button.svelte';
  import Modal from '@3pino/ui-kit-web/Modal.svelte';
  import TextInput from '@3pino/ui-kit-web/TextInput.svelte';
  import Toggle from '@3pino/ui-kit-web/Toggle.svelte';
  import { native } from '../lib/native';
  import { store } from '../lib/store.svelte';
  import {
    ACTION_CATALOG,
    createItemId,
    defaultUnlockRequired,
    KIND_LABELS,
    normalizeItem,
    type ActionId,
    type InstalledApp,
    type LockItem,
    type LockItemKind,
  } from '../lib/types';
  import { ui } from '../lib/ui.svelte';

  let {
    initial,
    columns,
    rows,
    onclose,
    onsave,
    ondelete,
  }: {
    initial: LockItem | null;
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
  let col = $state(String(init?.col ?? 0));
  let row = $state(String(init?.row ?? 0));
  let colSpan = $state(String(init?.colSpan ?? 1));
  let rowSpan = $state(String(init?.rowSpan ?? 1));
  let unlockRequired = $state(init?.unlockRequired ?? defaultUnlockRequired(init?.kind ?? 'app'));
  let packageName = $state(init?.packageName ?? '');
  let activityName = $state(init?.activityName ?? '');
  let actionId = $state<ActionId>(init?.actionId ?? 'flashlight');
  let shellCommand = $state(init?.shellCommand ?? '');
  let appWidgetId = $state<number | undefined>(init?.appWidgetId);
  let widgetProvider = $state(init?.widgetProvider ?? '');
  let transparent = $state(init?.transparent ?? false);
  let appQuery = $state('');
  let loadingApps = $state(false);

  const filteredApps = $derived.by(() => {
    const q = appQuery.trim().toLowerCase();
    const list = store.apps;
    if (!q) return list.slice(0, 40);
    return list
      .filter((a) => a.label.toLowerCase().includes(q) || a.packageName.toLowerCase().includes(q))
      .slice(0, 40);
  });

  onMount(() => {
    if (kind === 'app') void ensureApps();
  });

  async function ensureApps() {
    if (store.apps.length > 0) return;
    loadingApps = true;
    try {
      await store.loadApps();
    } catch (e) {
      ui.toast(String(e), 'error');
    } finally {
      loadingApps = false;
    }
  }

  function changeKind(next: LockItemKind) {
    kind = next;
    unlockRequired = defaultUnlockRequired(next);
    if (isNew) label = KIND_LABELS[next];
    if (next === 'app') void ensureApps();
  }

  function pickApp(app: InstalledApp) {
    packageName = app.packageName;
    activityName = app.activityName;
    label = app.label;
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
      ui.toast(String(e), 'error');
    }
  }

  function submit() {
    if (kind === 'app' && !packageName.trim()) {
      ui.toast('起動するアプリを選んでください', 'error');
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
        col: Number(col),
        row: Number(row),
        colSpan: Number(colSpan),
        rowSpan: Number(rowSpan),
        unlockRequired,
        packageName: kind === 'app' ? packageName.trim() : undefined,
        activityName: kind === 'app' ? activityName.trim() : undefined,
        actionId: kind === 'action' ? actionId : undefined,
        shellCommand: kind === 'action' && actionId === 'shizuku_cmd' ? shellCommand : undefined,
        appWidgetId: kind === 'app_widget' ? appWidgetId : undefined,
        widgetProvider: kind === 'app_widget' ? widgetProvider : undefined,
        transparent,
      },
      columns,
      rows,
    );
    onsave(built);
  }
</script>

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

  {#if kind === 'app'}
    <div class="field">
      <label class="small muted" for="app-search">アプリ選択（タップで解除後に起動）</label>
      <TextInput id="app-search" bind:value={appQuery} placeholder="アプリ名やパッケージ名で検索" />
      <div class="scroll app-list">
        {#if loadingApps}
          <p class="small muted">アプリ一覧を読み込み中…</p>
        {:else if filteredApps.length === 0}
          <p class="small muted">見つかりません</p>
        {:else}
          {#each filteredApps as app (app.packageName + ':' + app.activityName)}
            <button
              type="button"
              class="app-pick-btn"
              class:selected={packageName === app.packageName}
              onclick={() => pickApp(app)}
            >
              <span>{app.label}</span>
              <span class="small muted">{app.packageName}</span>
            </button>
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
        <span class="small muted">{widgetProvider || (appWidgetId ? `ID: ${appWidgetId}` : '未選択')}</span>
      </div>
    </div>
  {/if}

  <div class="grid-2">
    <div class="field">
      <label class="small muted" for="item-col">列 (0..{columns - 1})</label>
      <TextInput id="item-col" bind:value={col} inputmode="numeric" />
    </div>
    <div class="field">
      <label class="small muted" for="item-row">行 (0..{rows - 1})</label>
      <TextInput id="item-row" bind:value={row} inputmode="numeric" />
    </div>
    <div class="field">
      <label class="small muted" for="item-cspan">横幅 (1..{columns})</label>
      <TextInput id="item-cspan" bind:value={colSpan} inputmode="numeric" />
    </div>
    <div class="field">
      <label class="small muted" for="item-rspan">縦幅 (1..{rows})</label>
      <TextInput id="item-rspan" bind:value={rowSpan} inputmode="numeric" />
    </div>
  </div>

  <div class="row">
    <span class="grow small">タップ時にロック解除（指紋・PIN）を要求する</span>
    <Toggle label="ロック解除を要求" bind:checked={unlockRequired} />
  </div>

  <div class="row">
    <span class="grow small">背景カードを透明にする</span>
    <Toggle label="背景を透明にする" bind:checked={transparent} />
  </div>

  <div class="row row-wrap">
    {#if !isNew && ondelete && initial}
      <Button variant="danger" onclick={() => ondelete(initial)}>削除</Button>
    {/if}
    <div class="grow"></div>
    <Button onclick={onclose}>キャンセル</Button>
    <Button variant="primary" onclick={submit}>保存</Button>
  </div>
</Modal>
