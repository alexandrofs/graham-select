---
name: Kerno Terminal
description: 'Identidade visual do Kerno (rebrand 2026-12): terminal de investimentos sóbrio, premium, técnico e analítico. Dark-first com contraparte light Alabaster completa. Substitui integralmente a identidade de ux-graham-select-2026-11-21.'
status: final
created: 2026-12-06
updated: 2026-12-06
sources:
  - docs/bmad/planning-artifacts/ux-designs/ux-Kerno-2026-12-06/.memlog.md
  - docs/bmad/planning-artifacts/prds/prd-Kerno-2026-12-05/prd.md
  - docs/bmad/planning-artifacts/briefs/brief-Kerno-2026-12-05/brief.md
  - 'Google Stitch: projects/10823358799523833524 · design system assets/464158912514532639'
supersedes: docs/bmad/planning-artifacts/ux-designs/ux-graham-select-2026-11-21/DESIGN.md
colors:
  # Convenção: chave sem sufixo = dark (modo primário); sufixo -light = Alabaster.
  # Em components, todo colors.X resolve para colors.X-light no tema claro,
  # exceto onde o componente declara uma chave *-light própria (ex.: texto de pill → *-text-light).
  # ---- Dark (oficial: B5 "Início dark AA") ----
  canvas: '#0B0E11'
  surface: '#12171D'
  hairline: '#1E2630'
  control-border: '#5A6878'
  text: '#EDF2F7'
  text-muted: '#7C8B9E'
  badge-text: '#8796A9'
  accent: '#00D4AA'
  on-accent: '#0B0E11'
  info: '#38BDF8'
  negative: '#FF6B6B'
  warning: '#F59E0B'
  focus-ring: '#EDF2F7'
  data-acoes-br: '#00D4AA'
  data-renda-fixa: '#3B82F6'
  data-fiis: '#F59E0B'
  data-internacional: '#C4B5FD'
  data-cripto: '#94A3B8'
  data-neutral: '#5A6878'
  series-benchmark-1: '#38BDF8'
  series-benchmark-2: '#7C8B9E'
  # ---- Light (oficial: B7 "Alabaster") ----
  canvas-light: '#EDF2F6'
  surface-light: '#FAFBFD'
  hairline-light: '#CFD8E3'
  control-border-light: '#64748B'
  text-light: '#111827'
  text-muted-light: '#374151'
  badge-text-light: '#374151'
  accent-light: '#047857'
  on-accent-light: '#FFFFFF'
  info-light: '#0369A1'
  negative-light: '#BE123C'
  warning-light: '#B45309'
  focus-ring-light: '#111827'
  accent-text-light: '#046D4F'
  amber-text-light: '#9B4708'
  slate-text-light: '#546175'
  info-text-light: '#035A8A'
  data-acoes-br-light: '#047857'
  data-renda-fixa-light: '#1D4ED8'
  data-fiis-light: '#B45309'
  data-internacional-light: '#8B5CF6'
  data-cripto-light: '#64748B'
  data-neutral-light: '#7D8BA0'
  series-benchmark-1-light: '#0369A1'
  series-benchmark-2-light: '#374151'
opacity:
  # Extensão do spec: opacidades de tingimento usadas por pills e itens ativos.
  tint-dark: '0.15'
  tint-light: '0.10'
  tint-border: '0.30'
  chart-area: '0.10'
typography:
  # Space Grotesk = voz da UI. JetBrains Mono = todo dado (algarismos tabulares, ver prose).
  # Tamanhos são [ASSUMPTION] lidos dos mocks; todos escalam com a fonte do sistema.
  wordmark:
    fontFamily: Space Grotesk
    fontSize: 22px
    fontWeight: '600'
    letterSpacing: -0.01em
  display-landing:
    fontFamily: Space Grotesk
    fontSize: 44px
    fontWeight: '600'
    lineHeight: '1.15'
    letterSpacing: -0.02em
  headline:
    fontFamily: Space Grotesk
    fontSize: 24px
    fontWeight: '600'
    lineHeight: '1.2'
    letterSpacing: -0.01em
  title:
    fontFamily: Space Grotesk
    fontSize: 18px
    fontWeight: '500'
    lineHeight: '1.3'
  body:
    fontFamily: Space Grotesk
    fontSize: 15px
    fontWeight: '400'
    lineHeight: '1.5'
  body-sm:
    fontFamily: Space Grotesk
    fontSize: 13px
    fontWeight: '400'
    lineHeight: '1.45'
  display-number:
    fontFamily: JetBrains Mono
    fontSize: 32px
    fontWeight: '500'
    lineHeight: '1.1'
    letterSpacing: -0.02em
  number:
    fontFamily: JetBrains Mono
    fontSize: 15px
    fontWeight: '500'
    lineHeight: '1.4'
  number-sm:
    fontFamily: JetBrains Mono
    fontSize: 13px
    fontWeight: '400'
    lineHeight: '1.4'
  micro-label:
    fontFamily: JetBrains Mono
    fontSize: 11px
    fontWeight: '500'
    lineHeight: '1.3'
    letterSpacing: 0.14em
  nav-label:
    fontFamily: Space Grotesk
    fontSize: 12px
    fontWeight: '500'
    lineHeight: '1.2'
  control-label:
    fontFamily: JetBrains Mono
    fontSize: 13px
    fontWeight: '500'
    lineHeight: '1.2'
    letterSpacing: 0.02em
rounded:
  sm: 4px
  md: 6px
  full: 9999px
spacing:
  '1': 4px
  '2': 8px
  '3': 12px
  '4': 16px
  '5': 24px
  '6': 32px
  '7': 48px
  margin-mobile: 16px
  card-padding: 20px        # [ASSUMPTION]
  gutter-desktop: 20px      # [ASSUMPTION]
  sidebar-width: 240px      # [ASSUMPTION]
  touch-target: 44px
  target-gap: 8px
  focus-width: 2px
  focus-offset: 2px
components:
  card:
    background: '{colors.surface}'
    border: '1px solid {colors.hairline}'
    radius: '{rounded.md}'
    padding: '{spacing.card-padding}'
  hero-patrimonio:
    base: '{components.card}'
    label: '{typography.micro-label}'
    value: '{typography.display-number}'
    chart: '{components.line-chart}'
  kpi-tile:
    base: '{components.card}'
    label: '{typography.body-sm}'
    value: '{typography.display-number}'
  button-primary:
    background: '{colors.accent}'
    foreground: '{colors.on-accent}'
    radius: '{rounded.md}'
    typography: '{typography.control-label}'
    minHeight: '{spacing.touch-target}'
  button-secondary:
    background: transparent
    foreground: '{colors.text}'
    border: '1px solid {colors.control-border}'
    radius: '{rounded.md}'
    minHeight: '{spacing.touch-target}'
  button-destructive:
    background: transparent
    foreground: '{colors.negative}'
    border: '1px solid {colors.negative}'
    radius: '{rounded.md}'
    minHeight: '{spacing.touch-target}'
  fab-lancamento:
    background: '{colors.accent}'
    foreground: '{colors.on-accent}'
    radius: '{rounded.md}'
    minHeight: '{spacing.touch-target}'
  focus-indicator:
    ring: '{spacing.focus-width} solid {colors.focus-ring}'
    offset: '{spacing.focus-offset} na cor do fundo'
  text-input:
    background: '{colors.surface}'
    border: '1px solid {colors.control-border}'
    focus: '{components.focus-indicator}'
    error-border: '{colors.negative}'
    radius: '{rounded.md}'
    minHeight: '{spacing.touch-target}'
  checkbox:
    border: '2px solid {colors.control-border}'
    checked-fill: '{colors.accent}'
    checked-mark: '{colors.on-accent}'
    radius: '{rounded.sm}'
    hitArea: '{spacing.touch-target}'
  toggle:
    track-off: '{colors.control-border}'
    track-on: '{colors.accent}'
    thumb: '{colors.text}'
    hitArea: '{spacing.touch-target}'
  pill-tinted:
    fill-dark: '{opacity.tint-dark}'
    fill-light: '{opacity.tint-light}'
    border: '{opacity.tint-border}'
    radius: '{rounded.sm}'
    typography: '{typography.micro-label}'
  type-pill:
    base: '{components.pill-tinted}'
    compra: '{colors.accent}'
    compra-text-light: '{colors.accent-text-light}'
    venda: '{colors.negative}'
    venda-text-light: '{colors.negative-light}'
    provento: '{colors.info}'
    provento-text-light: '{colors.info-text-light}'
    evento: '{colors.warning}'
    evento-text-light: '{colors.amber-text-light}'
  origin-badge:
    background: transparent
    border: '1px solid {colors.hairline}'
    foreground: '{colors.badge-text}'
    radius: '{rounded.sm}'
    typography: '{typography.number-sm}'
  lock-badge:
    base: '{components.pill-tinted}'
    tone: '{colors.warning}'
    text-light: '{colors.amber-text-light}'
    icon: cadeado
  readonly-badge:
    base: '{components.origin-badge}'
    icon: olho
  ai-generated-badge:
    base: '{components.pill-tinted}'
    tone: '{colors.info}'
    text-light: '{colors.info-text-light}'
  nav-item-active:
    fill-dark: '{opacity.tint-dark}'
    fill-light: '{opacity.tint-light}'
    tone: '{colors.accent}'
    text-light: '{colors.accent-text-light}'
    indicator: '3px {colors.accent}'
    fontWeight: '600'
    radius: '{rounded.md}'
  bottom-nav:
    background: '{colors.canvas}'
    borderTop: '1px solid {colors.hairline}'
    items: 5
    label: '{typography.nav-label}'
    active: '{components.nav-item-active}'
    minHeight: '{spacing.touch-target}'
  sidebar-nav:
    background: '{colors.canvas}'
    borderRight: '1px solid {colors.hairline}'
    width: '{spacing.sidebar-width}'
    label: '{typography.nav-label}'
    active: '{components.nav-item-active}'
  global-selector:
    background: '{colors.surface}'
    border: '1px solid {colors.control-border}'
    radius: '{rounded.md}'
    typography: '{typography.body-sm}'
    minHeight: '{spacing.touch-target}'
  filter-chip:
    background: transparent
    border: '1px solid {colors.control-border}'
    active-border: '1px solid {colors.accent}'
    radius: '{rounded.sm}'
    typography: '{typography.control-label}'
    minHeight: '{spacing.touch-target}'
  segmented-control:
    border: '1px solid {colors.control-border}'
    radius: '{rounded.md}'
    active: '{components.nav-item-active}'
    minHeight: '{spacing.touch-target}'
  ledger-row:
    divider: '1px solid {colors.hairline}'
    ticker: '{components.ticker}'
    amount: '{typography.number}'
    meta: '{typography.number-sm}'
  data-table:
    header: '{typography.micro-label}'
    cell-number: '{typography.number}'
    divider: '1px solid {colors.hairline}'
    rowMinHeight: '{spacing.touch-target}'
  ticker:
    foreground: '{colors.info}'
    foreground-light: '{colors.info-light}'
    typography: '{typography.number}'
  line-chart:
    stroke: '2px {colors.accent}'
    area: '{colors.accent} a {opacity.chart-area} → 0'
    grid: '1px dashed {colors.hairline}'
    endDot: '{rounded.full} {colors.accent}'
    benchmark-1: '2px pontilhado {colors.series-benchmark-1}'
    benchmark-2: '2px tracejado longo {colors.series-benchmark-2}'
  bar-chart:
    bar: '{colors.data-neutral}'
    highlight: '{colors.accent}'
    radius: '{rounded.sm}'
  allocation-bar:
    height: 8px
    radius: '{rounded.sm}'
    gap: 2px
    segment-1: '{colors.data-acoes-br}'
    segment-2: '{colors.data-renda-fixa}'
    segment-3: '{colors.data-fiis}'
    segment-4: '{colors.data-internacional}'
    segment-5: '{colors.data-cripto}'
  allocation-meta-row:
    track: '{colors.hairline}'
    target-marker: '2px {colors.text}'
    radius: '{rounded.sm}'
  ai-insight-card:
    base: '{components.card}'
    icon: '{colors.info}'
    badge: '{components.ai-generated-badge}'
    footnote: '{components.regulatory-footnote}'
  sync-status:
    dot-ok: '{colors.accent}'
    dot-warn: '{colors.warning}'
    dot-error: '{colors.negative}'
    typography: '{typography.micro-label}'
  banner:
    background: '{colors.surface}'
    border: '1px solid {colors.hairline}'
    accent-edge: '3px {colors.info} (informativo) · {colors.warning} (atenção) · {colors.negative} (erro)'
    typography: '{typography.body-sm}'
    radius: '{rounded.md}'
  regulatory-banner:
    background: '{colors.surface}'
    border: '1px solid {colors.hairline}'
    foreground: '{colors.text-muted}'
    typography: '{typography.body-sm}'
  status-strip:
    background: '{colors.surface}'
    borderBottom: '1px solid {colors.hairline}'
    typography: '{typography.body-sm}'
  skeleton:
    fill: '{colors.hairline}'
    radius: '{rounded.sm}'
  dialog:
    background: '{colors.surface}'
    border: '1px solid {colors.hairline}'
    radius: '{rounded.md}'
    shadow: '0 8px 24px rgba(0,0,0,.6)'
    shadow-light: '0 8px 24px rgba(17,24,39,.12)'
  bottom-sheet:
    background: '{colors.surface}'
    borderTop: '1px solid {colors.hairline}'
    radius: '{rounded.md} (topo)'
    shadow: '{components.dialog.shadow}'
  dropdown-menu:
    background: '{colors.surface}'
    border: '1px solid {colors.hairline}'
    radius: '{rounded.md}'
    shadow: '0 8px 24px rgba(0,0,0,.6)'
    shadow-light: '0 8px 24px rgba(17,24,39,.12)'
  selection-action-bar:
    background: '{colors.surface}'
    borderTop: '1px solid {colors.control-border}'
    minHeight: '{spacing.touch-target}'
  file-dropzone:
    border: '1px dashed {colors.control-border}'
    radius: '{rounded.md}'
    minHeight: 160px
  step-progress:
    track: '{colors.hairline}'
    fill: '{colors.accent}'
    label: '{typography.number-sm}'
  privacy-toggle:
    icon: 'olho / olho riscado'
    foreground: '{colors.text-muted}'
    active: '{colors.accent}'
    hitArea: '{spacing.touch-target}'
  masked-value:
    text: 'R$ ••••'
    foreground: '{colors.text-muted}'
    typography: 'mesma do valor que substitui'
  info-tip:
    icon: '{colors.text-muted}'
    hitArea: '{spacing.touch-target}'
  regulatory-footnote:
    foreground: '{colors.text-muted}'
    typography: '{typography.body-sm}'
---

# Kerno Terminal — Design Spine (`DESIGN.md`)

> Identidade visual do Kerno a partir de 2026-12. **Substitui integralmente** a identidade de `ux-graham-select-2026-11-21` (cores, fontes, escala 2.0x, tagline e tratamento visual CVM não são herdados). Pareado com `EXPERIENCE.md`, que referencia estes tokens por `{grupo.token}`. Os mocks em `mockups/` ilustram a direção; **em caso de conflito, os spines prevalecem**.

## Brand & Style

**Kerno Terminal** é sóbrio e premium, técnico e analítico. O produto é um terminal de patrimônio para o investidor de longo prazo que migra do Kinvo e quer números que batem — então a estética fala de precisão, não de entusiasmo: canvas obsidiana, um único acento ciano-esmeralda, hairlines de 1px, números em monoespaçada tabular alinhados como num livro-razão.

A divisão tipográfica é a assinatura: **Space Grotesk** carrega a voz (títulos, frases, wordmark); **JetBrains Mono** carrega o dado (todo valor, %, ticker, data, micro-label em caixa alta espaçada, rótulo de botão e chip). Se é número ou identificador, é mono. Exceção registrada no memlog: os rótulos da navegação (bottom-nav e sidebar) usam Space Grotesk, para que "Lançamentos" caiba em 360px.

Dark-first. A contraparte light **Alabaster** é completa e cobre todas as superfícies; o tema segue o sistema operacional e cai em dark quando indefinido. "Kerno Terminal" é o nome do design system; a marca pública é **Kerno**.

Mocks oficiais (Google Stitch, design system `assets/464158912514532639`):

| Superfície | Dark | Light |
|---|---|---|
| Início mobile | [`mockups/inicio-mobile-dark.png`](mockups/inicio-mobile-dark.png) (Stitch `dda4de15…`) | [`mockups/inicio-mobile-light.png`](mockups/inicio-mobile-light.png) (`f7eeee80…`) |
| Carteira · Lançamentos mobile | [`mockups/carteira-lancamentos-mobile-dark.png`](mockups/carteira-lancamentos-mobile-dark.png) (`9620d30e…`) | [`mockups/carteira-lancamentos-mobile-light.png`](mockups/carteira-lancamentos-mobile-light.png) (`58485208…`) |
| Dashboard web desktop | [`mockups/dashboard-web-dark.png`](mockups/dashboard-web-dark.png) (`71857176…`) | [`mockups/dashboard-web-light.png`](mockups/dashboard-web-light.png) (`0e95cb2d…`) |
| Landing pública | [`mockups/landing-dark.png`](mockups/landing-dark.png) (`3558e6f0…`) | [`mockups/landing-light.png`](mockups/landing-light.png) (`a7ed6b52…`) |
| Importar · Prévia mobile | [`mockups/importar-previa-mobile-dark.png`](mockups/importar-previa-mobile-dark.png) (`8420e03f…`) | [`mockups/importar-previa-mobile-light.png`](mockups/importar-previa-mobile-light.png) (`30f9f0aa…`) |

**Divergências conhecidas dos mocks — valem os spines:**
- Paleta de dados antiga nos mocks dark de Carteira, Dashboard e Landing; RF e Internacional dos mocks não têm a separação por luminância deste arquivo.
- Colunas cortadas na tabela do Dashboard (dark e light); "+ + Lançamento" duplicado no FAB; metadado do ITUB4 quebrado em 3 linhas no mock light da carteira; "Editado por você" num lançamento Manual (lançamento manual não recebe trava).
- Importar · Prévia ([`mockups/importar-previa-mobile-dark.png`](mockups/importar-previa-mobile-dark.png) · [`-light`](mockups/importar-previa-mobile-light.png)): avisos com fill âmbar (vale o `banner` com borda lateral), período quebrado em duas linhas (vale `nowrap`), CPF com máscara `•***.421` (vale a máscara do spine), pills de macroclasse com cores fora da paleta de dados.
- Chip de titular ausente no Início mobile (decidido no memlog: chips de carteira + titular lado a lado).
- **Copy regulatório dos mocks não vale:** card de IA no imperativo ("Considere direcionar…", "direcione os próximos aportes…", "sem giro tributário"), "Alpha", "Oportunidades Graham / preço justo", "LIVE · B3", "B3 / CVM Sync · ONLINE", "74% … o Kerno lança todos", "© 2025", "Kerno Terminal v2.4". Ver `EXPERIENCE.md` → Voice and Tone.

## Colors

Chave sem sufixo = dark; sufixo `-light` = Alabaster. Toda cor tem par. Em `components`, uma referência `colors.X` resolve para `colors.X-light` no tema claro, salvo quando o componente declara chave `*-light` própria.

| Papel | Dark | Light | Uso | Não usar para |
|---|---|---|---|---|
| Canvas | `{colors.canvas}` #0B0E11 | `{colors.canvas-light}` #EDF2F6 | Fundo de tela, bottom-nav, sidebar | Cards |
| Surface | `{colors.surface}` #12171D | `{colors.surface-light}` #FAFBFD | Cards, menus, inputs, sheets | — |
| Hairline | `{colors.hairline}` #1E2630 | `{colors.hairline-light}` #CFD8E3 | Bordas de card, divisores, gridlines (decorativa) | Única fronteira de controle |
| Borda de controle | `{colors.control-border}` #5A6878 | `{colors.control-border-light}` #64748B | Input, checkbox, botão secundário, chip, seletor, segmented | Cards e divisores |
| Texto | `{colors.text}` #EDF2F7 | `{colors.text-light}` #111827 | Valores, títulos | — |
| Texto secundário | `{colors.text-muted}` #7C8B9E | `{colors.text-muted-light}` #374151 | Labels, metadados, rodapé | Valor principal |
| Texto de badge | `{colors.badge-text}` #8796A9 | `{colors.badge-text-light}` #374151 | Origin badge e selo somente leitura | — |
| Accent | `{colors.accent}` #00D4AA | `{colors.accent-light}` #047857 | Ação primária, positivo (+), seleção ativa, linha do gráfico | Decoração; áreas grandes |
| On-accent | `{colors.on-accent}` #0B0E11 | `{colors.on-accent-light}` #FFFFFF | Texto sobre accent sólido | — |
| Info | `{colors.info}` #38BDF8 | `{colors.info-light}` #0369A1 | Ticker, tipo "Provento", Kerno IA, links | Positivo/negativo |
| Negativo | `{colors.negative}` #FF6B6B | `{colors.negative-light}` #BE123C | Perda, Venda, erro, exclusão | Avisos neutros, pendências |
| Atenção | `{colors.warning}` #F59E0B | `{colors.warning-light}` #B45309 (texto: `amber-text-light`) | "Editado por você", evento corporativo, sync atrasado | Erro |
| Anel de foco | `{colors.focus-ring}` #EDF2F7 | `{colors.focus-ring-light}` #111827 | Indicador de foco | — |
| Texto de pill (light) | — | `{colors.accent-text-light}` #046D4F · `{colors.amber-text-light}` #9B4708 · `{colors.slate-text-light}` #546175 · `{colors.info-text-light}` #035A8A | Texto de pill/badge/nav ativa e texto pequeno nessas cores | Marcas de gráfico |

**Positivo é o accent.** Não existe um "verde de ganho" separado. Variação negativa usa `{colors.negative}`. Sinal (`+`/`−`) sempre acompanha a cor, e o leitor de tela recebe "mais"/"menos" pelo formatador semântico (ver `EXPERIENCE.md` → Accessibility Floor).

**Paleta de dados (macroclasses)** — matizes distintos e, entre Renda Fixa e Internacional, também luminâncias distintas (para protanopia/deuteranopia). Internacional segue violeta.

| Macroclasse | Dark | Light |
|---|---|---|
| Ações BR | `{colors.data-acoes-br}` #00D4AA | `{colors.data-acoes-br-light}` #047857 |
| Renda Fixa | `{colors.data-renda-fixa}` #3B82F6 | `{colors.data-renda-fixa-light}` #1D4ED8 |
| FIIs | `{colors.data-fiis}` #F59E0B | `{colors.data-fiis-light}` #B45309 |
| Internacional | `{colors.data-internacional}` #C4B5FD | `{colors.data-internacional-light}` #8B5CF6 |
| Cripto | `{colors.data-cripto}` #94A3B8 | `{colors.data-cripto-light}` #64748B |

Ordem fixa em barras, legendas e tabelas: Ações BR · Renda Fixa · FIIs · Internacional · Cripto. Cores de dados são marcas de gráfico, não cor de texto. Séries de comparação usam `{colors.series-benchmark-1}` (CDI) e `{colors.series-benchmark-2}` (Ibovespa), nunca cores de macroclasse.

### Contraste (WCAG 2.2 AA) — razões calculadas por script

| Par | Dark (canvas / surface) | Light (canvas / surface) |
|---|---|---|
| Texto | 17,2 / 16,0 ✓ | 15,7 / 17,1 ✓ |
| Texto secundário (inclui rodapé regulatório) | 5,6 / 5,2 ✓ | 9,2 / 10,0 ✓ |
| Origin badge (texto sobre surface; fill transparente) | `badge-text` 6,4 / 6,0 ✓ (5,1 mesmo sobre hairline) | 7,2 sobre hairline-light ✓ |
| Accent como texto | 10,1 / 9,4 ✓ | 4,9 / 5,3 ✓ |
| On-accent sobre accent | 10,1 ✓ | 5,5 ✓ |
| Info / ticker | 9,0 / 8,4 ✓ | 5,3 / 5,7 ✓ |
| Negativo | 7,0 / 6,5 ✓ | 5,6 / 6,1 ✓ |
| Texto em pill (fill 15% dark / 10% light, pior caso) | accent 7,1 · âmbar 6,9 · info 6,4 · coral 5,6 ✓ | `accent-text-light` 4,9 · `amber-text-light` 4,9 · `slate-text-light` 5,0 · `info-text-light` 5,7 · `negative-light` 4,7 ✓ |
| Variantes -text-light (canvas / surface) | — | accent 5,6 / 6,0 · âmbar 5,7 / 6,1 · slate 5,6 / 6,0 · info 6,6 / 7,2 ✓ |
| Lock badge "Editado por você" | 6,9 ✓ | 4,9 / 5,4 ✓ |
| Borda de controle (≥3:1) | 3,4 / 3,2 ✓ | 4,2 / 4,6 ✓ |
| Indicador de item ativo (accent, ≥3:1) | 10,1 / 9,4 ✓ | 4,9 / 5,3 ✓ |
| Anel de foco (sobre o fundo, com offset) | 17,2 / 16,0 ✓ | 15,7 / 17,1 ✓ |
| Barras `data-neutral` (≥3:1) | 3,4 / 3,2 ✓ | 3,1 / 3,3 ✓ |
| Dados (≥3:1) | RF 5,3 / 4,9 · Intl 10,5 / 9,8 · FIIs 9,0 / 8,4 · Cripto 7,6 / 7,0 ✓ | RF 6,0 / 6,5 · Intl 3,8 / 4,1 · FIIs 4,5 / 4,9 · Cripto 4,2 / 4,6 ✓ |
| Benchmarks (≥3:1) | CDI 8,4 · Ibovespa 5,2 (surface) ✓ | 5,7 · 10,0 (surface) ✓ |
| Hairline vs fundo | 1,3 / 1,2 (decorativa) | 1,3 / 1,4 (decorativa) |

Regras que saem da tabela:

- **Hairline é decorativa.** Todo controle interativo usa `{colors.control-border}` (≥3:1).
- **Pills no light:** fill de exatamente 10% (`{opacity.tint-light}`), nunca sobre hairline; texto na variante `-text-light`. No dark, fill 15% (`{opacity.tint-dark}`) e texto na cor semântica.
- **Texto pequeno no light** nas cores âmbar, slate e info usa a variante `-text-light`; as cores de dados originais ficam para marcas de gráfico.
- **Estado nunca só por cor:** item ativo tem indicador sólido de 3px em accent e rótulo em peso 600; mês corrente do bar-chart tem rótulo em peso 600 e a palavra "atual" para leitores de tela.

## Typography

| Token | Família | Papel |
|---|---|---|
| `{typography.wordmark}` | Space Grotesk 600 | "Kerno" no header/sidebar |
| `{typography.display-landing}` | Space Grotesk 600 | Headline do hero da landing |
| `{typography.headline}` | Space Grotesk 600 | Nome da carteira, título de tela, títulos de seção da landing |
| `{typography.title}` | Space Grotesk 500 | Título de card |
| `{typography.body}` / `{typography.body-sm}` | Space Grotesk 400 | Texto corrido, Kerno IA, seletores, banners, rodapé regulatório |
| `{typography.display-number}` | JetBrains Mono 500 | Patrimônio, valor de KPI |
| `{typography.number}` / `{typography.number-sm}` | JetBrains Mono | Valores em linha, %, datas, quantidades, tickers, metadados |
| `{typography.micro-label}` | JetBrains Mono 500, tracking 0,14em | "PATRIMÔNIO TOTAL", cabeçalho de tabela e de mês |
| `{typography.nav-label}` | Space Grotesk 500 | Rótulos da bottom-nav e da sidebar (override do memlog) |
| `{typography.control-label}` | JetBrains Mono 500 | Botões, chips, segmented |

- Toda família JetBrains Mono usa algarismos tabulares (`FontFeature.tabularFigures()` / `tnum`); números alinham à direita em colunas.
- `micro-label` é caixa alta **só visual** (transformação no render); o texto-fonte fica em caixa normal para o leitor de tela não soletrar.
- Formatação pt-BR: `R$ 1.284.530,12`, `+14,2%`, `18/03`, `100 × R$ 36,40`.
- Tamanhos são [ASSUMPTION] lidos dos mocks; todos escalam com a fonte do sistema e nunca são reduzidos abaixo do que o usuário escolheu.
- Sem itálico, sem serifa, sem peso > 600.

## Layout & Spacing

Escala base 4: `{spacing.1}`…`{spacing.7}`. `{spacing.card-padding}` dentro de cards; `{spacing.4}` entre cards no mobile; `{spacing.gutter-desktop}` no grid web. Alvos interativos têm área ≥ `{spacing.touch-target}` (pode ser invisível em chips e badges compactos) e ≥ `{spacing.target-gap}` entre alvos.

- **Mobile:** coluna única, margem `{spacing.margin-mobile}`. Header (marca + saudação) → chips de carteira e titular lado a lado → cards empilhados → rodapé regulatório → bottom-nav fixa de 5 itens (Início, Carteiras, Lançamentos, Análises, Perfil). Os 5 rótulos cabem em 360px com `nav-label` em Space Grotesk; o rótulo nunca é reduzido abaixo da escala do usuário.
- **Web desktop:** sidebar fixa `{spacing.sidebar-width}` + topbar (seletores globais à esquerda; "Atualizado dd/mm hh:mm", notificações, ajuda e avatar à direita). Conteúdo: 4 `kpi-tile` → grid 2/3 + 1/3 (evolução | alocação + Kerno IA) → grid 2/3 + 1/3 (Posições | Próximos proventos) → rodapé regulatório.
- **Landing:** hero em 2 colunas (texto + mockup ilustrativo com selo "DADOS ILUSTRATIVOS"), avisos logo abaixo do mockup, faixa de 3 provas, blocos de 3 cards, CTA final, rodapé com identificação do fornecedor, links e disclaimers. A landing light mantém o mockup do hero em dark.

**Reflow e números longos:**
- `display-number` não usa redução automática (`FittedBox`). Se não couber: "R$" numa linha e o valor na seguinte; depois, quebra só entre grupos de milhar.
- Tabelas desktop: células numéricas `nowrap`; nome longo de ativo trunca com reticências e mostra o nome completo no hover/foco; **nenhuma coluna é cortada**. Sem largura, colunas de menor prioridade saem (Cotação → Preço médio → Carteira) [ASSUMPTION]; com zoom, rolagem horizontal com a coluna "Ativo" fixa e rolável por teclado. Com escala de texto ≥ 1,3 ou viewport ≤ 1023px, a tabela vira `ledger-row`.

## Elevation & Depth

Plano. Profundidade vem de tom (canvas → surface) e de hairline, nunca de sombra. A única sombra é a de elementos flutuantes (`dropdown-menu`, `dialog`, `bottom-sheet`): `{components.dropdown-menu.shadow}` no dark e `{components.dropdown-menu.shadow-light}` no light.

Sem gradientes de superfície. A única área com gradiente é o preenchimento sob a linha do gráfico (accent a `{opacity.chart-area}` até 0).

## Shapes

- `{rounded.md}` 6px — cards, botões, inputs, seletores, menus, dialogs, item de nav ativo.
- `{rounded.sm}` 4px — pills, badges, chips, checkbox, barras.
- `{rounded.full}` — só pontos (end dot do gráfico, status dot).

Nada de pílulas totalmente arredondadas nem cards de 12px+: a forma é de terminal.

## Components

Estados comuns: foco = `{components.focus-indicator}` (anel 2px em `focus-ring` com offset de 2px na cor do fundo, visível também sobre botões accent); desabilitado = 40% de opacidade no conteúdo + cursor padrão [ASSUMPTION]; hover (web) = fill `text` a 4% [ASSUMPTION].

- **Card** (`{components.card}`) — surface + hairline + 6px, sem sombra. Título em `title` (cabeçalho semântico) à esquerda; meta em `micro-label`/`number-sm` muted à direita.
- **Hero de patrimônio** (`{components.hero-patrimonio}`) — micro-label "PATRIMÔNIO TOTAL", pill de período, `display-number`, hairline, "Variação do dia" com pill tingida, linha "Rentabilidade 12M (sem renda fixa) +x% · CDI y%" com `{components.info-tip}`, e `line-chart`. Ref.: [`mockups/inicio-mobile-dark.png`](mockups/inicio-mobile-dark.png).
- **KPI tile** (`{components.kpi-tile}`) — label, valor em `display-number`, linha de apoio em `number-sm` ("Custo: R$ …", "Diferença vs CDI: +2,3 p.p."). Tiles com rentabilidade levam `{components.info-tip}`.
- **Info tip** (`{components.info-tip}`) — ícone ⓘ muted com área de 44px; abre popover com definição.
- **Line chart** (`{components.line-chart}`) — linha 2px accent sólida, área esmaecida, gridlines tracejadas em hairline, ponto final, rótulo do último valor. Benchmarks: CDI pontilhado em `series-benchmark-1`, Ibovespa tracejado longo em `series-benchmark-2`. Legenda mostra o traço, o nome, a fonte e o período.
- **Bar chart** (`{components.bar-chart}`) — barras mensais `data-neutral`; mês corrente em accent com rótulo em peso 600.
- **Allocation bar** (`{components.allocation-bar}`) — barra empilhada 8px, segmentos `segment-1`…`segment-5` na ordem fixa, gap 2px; legenda em grade de 2 colunas (quadrado + nome + %).
- **Allocation meta row** (`{components.allocation-meta-row}`) — nome + "38,4% / 40,0%" (meta em muted); trilho hairline, fill na cor da macroclasse, marcador vertical 2px na meta. Ref.: [`mockups/carteira-lancamentos-mobile-light.png`](mockups/carteira-lancamentos-mobile-light.png).
- **Ticker** (`{components.ticker}`) — mono, cor info, caixa alta. Renda fixa sem ticker mostra o nome em `text`, truncável.
- **Type pill** (`{components.type-pill}`) — pill tingida com o rótulo específico: "Compra" (accent), "Venda" (negative), "Provento" (info), e para eventos o próprio tipo — "Desdobramento", "Bonificação", "Grupamento" (âmbar `warning` — âmbar significa atenção e sempre vem com texto). Na tabela de proventos, abreviações DIV / JCP / REND.
- **Origin badge** (`{components.origin-badge}`) — fill transparente, borda hairline, texto `badge-text`: "Importado", "Manual", "Automático". Nunca colorido.
- **Lock badge** (`{components.lock-badge}`) — cadeado + "Editado por você", pill âmbar; no light, texto e ícone em `amber-text-light`. Só em lançamentos importados ou automáticos editados.
- **Readonly badge** (`{components.readonly-badge}`) — "Somente leitura" no header de carteira bloqueada pelo plano.
- **AI-generated badge** (`{components.ai-generated-badge}`) — pill info "GERADO POR IA".
- **Ledger row** (`{components.ledger-row}`) — linha 1: ticker + type pill à esquerda, valor à direita (provento `+R$` em accent; evento "+240 ações"). Linha 2: `qtd × preço` ou descrição ("Desdobramento 1:2"). Linha 3: `corretora · titular` (CPF mascarado). Badges à direita na altura das linhas 2–3; com escala de texto ≥ 1,3, os badges descem para uma linha própria. Metadados sempre em 2 linhas, nunca concatenados. Cabeçalho de mês ("MAR 2026" + "5 registros") em micro-label.
- **Data table** (`{components.data-table}`) — cabeçalho micro-label muted (ordenável com seta + `aria-sort`), hairline entre linhas, sem zebra, numéricos à direita. Colunas: Ativo · Carteira · Qtd · Preço médio · Cotação · Saldo · Rent.
- **Bottom nav** (`{components.bottom-nav}`) / **Sidebar nav** (`{components.sidebar-nav}`) — item ativo `nav-item-active`: fill tingido + indicador sólido de 3px (acima do ícone no mobile, à esquerda no web) + rótulo 600. Sidebar com "Análises" expansível; status de sync no rodapé.
- **Global selector** (`{components.global-selector}`) — "Todas as carteiras ▾" / "Todos os titulares ▾"; abre `dropdown-menu` (web) ou `bottom-sheet` (mobile).
- **Segmented control** (`{components.segmented-control}`) — "Posições · Lançamentos · Proventos" na carteira; períodos "1M 6M YTD 1A 5A MAX"; agrupamento "Carteira · Titular · Tag" no Início.
- **Filter chip** (`{components.filter-chip}`) — "Todos os titulares ▾", "Tipo ▾", "Origem ▾"; ativo com borda accent sólida, fill tingido e contagem.
- **Text input** (`{components.text-input}`) — borda `control-border`; foco com `focus-indicator` (não só troca de cor da borda); erro com borda e mensagem `negative` + ícone.
- **Checkbox** / **Toggle** (`{components.checkbox}`, `{components.toggle}`) — área 44px; marcado = accent + check (checkbox) / thumb deslocado + accent (toggle).
- **Button primary / secondary / destructive** — primário accent sólido; secundário contorno `control-border`; destrutivo contorno e texto `negative` (só dentro de confirmação ou em zona de exclusão).
- **FAB "+ Lançamento"** (`{components.fab-lancamento}`) — accent sólido, canto inferior direito acima da bottom-nav, um único "+".
- **AI insight card** (`{components.ai-insight-card}`) — ícone de brilho info, título "Kerno IA", badges "DIAGNÓSTICO" e "GERADO POR IA", texto descritivo em body (realces sublinhados quando forem links; número realçado nunca carrega significado sozinho), linha "Aderência à sua meta: 91%" com info-tip, link sublinhado "Simular aporte pela minha meta →", rodapé fixo `regulatory-footnote` da IA.
- **Privacy toggle** (`{components.privacy-toggle}`) — ícone de olho no header do Início (mobile) e na topbar (web); ativo = olho riscado em accent.
- **Masked value** (`{components.masked-value}`) — com o modo privacidade ligado, todo valor em R$ vira "R$ ••••" em `text-muted`, na mesma tipografia e largura mínima do valor, sem deslocar o layout.
- **Sync status** (`{components.sync-status}`) — "● Agenda de mercado · Atualizada 06/12 05:12"; estados: ok (dot accent), "ATRASADA" (dot âmbar), "FALHA" (dot coral) — sempre com texto.
- **Banner** (`{components.banner}`) — surface + hairline + borda esquerda 3px por tom (info / atenção / erro), texto + ação. Pendências e duplicatas usam atenção, nunca erro.
- **Regulatory banner** (`{components.regulatory-banner}`) — faixa fixa no topo de Análises (Graham, Cerrado, Kerno IA, Simulação de aporte), sem ícone de alerta.
- **Status strip** (`{components.status-strip}`) — faixa fina sob o header: "Recalculando carteira…", "Sem conexão", "Cotações com atraso".
- **Skeleton** (`{components.skeleton}`) — blocos hairline com a forma do conteúdo; estático com "Reduzir movimento".
- **Dialog** / **Bottom sheet** (`{components.dialog}`, `{components.bottom-sheet}`) — surface, hairline, sombra flutuante; bottom sheet sempre com botão "Fechar" visível.
- **Dropdown menu** (`{components.dropdown-menu}`) — único elemento flutuante além de dialog/sheet.
- **Selection action bar** (`{components.selection-action-bar}`) — fixa no rodapé durante seleção múltipla: "N selecionados · Mover de carteira · Excluir · Cancelar".
- **File dropzone** (`{components.file-dropzone}`) — área tracejada "Arraste o Extrato Carteira (.xlsx) ou escolha o arquivo"; mobile mostra só o botão.
- **Step progress** (`{components.step-progress}`) — barra + etapa atual em texto ("2 de 3 · Consolidando").
- **Regulatory footnote** (`{components.regulatory-footnote}`) — `body-sm` muted. Textos em `EXPERIENCE.md` → Voice and Tone.

## Do's and Don'ts

| Do | Don't |
|---|---|
| Todo número, %, ticker e data em JetBrains Mono tabular | Números em Space Grotesk ou algarismos proporcionais |
| Accent = positivo, ação primária e seleção | Segundo verde de "ganho"; accent decorativo |
| Coral só para perda, venda, erro e exclusão | Coral para pendência, duplicata ou aviso neutro |
| Hairline para separar; `control-border` em controles | Hairline como única borda de input/chip |
| Pills tingidas (15% dark, 10% light) com texto AA | Pills sólidas saturadas (exceto botão primário e FAB) |
| Estado ativo com indicador sólido + peso 600 | Estado só por tint ou troca de matiz |
| Paleta de macroclasse fixa e em ordem fixa | Cor de macroclasse em texto ou em série de benchmark |
| Numéricos `nowrap`, nome truncado, coluna nunca cortada | Quebrar "R$ / 91.560,00"; cortar a coluna "Rent." |
| Metadado do lançamento em 2 linhas, badge à direita | Corretora, titular e CPF numa linha que quebra |
| Disclaimer junto do número (info-tip) e rodapé | Rentabilidade sem aviso próximo |
| Mockup da landing marcado "DADOS ILUSTRATIVOS" | "LIVE · B3" ou números fictícios sem marcação |
| Light e dark com a mesma estrutura | Layouts diferentes por tema |
