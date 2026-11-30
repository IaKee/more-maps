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
