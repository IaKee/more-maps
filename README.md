# Minimap Mod

Mod Fabric para Minecraft 26.3 que transforma os mapas do jogo num minimapa no
estilo JourneyMap, mantendo o uso canônico: o minimapa só aparece enquanto o
jogador tem um mapa preenchido no inventário e mostra apenas o que o mapa já
registrou. Tinta e pena, escalas extras, waypoints por banner, mapa histórico e
mapa noturno são módulos independentes sobre uma API compartilhada.

## Requisitos

- Minecraft 26.3, Fabric Loader 0.20.1, Fabric API 0.167.0+26.3
- Java 25 (o Gradle baixa o toolchain automaticamente via foojay-resolver se não
  houver um JDK 25 local; basta ter qualquer JDK 17+ para iniciar o wrapper)
- Fabric Loom 1.19 (`net.fabricmc.fabric-loom`, sem Yarn: a 26.x não é
  ofuscada e o projeto usa os nomes oficiais da Mojang)

## Build

No Windows:

```bat
gradlew.bat build --no-daemon
```

No Linux ou macOS:

```sh
./gradlew build --no-daemon
```

O primeiro build baixa o Minecraft e as dependências, e demora. Os artefatos
ficam em `build/libs/`. Os testes (JUnit 5) rodam junto com o `build`; para
rodar só eles: `gradlew.bat test --no-daemon`. Para abrir o jogo em dev:
`gradlew.bat runClient --no-daemon`.

## Estrutura

Pacote base: `io.github.iakee.minimapmod`.

| Caminho | Conteúdo |
| --- | --- |
| `src/main/java/.../MinimapMod.java` | entrypoint `main` (`MOD_ID`, logger, init dos módulos) |
| `src/main/java/.../api/` | `ModComponents` (data components), `MapStateQuery`, `MapEvents`, `ModConfig` |
| `src/main/java/.../<modulo>/` | lógica comum/servidor de cada módulo (`<Modulo>Module.init()`) |
| `src/client/java/.../client/MinimapModClient.java` | entrypoint `client` |
| `src/client/java/.../client/<modulo>/` | código cliente de cada módulo (`<Modulo>Module.initClient()`) |
| `src/main/resources/minimapmod.<modulo>[.client].mixins.json` | um arquivo de mixin por módulo |
| `src/main/resources/assets/minimapmod/` | ícone e traduções (`lang/en_us.json`, `lang/pt_br.json`) |
| `src/test/java/` | testes de lógica pura, sem iniciar o Minecraft |

Módulos:

| Módulo | Lado | Função |
| --- | --- | --- |
| `ink` | comum + cliente | pena e tinta: o mapa só desenha enquanto tem tinta |
| `hud` | cliente | minimapa no canto da tela |
| `scales` | comum + cliente | escalas além da 4, com custo na mesa de cartografia |
| `waypoint` | comum + cliente | waypoints por banner, no mapa e no mundo 3D |
| `history` | comum + cliente | mapa histórico por dia do jogo |
| `night` | comum + cliente | mapa noturno com tinta brilhante |

## Estado atual

Compila e passa nos testes JUnit (`gradlew.bat build --no-daemon`). Os testes
automáticos dentro do jogo (`gradlew.bat runClientGameTest --no-daemon`, veja
abaixo) passam para `ink`, `hud`, `scales`, `waypoint` e `history`. Ainda não
houve teste em servidor dedicado com vários jogadores.

| Módulo | Estado |
| --- | --- |
| `ink` | pronto: mapa nasce em branco, pena + tinta, consumo, recarga automática, finalizar com shift + clique direito, barra e tooltip de tinta |
| `hud` | pronto: minimapa no canto, seleção do mapa, zoom, seta para o mapa mais próximo, moldura sépia e "Dia X" para mapa histórico |
| `scales` | pronto: escalas 5+ (padrão até 6) com papel + item raro por tag; ainda sem mais resolução (E5.2) |
| `waypoint` | pronto: banners viram marcadores automaticamente, feixe e etiqueta 3D |
| `history` | pronto: histórico por dia no servidor (presença, deltas por região, compactação dia → semana → mês) e criação do mapa histórico na mesa de cartografia |
| `night` | não iniciado (stub) |
| `death` | especificado no backlog, não iniciado |

## Como testar no jogo

```bat
gradlew.bat runClient --no-daemon
```

Num mundo novo, de preferência no modo criativo:

1. **Tinta**: crie um mapa (ele nasce em branco). Combine mapa + pena + saco de
   tinta na bancada; ande e veja o mapa desenhar em qualquer slot, com a barra de
   tinta descendo. Shift + clique direito com o mapa na mão finaliza.
2. **Minimapa**: com um mapa no inventário, o minimapa aparece no canto. `H`
   esconde, `=`/`-` dão zoom. Saia da área do mapa para ver a seta.
3. **Escalas**: na mesa de cartografia, papel + bússola leva um mapa de escala 4
   para a 5 (e lâmina de ametista para a 6).
4. **Waypoints**: coloque um banner com um mapa da área no inventário; o
   marcador aparece no mapa, no minimapa e como feixe no mundo.
5. **Mapa histórico**: desenhe com um mapa em pena e tinta, passe de dia
   (`/time add 24000`) e desenhe mais. Na mesa de cartografia, clique em
   "Histórico", coloque o mapa como molde, um mapa vazio, um relógio e sacos de
   tinta, escolha um dia na lista e clique em "Desenhar". O resultado é um mapa
   bloqueado, sem banners, chamado "Mapa histórico — Dia N".

Para o servidor dedicado: `gradlew.bat runServer --no-daemon` (é preciso aceitar
o EULA em `run/eula.txt`).

### Testes automáticos dentro do jogo

```bat
gradlew.bat runClientGameTest --no-daemon
```

Abre um cliente de verdade (com janela), cria mundos de teste e verifica tinta,
HUD, escalas, waypoints, histórico e o mapa histórico, inclusive depois de fechar
e reabrir o mundo. Leva uns 2 minutos e não faz parte do `build`. Os testes ficam
em `src/gametest` (mod `minimapmod-gametest`, fora do jar) e as screenshots em
`build/run/clientGameTest/screenshots/`.

## Configuração

Arquivo único `config/minimapmod.json`, criado com os padrões na primeira
execução (arquivo ausente ou inválido volta aos padrões):

```json
{
  "ink": { "pixelsPerInkSac": 4096 },
  "hud": { "corner": "TOP_RIGHT", "size": 128, "opacity": 1.0, "rotate": false, "circle": false, "showCoords": true, "showBiome": true },
  "scales": { "maxScale": 6 },
  "waypoint": { "maxRenderDistance": 1024, "hideWithin": 4 },
  "history": { "maxDiskMb": 512 }
}
```

## Licença

MIT — veja [LICENSE](LICENSE).
