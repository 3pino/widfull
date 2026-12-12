<script lang="ts">
  import type { Snippet } from 'svelte';
  import ChevronLeft from '@lucide/svelte/icons/chevron-left';
  import IconButton from '@3pino/ui-kit-web/IconButton.svelte';
  import PanelBar from '@3pino/ui-kit-web/PanelBar.svelte';

  let {
    title,
    onback,
    actions: pageActions,
    header = true,
    children,
  }: {
    title: string;
    onback?: () => void;
    actions?: Snippet;
    header?: boolean;
    children: Snippet;
  } = $props();
</script>

<section class="page" aria-label={title}>
  {#if header}
    <PanelBar>
      {#if onback}<IconButton label="戻る" icon={ChevronLeft} onclick={onback} />{/if}
      <h1 class="page-title">{title}</h1>
      {#snippet actions()}{@render pageActions?.()}{/snippet}
    </PanelBar>
  {/if}
  <div class="scroll page-body" class:page-headless={!header}>
    <div class="page-inner">{@render children()}</div>
  </div>
</section>
