# Minimap Mod

Mod Fabric para Minecraft 26.3 que transforma os mapas do jogo num minimapa no
estilo JourneyMap, mantendo o uso canônico: o minimapa só aparece enquanto o
jogador tem um mapa preenchido no inventário e mostra apenas o que o mapa já
registrou. Tinta e pena, escalas extras (com mais resolução), waypoints por
banner, mapa histórico, mapa noturno e local da morte são módulos independentes
sobre uma API compartilhada.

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
| `death` | comum + cliente | local da morte escrito nos mapas em desenho |

## Estado atual

Compila e passa nos 96 testes JUnit (`gradlew.bat build --no-daemon`). Os testes
automáticos dentro do jogo (veja abaixo) passam para todos os módulos, inclusive
um servidor dedicado com um cliente conectado pela rede. Ainda não houve teste com
dois jogadores ao mesmo tempo.

| Módulo | Estado |
| --- | --- |
| `ink` | pronto: mapa nasce em branco, pena + tinta, consumo, recarga automática, finalizar com shift + clique direito, barra e tooltip de tinta |
| `hud` | pronto: minimapa no canto, seleção do mapa, zoom, seta para o mapa mais próximo, moldura sépia e "Dia X" para mapa histórico |
| `scales` | pronto: escalas 5+ (padrão até 6) com papel + item raro por tag; mapas de escala 5 têm 256×256 pixels e de escala 6+ têm 512×512, com a visão geral vanilla 128×128 sempre válida |
| `waypoint` | pronto: banners viram marcadores automaticamente, feixe e etiqueta 3D, seta na borda do minimapa |
| `history` | pronto: histórico por dia no servidor (presença, deltas por região, compactação dia → semana → mês, repinturas) e criação do mapa histórico na mesa de cartografia, com botão "Voltar" |
| `night` | pronto: índice de luzes por dia, tinta brilhante em mapa finalizado ou histórico, render noturno na mão, no item frame e no minimapa |
| `death` | pronto: ponto de morte com os itens rastreados, marcador de caveira nos mapas em desenho, waypoint 3D e seta na borda |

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
   bloqueado, sem banners, chamado "Mapa histórico — Dia N". "Voltar" retorna à
   mesa.
6. **Mapa noturno**: coloque tochas, desenhe a área e finalize o mapa. Mapa
   finalizado (ou histórico) + saco de tinta brilhante na bancada = mapa
   noturno, com as luzes acesas no dia da finalização.
7. **Local da morte**: morra com um mapa em desenho da área no inventário. O
   mapa que caiu e qualquer outro mapa em desenho da região (de qualquer
   jogador) mostram a caveira "Morte de <jogador>", também como feixe no mundo.
   Quando todos os itens daquela morte saem do chão, o marcador some dos mapas em
   desenho; mapas já finalizados guardam o marcador.
8. **Mais resolução**: leve um mapa da escala 4 para a 5 e desenhe com pena e
   tinta; o mapa e o minimapa ficam com 256×256 pixels.

Para o servidor dedicado: `gradlew.bat runServer --no-daemon` (é preciso aceitar
o EULA do Minecraft em `run/eula.txt`).

### Testes automáticos dentro do jogo

```bat
gradlew.bat runClientGameTest --no-daemon
```

Abre um cliente de verdade (com janela), cria mundos de teste e verifica tinta,
HUD, escalas, waypoints, histórico, mapa histórico, mapa noturno, local da morte
e mais resolução, inclusive depois de fechar e reabrir o mundo. Leva uns 3
minutos e não faz parte do `build`.

O teste de servidor dedicado (`DedicatedServerClientGameTest`) só roda se o EULA
do Minecraft for aceito para a execução de teste:
`gradlew.bat runClientGameTest -Pminimapmod.acceptEula=true --no-daemon`. Sem a
propriedade, esse teste é pulado. Os testes ficam
em `src/gametest` (mod `minimapmod-gametest`, fora do jar) e as screenshots em
`build/run/clientGameTest/screenshots/`.

## Configuração

Arquivo único `config/minimapmod.json`, criado com os padrões na primeira
execução (arquivo ausente ou inválido volta aos padrões):

```json
{
  "ink": { "pixelsPerInkSac": 4096 },
  "hud": { "corner": "TOP_RIGHT", "size": 128, "opacity": 1.0, "rotate": false, "circle": false, "showCoords": true, "showBiome": true },
  "scales": { "maxScale": 6, "hiResEnabled": true, "resolutionByScale": { "5": 256, "6": 512, "7": 512 }, "clientTextureCacheSize": 16, "maxHiResBytesPerTick": 32768 },
  "waypoint": { "maxRenderDistance": 1024, "hideWithin": 4 },
  "history": { "maxDiskMb": 512 },
  "night": { "minLightLevel": 6 },
  "death": { "enabled": true, "forgetEndedAfterDays": 7 }
}
```

## Licença

MIT — veja [LICENSE](LICENSE).
