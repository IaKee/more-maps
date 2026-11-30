# Design: mais resolução nas escalas novas (E5.2 / D15)

> Status: proposta (T10). Documento de design, sem código do mod.
> Alvo: Minecraft 26.3 (nomes oficiais Mojang), Fabric Loader 0.20.1, Fabric API 0.167.0+26.3.
> Contexto: `contracts.md#produto` e BACKLOG E5.2, E5.4, E5.5, E6.2, E6.3, E8.3, E9.

## 0. Resumo

- O 128×128 está espalhado pelo vanilla: no array `colors` de `MapItemSavedData`, no codec de disco, no `MapPatch` de rede (que usa **1 byte** para `startX/startY/width/height`, ou seja, no máximo 255), no algoritmo de desenho de `MapItem.update`, no `MapTextureManager` (textura de 128×128) e nas coordenadas de decoração (byte com sinal, meio pixel de 128).
- A **renderização** não está presa a 128 px de textura: `MapRenderer.render`, `GuiGraphicsExtractor.map`, `ItemFrameRenderer` e `FirstPersonHandsAndItemsRenderer` desenham um quad de 128 **unidades** com UV de 0 a 1. Uma textura de 256 ou 512 px no mesmo `Identifier` aparece sem mexer nesses renderers.
- **Recomendação: opção (c), dados paralelos.** O `MapItemSavedData` vanilla continua existindo e guarda uma **visão geral 128×128 reduzida** (fallback para cliente vanilla, item frame visto por cliente vanilla e remoção do mod). O mod guarda o R×R num `SavedData` próprio, sincroniza com um payload próprio por blocos sujos e troca a textura no cliente com um único mixin em `MapRenderer.extractRenderState`.
- Resolução sugerida (densidade constante de 16 blocos/px até a 6, teto de 512): **escala 5 → 256 px, escala 6 → 512 px, escala 7+ → 512 px**.

---

## 1. Onde o 128×128 está fixo no vanilla (26.3)

Fonte: código descompilado pelo Loom (`~/.gradle/caches/fabric-loom/decompile`, nomes oficiais). As linhas mudam entre builds, então cito classe e membro.

### 1.1 Dados: `net.minecraft.world.level.saveddata.maps.MapItemSavedData`

| Membro | O que fixa |
|---|---|
| `private static final int MAP_SIZE = 128`, `HALF_MAP_SIZE = 64` | constantes (pouco usadas, o resto do código usa literais) |
| `public static final int MAX_SCALE = 4` | teto de escala (assunto da T4) |
| `public byte[] colors = new byte[16384]` | o array 128×128, um byte por pixel (`MapColor` packed id: `id*4 + brilho`) |
| `CODEC` → `Codec.BYTE_BUFFER.fieldOf("colors")` | o array vai inteiro para o NBT |
| construtor do codec: `if (colors.array().length == 16384) this.colors = colors.array();` | **um array de outro tamanho é descartado em silêncio**: o mapa carrega em branco |
| construtor do codec: `(byte)Mth.clamp(scale, 0, 4)` | escala > 4 vira 4 ao carregar sem o mod (T4) |
| `createFresh(...)`: `size = 128 * (1 << scale)`, `+64`, `-64` | alinhamento da área do mapa na grade de `128·2^s` blocos |
| `scaled()`: `Mth.clamp(this.scale + 1, 0, 4)` | zoom out (T4) |
| `updateColor(x, y, c)` / `setColor(x, y, c)`: `colors[x + y * 128]` | índice linear com largura 128 |
| `locked()`: `System.arraycopy(colors, …, colors.length)` | cópia do array na trava com vidro (gera **novo `MapId`**) |
| `isInsideMap` / `toggleBanner` / `clampMapCoordinate`: `±63` | área útil em pixels de 128 para banners e decorações |
| `HoldingPlayer`: `maxDirtyX = 127`, `maxDirtyY = 127`; `markColorsDirty`; `createPatch()` lê `colors[… * 128]` | sujeira por **retângulo envolvente** em coordenadas de 128 |
| `MapPatch.write/read`: `writeByte(width)`, `writeByte(height)`, `writeByte(startX)`, `writeByte(startY)` e `readUnsignedByte()` | **limite duro de 255**: não dá para mandar um patch de 256 de largura nem começar em x ≥ 256 |
| `MapPatch.applyToMap` → `map.setColor(...)` | no cliente, índice com largura 128 (x ≥ 128 lança `ArrayIndexOutOfBoundsException`) |
| `type(MapId)` → `SavedDataType(Identifier.withDefaultNamespace(id.key()))`, com `MapId.key() = "maps/" + id` | arquivo `data/minecraft/maps/<id>.dat` (via `DimensionDataStorage`) |

`net.minecraft.world.level.saveddata.maps.MapIndex` (`maps/last_id`) só distribui ids (`getNextMapId`). `ServerLevel.getMapData/setMapData/getFreeMapId` acessam o armazenamento.

### 1.2 Desenho: `net.minecraft.world.item.MapItem`

- `IMAGE_WIDTH = 128`, `IMAGE_HEIGHT = 128`.
- `update(Level, Entity, MapItemSavedData)`:
  - `playerImgX = floor(x - centerX) / scale + 64`;
  - `radius = 128 / scale` (metade no Nether). **Em escala 7 o raio é 1 px e em escala 8 é 0**: o algoritmo vanilla quase não desenha nas escalas novas, então elas já precisam de um desenhista próprio, com ou sem alta resolução;
  - laço `imgX < 128 && imgY < 128` e varredura intercalada: só as colunas com `(imgX & 15) == (step & 15)` a cada tick.
- `renderBiomePreviewMap`: `new boolean[16384]`, laços de 128 (mapas de exploração).
- `inventoryTick` chama `tickCarriedBy` e, se estiver na mão, `update` (a T2 muda isso para "qualquer slot com pena e tinta").
- `onCraftedPostProcess` → `scaleMap` (`original.scaled()`) e `lockMap`.

Outros pontos de escala (T4): `CartographyTableMenu.setupResultSlot` (`mapData.scale < 4`) e `MapExtendingRecipe` (`data.scale < 4`).

### 1.3 Rede

- `net.minecraft.network.protocol.game.ClientboundMapItemDataPacket(MapId, byte scale, boolean locked, Optional<List<MapDecoration>>, Optional<MapItemSavedData.MapPatch>)`. O `STREAM_CODEC` usa `MapItemSavedData.MapPatch.STREAM_CODEC` (o limite de 255 acima). `applyToMap` aplica decorações e patch.
- Quem envia:
  - `ServerPlayer.synchronizeSpecialItemUpdates(ItemStack)` → `data.getUpdatePacket(mapId, this)` para os mapas do jogador;
  - `ServerEntity` (item frame, a cada 10 ticks) → `data.tickCarriedBy(player, stack, frame)` + `getUpdatePacket` para **todos os jogadores do nível**.
- Quem recebe: `ClientPacketListener.handleMapItemData` → `MapItemSavedData.createForClient(scale, locked, dim)` + `ClientLevel.overrideMapData` + `packet.applyToMap(data)` + `minecraft.getMapTextureManager().update(id, data)`.
- Limites: `ClientboundCustomPayloadPacket.MAX_PAYLOAD_SIZE = 1048576` (1 MiB por payload do mod). Compressão da conexão: `network-compression-threshold` = 256 bytes por padrão (`DedicatedServerProperties`).

### 1.4 Renderização (cliente)

- `net.minecraft.client.resources.MapTextureManager.MapInstance`: `new DynamicTexture(() -> "Map " + id, 128, 128, true)`, `Identifier.withDefaultNamespace("map/" + id)`, e `updateTextureIfNeeded()` com laços de 128 que chamam `MapColor.getColorFromPackedId(colors[x + y*128])`. **As texturas só são liberadas em `resetData()`** (troca de mundo ou desconexão).
- `net.minecraft.client.renderer.MapRenderer`: `WIDTH = 128`, `HEIGHT = 128`. `render(...)` monta um quad de 0..128 unidades com **UV 0..1** sobre `mapRenderState.texture`. As decorações ficam em `decoration.x / 2 + 64` (byte → 0..128). `extractRenderState(MapId, MapItemSavedData, MapRenderState)` obtém a textura com `mapTextureManager.prepareMapTexture`.
- `net.minecraft.client.renderer.state.MapRenderState`: `Identifier texture` e decorações com `byte x, y, rot`.
- `GuiGraphicsExtractor.map(MapRenderState)` (tooltip, `CartographyTableScreen.extractMap`): `innerBlit(..., 0, 0, 128, 128, 0..1 UV)`.
- `ItemFrameRenderer`: `scale(0.0078125F)` (=1/128) e `translate(-64, -64)`, depois `mapRenderer.render(..., showOnlyFrame = true, ...)`. O estado vem de `extractRenderState(framedMapId, level.getMapData(id), ...)`.
- `FirstPersonHandsAndItemsRenderer.renderMap`: `MAP_WIDTH/HEIGHT = 128`, `scale(0.0078125F)`, fundo de −7..135, depois `getMapRenderer().render(...)`.

**Conclusão de render:** todos os caminhos passam por `MapRenderer.extractRenderState` → `MapRenderState.texture` e desenham um quad de 128 unidades com UV normalizado. Trocar o `Identifier` por uma textura R×R funciona em mão, item frame, tooltip, mesa de cartografia e no HUD do mod, sem tocar nos renderers. Só o *conteúdo* da textura está preso a 128.

### 1.5 Salvamento

`DimensionDataStorage` grava cada `SavedData` como NBT comprimido (gzip) em `world/data/minecraft/maps/<id>.dat`. O array `colors` vai como `ByteArray`. Sem o mod, qualquer campo extra é ignorado, mas um `colors` com tamanho diferente de 16384 é descartado e **regravado como 16384 zeros** no próximo salvamento: perda de dados.

---

## 2. Opções de arquitetura

Notação: R = resolução (128/256/512), k = R/128 (1/2/4), s = escala.

### (a) `MapItemSavedData` estendido com array maior

Mixins para `colors = new byte[R*R]` quando o mapa é de alta resolução, mais um campo `resolution` no codec, e troca de todos os `* 128`, `127`, `±63`, `64` por valores derivados de R.

**Prós**
- Um só modelo de dados. Cópia, trava e item frame seguem o fluxo vanilla (`locked()` copia `colors.length`).
- Histórico e noturno leem um único array.

**Contras e riscos**
- **Rede quebra no protocolo:** `MapPatch` serializa coordenadas e tamanhos em 1 byte. É preciso substituir o `STREAM_CODEC` do pacote vanilla, e aí **um cliente vanilla num servidor com o mod quebra** (bytes inesperados → erro de decodificação e desconexão). Mesmo com patches de até 255, um patch com `startX ≥ 128` faz o `setColor` do cliente vanilla lançar `ArrayIndexOutOfBoundsException`.
- **Remover o mod corrompe:** o codec vanilla descarta o array ≠ 16384 e o mapa volta em branco. No próximo salvamento os dados somem para sempre (fere E6.3).
- **Superfície de mixin grande e frágil:** `MapItem.update`, `HoldingPlayer` (`maxDirty*`, `createPatch`), `MapPatch` (codec e `applyToMap`), `MapTextureManager.MapInstance` (construtor e upload), `isInsideMap`, `toggleBanner`, `clampMapCoordinate`, além dos codecs. São muitos literais inline, e cada atualização da 26.x pode mover o código.
- Conflito com outros mods de mapa que usam o array vanilla como 128×128.
- Item frame: funciona com o mod nos dois lados. Com cliente vanilla, crash ou desconexão.
- Mapa histórico (deltas por região): recebe o array maior R×R direto na montagem, sem dificuldade extra.
- Servidor sem o mod: cliente com o mod opera normalmente em 128×128 (escalas vanilla 0–4).

### (b) Mosaico de vários `MapId` 128×128

Um mapa de escala s em R px vira k×k "ladrilhos" vanilla de escala `s − log2(k)` na grade alinhada. Exemplo: escala 5 a 256 px = 2×2 ladrilhos de escala 4; escala 6 a 512 px = 4×4 ladrilhos de escala 4. O item guarda um `MapId` "pai" (visão geral) e um componente `minimapmod:mosaic` com a lista de `MapId` dos ladrilhos.

**Prós**
- Nenhum formato novo de disco ou rede: cada ladrilho é um `MapItemSavedData` vanilla puro, salvo e sincronizado com `ClientboundMapItemDataPacket`.
- A grade de `createFresh` já garante o alinhamento: uma área de escala 5 contém exatamente 2×2 áreas de escala 4.
- Remover o mod não corrompe nada: os ladrilhos viram mapas vanilla órfãos, e o pai continua um mapa normal.

**Contras e riscos**
- **Ciclo de vida de ids:** 4 ou 16 ids por mapa. Clonar não cria ids (a cópia compartilha), mas **travar (vidro) e o mapa histórico criam k² ids novos**, e zoom out cria outro conjunto. Os ids órfãos nunca são coletados (`MapIndex` só cresce).
- **Sincronização não vem de graça:** os ladrilhos não são itens no inventário. `tickCarriedBy` usa `mapMatcher` (procura o `MapId` no inventário) e removeria o jogador. `ServerPlayer.synchronizeSpecialItemUpdates` só olha os itens. O mod precisa chamar `getHoldingPlayer(player)` e `getUpdatePacket(tileId, player)` à mão, além de limpar `carriedBy` (sem isso ficam jogadores presos na lista: vazamento de memória e sujeira enviada a ninguém).
- **Desenho:** `MapItem.update` é por jogador e usa `radius = 128/scale`. Os ladrilhos de escala 4 desenham com 8 px de raio, o que serve, mas é preciso chamar o desenho para cada ladrilho perto do jogador e manter a visão geral do pai atualizada.
- **Banners e decorações:** precisam entrar em cada ladrilho (as decorações são cortadas na borda de cada um, `±63`) e no pai. A regra "banner quebrado some de todos" vira k²+1 lugares.
- **Render:** o item frame e a mão renderizam um `MapId`. O mod precisa compor k² texturas (ou um mixin que desenha k² quads), e o cliente vanilla só vê o pai.
- **Histórico (deltas por região):** combina bem, porque cada ladrilho é uma região. Mas montar um mapa histórico em mosaico gera k² `MapItemSavedData` novos por mapa produzido.
- **Servidor sem o mod:** cliente com o mod vê só o pai (ok).

### (c) Dados paralelos do mod (SavedData próprio + pacote próprio + textura própria)

O item continua `minecraft:filled_map` com um `MapId` vanilla, cujo `MapItemSavedData` guarda a **visão geral 128×128** (reduzida do R×R). O mod adiciona:

- `HiResMapData extends SavedData` em `data/minecraft/minimapmod/hires/<mapId>.dat` (ou namespace `minimapmod`), com `resolution`, `colors[R*R]` e versão de formato;
- um componente de item `minimapmod:hires` (`record HiRes(int resolution)`) só como marca. O dono de verdade é o SavedData, indexado pelo mesmo `MapId`;
- um payload S2C `minimapmod:hires_patch` (Fabric `PayloadTypeRegistry.playS2C`) com coordenadas `VarInt`/`short` e blocos sujos;
- no cliente, um `HiResTextureManager` com `DynamicTexture(R, R)` em `minimapmod:map_hires/<id>` e um **mixin em `MapRenderer.extractRenderState`** que, se houver dados hi-res para o `MapId`, troca `mapRenderState.texture` pelo identificador hi-res. Os renderers vanilla (frame, mão, GUI, mesa) e o HUD passam a mostrar R×R sem mais mudanças.

**Prós**
- **Compatível com cliente vanilla:** ele recebe o `ClientboundMapItemDataPacket` normal da visão geral 128 e não recebe o payload (o Fabric só envia se o cliente registrou o canal, `ServerPlayNetworking.canSend`).
- **Remover o mod é seguro:** sobra um mapa vanilla 128 válido (escala travada em 4 pelo clamp da T4, com a mesma ressalva de qualquer escala nova). O arquivo `hires/*.dat` fica órfão e não prejudica nada.
- Superfície de mixin pequena: `MapRenderer.extractRenderState` no cliente, mais o gancho de desenho que a T2 já tem em `MapItem.inventoryTick/update`, e o ciclo de vida (trava/cópia/zoom) que a T4 já intercepta.
- Liberdade de formato: sujeira por blocos (não por retângulo envolvente), compressão e limite de banda por tick.
- Item frame: o frame guarda o mesmo `ItemStack` (`MAP_ID`). O render usa `extractRenderState`, então o mixin de textura cobre o frame. A sincronização do frame (`ServerEntity`, a cada 10 ticks, para todos os jogadores) precisa de um gancho igual para o payload hi-res.
- Mapa histórico (deltas por região): a montagem reduz a região para R×R (gravando no `HiResMapData` congelado) e para 128×128 (visão geral no `MapItemSavedData`), mantendo 1 único `MapId` por mapa histórico.
- Servidor sem o mod: cliente com o mod não recebe payloads `minimapmod:hires_patch` e renderiza a textura vanilla 128×128 normalmente.

**Contras e riscos**
- Dois armazenamentos para manter coerentes: toda escrita hi-res precisa atualizar a visão geral (`MapItemSavedData.updateColor`, que dispara a sincronização vanilla).
- Mais memória e disco (visão geral + hi-res, ver §3).
- **Desenho próprio:** é preciso um desenhista parametrizado por R (implementação própria, inspirada no comportamento de `MapItem.update`: média de altura por célula, sombreamento por diferença de altura, profundidade de água). Ele é obrigatório de qualquer jeito nas escalas ≥ 7, onde o vanilla tem raio de 1 ou 0 px.
- Trava (vidro) cria um `MapId` novo: o mod precisa copiar o `HiResMapData` para o novo id. Clonar compartilha o id e não exige nada.

### Comparação

| Critério | (a) array maior | (b) mosaico | (c) dados paralelos |
|---|---|---|---|
| Cliente vanilla em servidor com mod | **quebra** (codec/AIOOBE) | vê o pai 128 | vê a visão geral 128 |
| Cliente com mod em servidor vanilla | nada a fazer | nada a fazer | nada a fazer |
| Remover o mod | **perde os dados** | ladrilhos órfãos, pai ok | arquivo órfão, mapa ok |
| Item frame | mixins de sync | compor k² ids | 1 mixin de textura + gancho de sync |
| Trava / cópia / zoom | vanilla | k² ids novos por trava | copiar 1 SavedData por trava |
| Histórico por região | ok | ok, mas k² mapas por saída | ok (escreve 1 array R×R) |
| Superfície de mixin | grande | média | pequena |
| Rede | patch vanilla (255) | k² pacotes vanilla | payload próprio por blocos |

---

## 3. Custo de memória, disco e rede por mapa

Densidade: blocos por pixel = `128·2^s / R`.

| Escala | Lado (blocos) | R=128 | R=256 | R=512 |
|---|---|---|---|---|
| 4 (vanilla) | 2 048 | 16 b/px | 8 | 4 |
| 5 | 4 096 | 32 | **16** | 8 |
| 6 | 8 192 | 64 | 32 | **16** |
| 7 | 16 384 | 128 | 64 | **32** |
| 8 | 32 768 | 256 | 128 | **64** |

O custo por mapa depende só de R (a escala muda o que cada pixel cobre, não o tamanho):

| Recurso | R=128 | R=256 | R=512 | Observação |
|---|---|---|---|---|
| Servidor: `colors` | 16 KiB | 64 KiB | 256 KiB | 1 byte/px. Em (c), somar 16 KiB da visão geral |
| Cliente: `colors` + `NativeImage` RGBA + textura GPU | ≈144 KiB | ≈576 KiB | ≈2,25 MiB | `R²·(1+4+4)`. O vanilla nunca libera antes de `resetData()` |
| Disco bruto (NBT `ByteArray`) | 16 KiB | 64 KiB | 256 KiB | antes do gzip |
| Disco gzip (estimativa) | 3–6 KiB | 12–22 KiB | 45–90 KiB | terreno explorado comprime 3–5×; mapa pouco desenhado (muito 0) comprime muito mais |
| Rede: sincronização inicial completa | 16 KiB | 64 KiB | 256 KiB | bruto; com a compressão da conexão (limiar 256 B), ≈ o mesmo fator do disco |
| Rede: incremental (andando, por jogador) | ~0,1–2 KiB/tick | idem ×k | idem ×k | o vanilla manda o retângulo envolvente das colunas tocadas. Com blocos sujos de 16×16 ou 32×32, só o que mudou |
| Cabe num payload? | sim | sim | sim (256 KiB < 1 MiB) | dividir em vários payloads por tick para não estourar a banda |

Exemplos de escala total:
- **Servidor** com 200 mapas hi-res carregados (512): 200 × 272 KiB ≈ 53 MiB de heap. Os SavedData ficam em memória enquanto o servidor roda (cache do `DimensionDataStorage`).
- **Cliente** que viu 40 mapas 512 (item frames numa parede): 40 × 2,25 MiB ≈ 90 MiB (RAM + VRAM). **É preciso LRU** no `HiResTextureManager` (por exemplo, 16 texturas hi-res, voltando à visão geral 128 quando sair do cache), diferente do `MapTextureManager` vanilla.
- **Mosaico (b)**: mesmo total de `colors`, mais k² objetos `MapItemSavedData` e k² instâncias de textura vanilla de 128 (mais overhead de draw calls).

Medir de verdade na task de implementação (ver passo 7 do plano).

---

## 4. Recomendação

**Adotar (c), dados paralelos, com a visão geral vanilla 128 sempre válida.** Motivos:

1. É a única opção que atende E6.3 (remover o mod sem corromper) **e** deixa cliente vanilla entrar em servidor com o mod.
2. O render já é independente da resolução da textura: um mixin em `MapRenderer.extractRenderState` cobre mão, frame, GUI, mesa de cartografia e o HUD.
3. As escalas ≥ 7 precisam de desenhista próprio de qualquer forma (raio vanilla `128/scale`).
4. Fica livre do limite de 255 do `MapPatch` e da sujeira por retângulo envolvente.

Decisões de produto propostas:

- **Resolução por escala:** 5 → 256, 6 → 512, ≥7 → 512 (configurável em `scales.resolutionByScale`, constante local até a T1 criar o campo). Escalas 0–4 seguem vanilla 128.
- **Visão geral 128:** cada pixel da visão geral = pixel hi-res na posição fixa `(k/2, k/2)` do bloco k×k (estável, barato e reproduzível). Se o pixel for 0, usar o primeiro não-zero do bloco.
- **Tinta (E5.4):** cobrar por **pixel novo da visão geral equivalente**, com acumulador fracionário (`novosPixelsHiRes / k²`). Assim 1 saco cobre a mesma área de mundo em qualquer resolução, e a escala alta continua mais barata por bloco, como o vanilla.
- **Decorações:** mantêm o byte vanilla (meio pixel de 128 = 256 posições). Isso é exato para 256 e tem precisão de 2 px para 512, o que basta para ícones.
- **Raio de desenho hi-res:** 128 blocos (o mesmo do vanilla em qualquer escala) → `raioPx = 128 / blocosPorPx`, com varredura intercalada de 1/16 das colunas por tick, como o vanilla.

### Compatibilidade, caso a caso (com (c))

- **Item frame:** o render usa a textura hi-res pelo mixin. Na sincronização, gancho após `ServerEntity` (ou tick do servidor próprio) que envia o patch hi-res a quem tem o canal e está perto do frame (no vanilla é o nível inteiro; o mod limita por distância de rastreamento).
- **Mapa bloqueado:** `MapItem.lockMap` cria `MapId` novo via `locked()`. O mod copia o `HiResMapData` (marcado `locked`) no mesmo gancho em que a T4 intercepta o pós-processamento.
- **Cópia:** mesmo `MapId` → mesmo `HiResMapData`. Nada a fazer.
- **Zoom out (escala 4 → 5 ou 5 → 6):** `scaled()` cria um mapa novo vazio (vanilla). O mod cria o `HiResMapData` vazio na resolução da nova escala.
- **Mapa histórico (T6/T7):** o histórico salva deltas **por região do mundo, no maior detalhe disponível** (contrato). A montagem recebe `(centerX, centerZ, scale, R)` e reduz a partir da região, escrevendo o R×R e a visão geral. **Pedido para T6/T7:** guardar no máximo 16 b/px nas regiões alimentadas por mapas ≤ 6 e expor `HistoryRenderer.renderInto(byte[] dst, int resolution, int centerX, int centerZ, int scale, long day)`.
- **Mapa noturno (T8):** `LightPoint(px, pz)` está em pixel de 128. Para hi-res, interpretar `px, pz` em pixel de R quando o mapa tiver `minimapmod:hires`, ou (melhor) migrar para coordenadas de mundo. Ver pedido de API abaixo.
- **Servidor sem o mod:** cliente com o mod não recebe payload e usa o caminho vanilla. O `HiResTextureManager` fica vazio.
- **Cliente sem o mod:** vê a visão geral 128 com a escala vanilla do pacote (`createForClient` não faz clamp).

### Pedidos de mudança no `api/` (só a T1 escreve lá)

1. `ModComponents.HIRES` → `record HiResMap(int resolution)` (persistente e sincronizado).
2. `MapEvents.PIXELS_DRAWN` hoje passa `int[] changedPixelIndices` em índice de 128. Adicionar `HIRES_PIXELS_DRAWN(ServerLevel, MapId, HiResMapData, int resolution, int[] indices)`, ou documentar que os índices de `PIXELS_DRAWN` são sempre da visão geral 128.
3. `ModConfig.scales`: `hiResEnabled=true`, `resolutionByScale={5:256,6:512,7:512}`, `clientTextureCacheSize=16`, `maxHiResBytesPerTick=32768`.
4. `MapStateQuery.resolution(stack, level)`.
5. `NightMap.LightPoint`: considerar coordenadas de mundo (`int x, int z`) no lugar de pixel.

### Plano de implementação (tasks futuras)

Pacotes no módulo `scales` (mixins já declarados em `minimapmod.scales.mixins.json` / `minimapmod.scales.client.mixins.json`). Caminhos relativos a `src/`.

| # | Task | Escopo de arquivos | Entrega / aceite |
|---|---|---|---|
| H1 | API de alta resolução (T1/dono do `api/`) | `main/java/io/github/iakee/minimapmod/api/ModComponents.java`, `ModConfig.java`, `MapEvents.java`, `MapStateQuery.java` | componente `HIRES`, config e evento acima; build verde |
| H2 | Modelo e persistência | `main/java/io/github/iakee/minimapmod/scales/hires/HiResMapData.java`, `HiResStorage.java`, `HiResDownsampler.java`; `test/java/io/github/iakee/minimapmod/scales/hires/HiResDownsamplerTest.java` | `SavedData` com codec versionado e `get/getOrCreate(MapId)`; redução R→128 testada em JUnit; arquivo some quando o mapa vanilla não existe mais (opcional) |
| H3 | Desenhista hi-res | `main/java/io/github/iakee/minimapmod/scales/hires/HiResDrawer.java`, `HiResDrawMath.java` (lógica pura) + teste; mixin `main/java/io/github/iakee/minimapmod/mixin/scales/MapItemHiResMixin.java` | em mapa hi-res, cancela `MapItem.update` e desenha R×R + visão geral; integra com a regra de tinta da T2 (acumulador `1/k²`); dispara o evento de pixels |
| H4 | Rede S2C | `main/java/io/github/iakee/minimapmod/scales/hires/net/HiResPatchPayload.java`, `HiResSyncTracker.java` (blocos sujos 32×32 por jogador, limite de bytes por tick), `HiResFullSyncPayload.java` | patch por blocos; sincronização completa ao começar a segurar ou ver; respeita `canSend`; teste puro do tracker |
| H5 | Textura e render no cliente | `client/java/io/github/iakee/minimapmod/client/scales/hires/HiResTextureManager.java` (LRU), `HiResClientStore.java`, `HiResClientNetworking.java`; `client/java/io/github/iakee/minimapmod/client/mixin/scales/MapRendererHiResMixin.java` (`extractRenderState` @Inject TAIL troca `texture`) | mão, item frame, tooltip, mesa e HUD mostram R×R; limpa em desconexão ou troca de mundo |
| H6 | Ciclo de vida (trava, zoom, frame) | `main/java/io/github/iakee/minimapmod/mixin/scales/MapItemPostProcessHiResMixin.java` (`lockMap`/`scaleMap`), `ServerEntityFrameHiResMixin.java` | trava copia o hi-res; zoom cria hi-res vazio; frame sincroniza hi-res com quem está perto |
| H7 | Medição e ajuste | `test/java/.../scales/hires/HiResCostTest.java` + doc em `docs/design/high-res-maps.md` (§3 com números reais) | heap/VRAM/disco/banda medidos com 2 clientes num servidor dedicado (E6.4); ajustar `resolutionByScale` e o cache |
| H8 | Integração histórico/noturno (T6/T7/T8 donos) | `main/java/io/github/iakee/minimapmod/history/HistoryRenderer.java`, `night/...` | histórico e noturno geram saída R×R para mapas hi-res; `LightPoint` em coordenadas coerentes |

Ordem: H1 → H2 → (H3 ‖ H4) → H5 → H6 → H8 → H7. H2 a H5 são a parte crítica. H6 e H8 podem ficar para uma segunda run.

### Riscos abertos

- O formato do disco precisa de versão (`formatVersion`) desde o dia 1 para permitir trocar R depois. Mudar R de uma escala existente exige reamostrar (sobe com vizinho mais próximo, desce com o redutor de H2).
- Mods que leem `MapItemSavedData.colors` direto (outros minimapas) veem só a visão geral 128. É aceitável e esperado.
- Banda em servidores grandes: limitar `maxHiResBytesPerTick` por jogador e priorizar o mapa na mão/HUD em relação a frames distantes.
- As estimativas de compressão em §3 precisam ser confirmadas (H7).
