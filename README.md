# Zona de Capa

Jogo Battle Royale 3D em **modo paisagem (landscape)** desenvolvido em Kotlin, Jetpack Compose e Google Filament 1.82.0, com mapa 3D customizado estilo Bermuda (`240m`).

## Recursos

- **Mapa 3D Estilo Free Fire (`bermuda_arena.glb` + `bermuda_data.json`)**: ilha tropical de `240m` com texturas PBR embutidas (grama, areia dourada, asfalto com faixa amarela, praça, concreto, tijolo, telhado, metal, madeira, pedra e oceano turquesa). Inclui **Torre do Relógio** central, **Galpão/Fábrica** com contêineres e caixotes, **6 casas de 2 andares**, **4 guaritas**, **ponte de pedra** e **vila tropical** com árvores e rochas.
- **Battle Royale contra 11 bots** com Safe Zone cilíndrica translúcida em 4 fases e radar ao vivo com estradas e pontos de referência.
- **Multiplayer Local (LAN / Hotspot)**: sala Wi-Fi ou roteador Hotspot sem internet com descoberta automática UDP e conexão por IP manual, suporte a até **4 jogadores reais + bots** (12 combatentes no total), código de sala, **ping ao vivo (ms)** e **placar em tempo real**.
- **Modo Treino de Capa** na praça da Torre do Relógio com 5 alvos móveis e bancada de armas.
- **Mira Adesiva e Puxada de Capa Avançada**: mira de 3 estados (branca = livre, âmbar = grudada no peito acompanhando inimigo em movimento, vermelha = travada na cabeça), puxada firme ao arrastar o botão de tiro para cima, recuo dinâmico, *bloom* de dispersão, *hitstop*, som metálico reforçado e **vibração háptica** diferenciada por arma e capa.
- **Arsenal 3D Dedicado e Efeitos**: modelos 3D exclusivos para **MP40**, **M1887**, **Desert Eagle** e **SCAR** presos à mão direita (`mixamorigRightHand`), com *muzzle flash*, **rastros 3D de bala**, **faíscas 3D de impacto** (dourado/vermelho/ciano no gel), animação de **recuo** e **recarga** na arma.
- **Animações Reparadas**: `Idle A` injetado no personagem `player_soldier.glb`, centralização de quadril (`mixamorigHips`) em todos os clipes e transição suave com *crossfade*.
- **Progressão, Nickname e Skins**: nickname personalizado editável no Lobby e na Sala LAN, níveis, XP, ouro, cofre de skins, alternância de mira adesiva e vibração nos Ajustes, além de **Parede de Gel (`gloo_wall.glb`)** e **Caixas de Loot (`dead_loot.glb`)**.

## Assets 3D no App

Gerados e organizados em `app/src/main/assets/models/`:
- `bermuda_arena.glb` e `bermuda_data.json` (mapa 3D e colisores sincronizados)
- `weapon_scar.glb`, `weapon_mp40.glb`, `weapon_m1887.glb`, `weapon_desert.glb`
- `muzzle_flash.glb`, `contact_shadow.glb`, `loot_ring.glb`, `safe_zone_ring.glb`
- `player_soldier.glb`, `player_rival.glb` (animações reparadas com `Idle A` e quadril centralizado)
- `gloo_wall.glb`, `dead_loot.glb`
