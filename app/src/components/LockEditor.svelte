<script lang="ts">
  import Plus from '@lucide/svelte/icons/plus';
  import RotateCcw from '@lucide/svelte/icons/rotate-ccw';
  import Button from '@3pino/ui-kit-web/Button.svelte';
  import Section from '@3pino/ui-kit-web/Section.svelte';
  import SettingRow from '@3pino/ui-kit-web/SettingRow.svelte';
  import Slider from '@3pino/ui-kit-web/Slider.svelte';
  import Toggle from '@3pino/ui-kit-web/Toggle.svelte';
  import { native } from '../lib/native';
  import { store } from '../lib/store.svelte';
  import { createDefaultConfig, KIND_LABELS, type LockItem, type WidfullConfig } from '../lib/types';
  import { errorText, ui } from '../lib/ui.svelte';
  import ItemModal from './ItemModal.svelte';
  import Page from '@3pino/ui-kit-web/Page.svelte';

  let editing = $state<LockItem | null | undefined>(undefined);

  const lock = $derived(store.config.lockscreen);
  const cells = $derived.by(() => {
    const out: { col: number; row: number }[] = [];
    for (let r = 0; r < lock.rows; r++) {
      for (let c = 0; c < lock.columns; c++) {
        out.push({ col: c, row: r });
      }
    }
    return out;
  });

  async function updateConfig(change: (config: WidfullConfig) => WidfullConfig) {
    try {
      return await store.saveConfig(change);
    } catch (e) {
      ui.toast(errorText(e), 'error');
      return false;
    }
  }

  async function saveItem(item: LockItem) {
    const saved = await updateConfig((config) => {
      const current = config.lockscreen.items;
      const items = current.some((x) => x.id === item.id)
        ? current.map((x) => (x.id === item.id ? item : x))
        : [...current, item];
      return { ...config, lockscreen: { ...config.lockscreen, items } };
    });
    editing = undefined;
    if (saved) ui.toast('配置を保存しました');
  }

  async function deleteItem(item: LockItem) {
    if (item.kind === 'app_widget' && item.appWidgetId) {
      await native.removeAppWidget(item.appWidgetId).catch(() => {});
    }
    const saved = await updateConfig((config) => ({
      ...config,
      lockscreen: {
        ...config.lockscreen,
        items: config.lockscreen.items.filter((x) => x.id !== item.id),
      },
    }));
    editing = undefined;
    if (saved) ui.toast('アイテムを削除しました');
  }

  async function resetDefaults() {
    const ok = await ui.confirm({
      title: '既定のレイアウトに戻しますか？',
      body: '現在の配置とカスタマイズが初期状態に戻ります。',
      okLabel: '戻す',
      danger: true,
    });
    if (!ok) return;
    const saved = await updateConfig((config) => ({
      ...createDefaultConfig(),
      enabled: config.enabled,
    }));
    if (saved) ui.toast('既定のレイアウトに戻しました');
  }

  function addAtCell(col: number, row: number) {
    editing = {
      id: `draft-${Date.now().toString(36)}`,
      kind: 'app',
      label: KIND_LABELS.app,
      col,
      row,
      colSpan: 1,
      rowSpan: 1,
      unlockRequired: true,
    };
  }
</script>

<Page title="ロック画面" header={false}>
  <Section title="レイアウト">
    <div class="row">
      <p class="small muted grow">タップして編集、空いているマスをタップして追加</p>
      <Button icon={RotateCcw} onclick={resetDefaults}>初期化</Button>
      <Button variant="primary" icon={Plus} onclick={() => (editing = null)}>追加</Button>
    </div>

    <div class="lock-preview-wrap">
      <div
        class="lock-preview"
        style:grid-template-columns="repeat({lock.columns}, minmax(0, 1fr))"
        style:grid-template-rows="repeat({lock.rows}, minmax(0, 1fr))"
      >
        {#each cells as cell (`${cell.col}-${cell.row}`)}
          <button
            type="button"
            class="lock-cell-guide"
            style:grid-column={cell.col + 1}
            style:grid-row={cell.row + 1}
            aria-label="セル {cell.col},{cell.row} に追加"
            onclick={() => addAtCell(cell.col, cell.row)}
          ></button>
        {/each}

        {#each lock.items as item (item.id)}
          <button
            type="button"
            class="lock-tile"
            class:lock-tile-plain={item.kind === 'clock' || item.kind === 'fingerprint'}
            style:grid-column="{item.col + 1} / span {item.colSpan}"
            style:grid-row="{item.row + 1} / span {item.rowSpan}"
            onclick={() => (editing = item)}
          >
            {#if item.kind === 'clock'}
              <span class="lock-tile-clock">12:34</span>
              <span class="lock-tile-sub">12月11日 (金)</span>
            {:else if item.kind === 'notifications'}
              <strong>{item.label}</strong>
              <span class="lock-tile-sub">通知リスト（最大 {item.maxNotifications ?? 4} 件）</span>
            {:else if item.kind === 'dismiss'}
              <strong>{item.label}</strong>
              <span class="lock-tile-badge">通常表示</span>
            {:else}
              <strong>{item.label}</strong>
              <span class="lock-tile-badge">
                {#if item.kind === 'app_widget' && !item.appWidgetId}
                  未選択
                {:else}
                  {item.unlockRequired ? '要解除' : '解除なし'}
                {/if}
              </span>
            {/if}
          </button>
        {/each}

        {#if store.config.udfpsCutout.enabled}
          <div
            class="udfps-ring"
            style:left="{store.config.udfpsCutout.xPct}%"
            style:top="{store.config.udfpsCutout.yPct}%"
            style:width="{store.config.udfpsCutout.radiusDp * 1.4}px"
            style:height="{store.config.udfpsCutout.radiusDp * 1.4}px"
          ></div>
        {/if}
      </div>
    </div>
  </Section>

  <Section title="オーバーレイの動作">
    <SettingRow
      name="操作後にオーバーレイを閉じる"
      description="アプリ・カメラ・アクション・ウィジェットの操作後にロック画面オーバーレイを閉じます"
    >
      {#snippet control()}
        <Toggle
          label="操作後にオーバーレイを閉じる"
          checked={store.config.dismissOnAction}
          onchange={(dismissOnAction) =>
            void updateConfig((config) => ({ ...config, dismissOnAction }))}
        />
      {/snippet}
    </SettingRow>

    <SettingRow
      name="音量キーでオーバーレイを閉じる"
      description="ロック画面の表示中に音量ボタンを押すとオーバーレイを閉じます"
    >
      {#snippet control()}
        <Toggle
          label="音量キーでオーバーレイを閉じる"
          checked={store.config.dismissOnVolumeKey}
          onchange={(dismissOnVolumeKey) =>
            void updateConfig((config) => ({ ...config, dismissOnVolumeKey }))}
        />
      {/snippet}
    </SettingRow>

    <SettingRow
      name="電源の素早いオン/オフで非表示"
      description="画面点灯の直後に電源ボタンで消灯・再点灯したときはオーバーレイを隠します"
    >
      {#snippet control()}
        <Toggle
          label="電源の素早いオン/オフで非表示"
          checked={store.config.dismissOnPowerCycle}
          onchange={(dismissOnPowerCycle) =>
            void updateConfig((config) => ({ ...config, dismissOnPowerCycle }))}
        />
      {/snippet}
    </SettingRow>
  </Section>

  <Section title="表示とセンサー">
    <SettingRow name="背景の暗さ" description="100% で背後の純正ロック画面を完全に覆います">
      {#snippet control()}
        <Slider
          label="背景の暗さ"
          min={0}
          max={100}
          value={store.config.backgroundDim}
          format={(v) => `${v}%`}
          onchange={(backgroundDim) =>
            void updateConfig((config) => ({ ...config, backgroundDim }))}
        />
      {/snippet}
    </SettingRow>

    <SettingRow
      name="画面内指紋センサー (UDFPS) の透過"
      description="指紋アイコン領域をオーバーレイで覆わずタッチを通します"
    >
      {#snippet control()}
        <Toggle
          label="UDFPS の透過"
          checked={store.config.udfpsCutout.enabled}
          onchange={(enabled) =>
            void updateConfig((config) => ({
              ...config,
              udfpsCutout: { ...config.udfpsCutout, enabled },
            }))}
        />
      {/snippet}
    </SettingRow>

    {#if store.config.udfpsCutout.enabled}
      <SettingRow name="指紋センサーの縦位置">
        {#snippet control()}
          <Slider
            label="指紋センサーの縦位置"
            min={50}
            max={95}
            value={store.config.udfpsCutout.yPct}
            format={(v) => `${v}%`}
            onchange={(yPct) =>
              void updateConfig((config) => ({
                ...config,
                udfpsCutout: { ...config.udfpsCutout, yPct },
              }))}
          />
        {/snippet}
      </SettingRow>
    {/if}
  </Section>
</Page>

{#if editing !== undefined}
  <ItemModal
    initial={editing?.id.startsWith('draft-') ? null : editing}
    columns={lock.columns}
    rows={lock.rows}
    onclose={() => (editing = undefined)}
    onsave={(item) => void saveItem(item)}
    ondelete={(item) => void deleteItem(item)}
  />
{/if}
