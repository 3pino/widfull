<script lang="ts">
  import Play from '@lucide/svelte/icons/play';
  import RefreshCw from '@lucide/svelte/icons/refresh-cw';
  import Terminal from '@lucide/svelte/icons/terminal';
  import { shizuku } from '@3pino/app-kit-web/android';
  import Button from '@3pino/ui-kit-web/Button.svelte';
  import Section from '@3pino/ui-kit-web/Section.svelte';
  import TextInput from '@3pino/ui-kit-web/TextInput.svelte';
  import { native } from '../lib/native';
  import { store } from '../lib/store.svelte';
  import { SHIZUKU_TEXT } from '../lib/types';
  import { errorText, ui } from '../lib/ui.svelte';
  import Page from '@3pino/ui-kit-web/Page.svelte';

  let customCmd = $state('settings get system screen_brightness');
  let lastOutput = $state('');

  const stateLabel = $derived(SHIZUKU_TEXT[store.status?.shizukuState ?? 'unsupported']);

  async function requestShizuku() {
    try {
      await shizuku.request();
      await store.refreshStatus();
    } catch (e) {
      ui.toast(errorText(e), 'error');
    }
  }

  async function openShizuku() {
    try {
      if (!(await shizuku.openManager())) {
        ui.toast('Shizuku を開けませんでした', 'error');
      }
    } catch (e) {
      ui.toast(errorText(e), 'error');
    }
  }

  async function runCustom() {
    try {
      const res = await native.runAction('shizuku_cmd', customCmd);
      lastOutput = res.output || `exit=${res.exitCode}`;
      if (!res.ok) ui.toast(`終了コード ${res.exitCode}`, 'error');
    } catch (e) {
      ui.toast(errorText(e), 'error');
    }
  }
</script>

<Page title="Shizuku と特権操作" header={false}>
  <Section title="Shizuku の状態">
    <div class="setting-row {store.status?.shizukuState === 'ready' ? 'check-ok' : 'check-bad'}">
      <span class="setting-row-icon"><Terminal size={20} /></span>
      <div class="setting-row-info">
        <div class="setting-row-name">Shizuku <span class="pill pill-accent">必須</span></div>
        <div class="setting-row-description small muted">{stateLabel}</div>
      </div>
      <div class="setting-row-control row">
        <Button icon={RefreshCw} label="再確認" onclick={() => void store.refreshStatus()} />
        {#if store.status?.shizukuState === 'no_permission'}
          <Button variant="primary" onclick={requestShizuku}>許可を求める</Button>
        {:else if store.status?.shizukuState === 'ready'}
          <span class="pill pill-ok">接続済み</span>
        {:else if store.status?.shizukuInstalled}
          <Button onclick={openShizuku}>Shizuku を開く</Button>
        {/if}
      </div>
    </div>
  </Section>

  <Section title="コマンド実行テスト">
    <div class="card">
      <div class="row">
        <div class="grow">
          <TextInput bind:value={customCmd} placeholder="shell コマンド" />
        </div>
        <Button variant="primary" icon={Play} onclick={runCustom}>実行</Button>
      </div>
      {#if lastOutput}
        <pre class="small selectable">{lastOutput}</pre>
      {/if}
    </div>
  </Section>
</Page>
