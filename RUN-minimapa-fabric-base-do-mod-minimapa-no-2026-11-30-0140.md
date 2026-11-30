# Run — Mod de minimapa Fabric: implementação inicial

- **Início:** 2026-11-30 01:40 (horário local)
- **Pausa:** 2026-11-30 ~09:40 (horário local), a pedido do usuário
- **Identidade dos commits:** conta IaKee, git pelo WSL
- **Pesos Claude:Codex:Antigravity:** 10 : 35 : 55
- **Piso de quota:** Claude com pelo menos 65% livres da quota semanal
- **Duração pretendida:** pelo menos 2 h

## Demanda (nas palavras do usuário)

> Usando o Fabric, eu quero fazer um mod de minimapa para o Mine estilo Journey Map. […] Enquanto o jogador tem um mapa no inventário dele, ele vai conseguir ver o minimapa ali no cantinho da tela dele. E ao invés de marcar os waypoints usando uma tecla, que nem no Journey, ele vai pegar um banner, vai poder dar um nome para esse banner e poder colocar. […] Só que os mapas do Mine são extremamente limitados quanto à distância. Então preciso que o mod também expanda o limite máximo, né, aumentando o custo dos mapas […]
>
> Usando uma mesa de cartografia o jogador deve poder também desenhar um mapa do mundo com a visão de qualquer data (um mapa-histórico) desde que ele tenha ficado online no servidor durante aquela data (suporta somente os pontos explorados).
>
> O backlog não deve ser commitado. […] Inicie a implementação do mod com a distribuição 10 35 55, trabalhando por pelo menos 2h (teto Claude em 65% livres).

A especificação detalhada (34 decisões) está no `BACKLOG.md` local, que não é versionado. Todas as tasks receberam o mesmo contrato técnico:
- Fabric 26.3, Loader 0.20.1, Fabric API 0.167.0+26.3;
- nomes oficiais da Mojang;
- mod id `minimapmod`, pacote `io.github.iakee.minimapmod`;
- um pacote e um mixin config por módulo.

## Tasks

| Task | O que faz | Ferramenta preferida | Por quê | Depende de |
|---|---|---|---|---|
| T1 | Esqueleto do mod Fabric 26.3 + pacote `api` (componentes, eventos, config, stubs, mixin configs) | Codex | Setup com rede e build que costuma precisar de depuração | — |
| T10 | Design: mais resolução nas escalas novas (`docs/design/high-res-maps.md`) | Codex | Análise de código vanilla e arquitetura | — |
| T2 | Módulo `ink`: pena e tinta | Codex | Invariantes de estado e mixins no núcleo do mapa | T1 |
| T3 | Módulo `hud`: minimapa no canto da tela | Antigravity | Interface/render, peso maior | T1 |
| T4 | Módulo `scales`: escalas 5+ e mesa de cartografia | Antigravity | Sem sinal forte, segue os pesos | T1 |
| T5 | Módulo `waypoint`: banners no mapa e no mundo 3D | Antigravity | Sem sinal forte, segue os pesos | T1 |
| T6 | Módulo `history`: motor de histórico (servidor) | Codex | Persistência e concorrência (risco alto) | T1 |
| T7 | Mapa histórico: tela e criação | Antigravity | Interface | T6, T4 |
| T8 | Módulo `night`: mapa noturno | Antigravity | Sem sinal forte, segue os pesos | T2, T6 |
| T9 | Integração final: traduções, ligações, README | Claude | Revisão e fechamento | todas |

## Critérios de aceite

- Cada task: `gradlew.bat build --no-daemon` passa (compila e roda os testes JUnit), e os critérios próprios da task são cumpridos.
- Final: build completo passa na branch da run.

## Resultado

Pausada a pedido do usuário com 6 de 10 tasks entregues. Cada entrega passou no build com os testes JUnit. Nenhum módulo foi testado dentro do jogo.

| Task | Resultado | Feita por | Tentativas |
|---|---|---|---|
| T1 | Entregue | Antigravity (continuou o esqueleto que o Codex deixou quando ficou sem quota) | 2 |
| T10 | Entregue | Antigravity | 4 |
| T2 | Entregue | Codex | 1 |
| T3 | Entregue | Antigravity | 1 |
| T4 | Entregue | Antigravity | 1 |
| T5 | Entregue | Claude (continuou o trabalho parcial do Codex e do Antigravity) | 5 |
| T6 | Pendente: checkpoint quase completo, ainda sem build verde | Claude e Codex | 4 |
| T7 | Pendente: não começou (depende da T6) | — | 0 |
| T8 | Pendente: não começou (depende da T6) | — | 0 |
| T9 | Pendente: não começou (depende de todas) | — | 0 |

### O que atrapalhou

- **Quota:**
  - o Codex ficou sem a janela de 5 h duas vezes;
  - a quota semanal do Antigravity zerou no meio da run (volta em 2026-12-03);
  - o piso de 65% do Claude impediu passar a T6 para ele.
- **Builds no Codex:** em ambiente isolado, o Loom falha com `AccessDeniedException` no `minecraft-server.jar`. Duas tentativas foram encerradas por gravar arquivos de teste temporários fora da pasta de trabalho. Nada no projeto foi afetado.
- **Cache do Git:** os commits feitos pelo WSL deixavam o cache do índice do Git do Windows desatualizado. Isso foi resolvido com `git update-index --refresh` após cada commit.

### Pendências

A lista completa está na seção 9 do `BACKLOG.md`, junto com as traduções a consolidar na T9. O checkpoint da T6 e os briefs das tasks restantes ficam numa pasta local `pendencias/`, que não é versionada.
