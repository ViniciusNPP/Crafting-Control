# Craftings control (Fabric, Minecraft 26.2) — v1.5.3

Crie e edite receitas da **mesa de trabalho** dentro do jogo, com uma interface visual, sem datapacks e **sem `/reload`**.

## Como abrir
* **Mod Menu** → Craftings control → Configurar (opcional: o mod funciona sem o Mod Menu).
* `/craftingscontrol open` — abre o editor de nova receita (alias: `/newcrafting open`).
* `/craftingscontrol open list` — abre a lista de receitas criadas.

## Editor
* Grade 3x3 → seta → quadrado de resultado. Entre eles, o botão **Posição fixa / Sem posição** (shaped / shapeless).
* Botões: **Limpar** (só habilita com algo na mesa), **Salvar** (precisa de ≥1 item na grade e 1 no resultado), **Deletar** (ao editar), **Voltar** (sai sem salvar).
* Campo de busca: itens (inclusive de mods) e tags (`#minecraft:planks`). Dois modos: **lista** e **tabela** (8 colunas; só o container rola).
* Selecionar: clique ou `Enter`. Inserir na grade: botão esquerdo ou `Enter`. Remover: botão direito, `Delete` ou `Backspace`.
* Resultado: inserir o mesmo item várias vezes aumenta a quantidade (limitada ao tamanho máximo do stack); remover diminui. O resultado só aceita itens.
* Teclado: `Tab` alterna busca → resultados → grade; setas navegam; digitar em qualquer lugar volta para a busca.
* Ao salvar abre o diálogo **Nome da receita** (campo já focado; `Enter` confirma, `Esc` cancela).

## Comandos (nível 2; em mundo singleplayer, qualquer um)
```
/craftingscontrol set [shaped|shapeless] a, b, c, d, e, f, g, h, i create <item> [quantidade] [nome]
/craftingscontrol list
/craftingscontrol remove <nome ou id>
/craftingscontrol apply
```
`a..i` são as 9 posições, linha por linha; use `null` para vazio e `#tag` para tags. Exemplo:
```
/craftingscontrol set minecraft:stone, minecraft:stone, null, minecraft:stone, minecraft:stone, null, minecraft:stone, minecraft:stone, null create minecraft:stone_bricks 4
```

## Como as receitas são aplicadas
As receitas ficam em `config/craftings_control/recipes.json` (globais, valem para todos os mundos). Ao salvar/apagar, o mod troca só o mapa de receitas do servidor
e reenvia os dados aos jogadores — **não relê os datapacks** (sem o travamento do `/reload`). Elas são reaplicadas sozinhas ao abrir o mundo e após um `/reload`.

* O editor e a lista só abrem dentro de um mundo (os itens só têm ícone e nome depois que um mundo é carregado); no menu inicial os botões do Mod Menu ficam desativados.
* Em servidor dedicado o mod precisa estar no servidor **e** no cliente. Editar exige OP nível 2.

## Limitações conhecidas (beta)
* As receitas do mod não aparecem no livro de receitas (a mesa de trabalho as reconhece normalmente). Com a gamerule `doLimitedCrafting` ligada elas não poderão ser usadas.
* Em um mundo aberto para LAN, os convidados também contam como "singleplayer" para a permissão.

## Build
`gradle build` (Java 25, Gradle 9.5.1). O .jar fica em `build/libs/`.

## Novidades da 1.1.0
- **Livro de receitas**: receitas criadas são desbloqueadas ao ter o "item principal" no inventário. Prioridade: escolhido em *Unlock recipe* (diálogo de nome) > item mais frequente > raridade > categoria do criativo.
- **Recipes list**: filtros All / Vanilla / Mod / Others. Receitas vanilla e de outros mods podem ser editadas (salvar cria uma receita do mod que substitui a original; apagar a do mod devolve a original). Linhas em vermelho = não editáveis.

## 1.1.1
- Correção: receitas do mod agora aparecem no livro de receitas (o mapa é trocado pelo `apply` oficial do jogo).
- Recipes list: campo de pesquisa por nome; barra de rolagem clicável/arrastável.
- Edição: quadrado do item principal com botão "voltar" (histórico até salvar).

## 1.1.2
- Correção definitiva do livro de receitas: após trocar o mapa, chama `finalizeRecipeLoading` para o jogo gerar os displays das receitas novas.

## 1.2.0 — Receitas pré-prontas
Geradas automaticamente a partir dos itens registrados (vanilla e mods que sigam os nomes padrão). Configuração em `config/craftings_control/presets.json` (`enabled`, `disabled`). Regras: recolor, slab_to_block, stairs_6, stair_to_block, pane_to_glass, clay, quartz, bricks, wool_string, piston, carpet_white, carpet_wool, wall_to_block, strip_log, strip_wood, dropper_dispenser, dispenser_dropper, melon, blue_ice, packed_ice, sticks_planks, door_planks, button_planks, buttons_4, trapdoor_planks, sign_planks, hanging_sign.
`strip_log` e `strip_wood` vêm desligadas (o machado seria consumido na bancada).

## 1.2.1
- **Recipes list**: as receitas pré-prontas agora aparecem na categoria *Mod* (sem lixeira). Editar uma delas cria uma receita que a substitui; apagar a sua devolve a pré-pronta. Receitas do jogo trocadas por uma pré-pronta (ex.: escadas 4 → 6) deixam de aparecer duplicadas.
- **Pausa**: Hub, editor e lista pausam o jogo (mundo singleplayer, não aberto para LAN) enquanto estão abertos.
- **Restaurar o original**: salvar uma receita que substitui outra (do jogo, de outro mod ou pré-pronta) com o mesmo crafting da original apaga a receita do mod, e ela volta à categoria de origem. O desenho com formato vale em qualquer posição da grade (e espelhado).
- Limpeza: código e imports sem uso removidos.
- **Stripped**: as regras `strip_log` e `strip_wood` agora vêm ligadas (o `presets.json` antigo é atualizado sozinho, versão 2). O machado volta da bancada, do inventário e do crafter com 1 de dano, respeitando Unbreaking, e não gasta no criativo.
- **Desligar pré-prontas**: na lista, cada pré-pronta tem um olho (aberto = ligada, fechado = desligada); desligada, a linha escurece e a receita original do jogo volta. Fica salvo em `disabled_recipes` no `presets.json`.
- **Recolorir**: as receitas de cor (concreto, pó, terracota, vidro, painel, vela, banner, harness e tapete branco) usam tags (`#minecraft:concrete` etc.) em vez de listar as 16 cores, então agora são editáveis.
- **Escadas com várias opções**: a pré-pronta de escadas (4 → 6) cujo ingrediente aceita blocos diferentes vira uma receita por bloco, cada uma editável.

## 1.3.0
- **Novos blocos**: fornalha, blast furnace, smoker, fogueira (normal e de almas, mesma receita) e smithing table. Cada um tem seu layout no editor; as fornalhas e a fogueira têm um campo de tempo de cozimento (em segundos, padrão do bloco).
- **Editor**: ao criar uma receita nova, o botão com o ícone do bloco (à direita do painel) escolhe o bloco. Ao editar, vale o bloco da receita.
- **Recipes list**: botão com o ícone do bloco à esquerda dos filtros (padrão: mesa de trabalho; "All" mostra todos).
- **Nome automático**: o campo de nome já vem com o nome do item resultado; se já existir (salvas ou do jogo), ganha " (n)" (a segunda é "(2)").
- **Grindstone**: receitas novas só do mod (o jogo não tem receitas para ela). Dois quadrados de entrada em qualquer ordem (ou só um) e um resultado. Vale no lugar de reparar/desencantar quando a combinação bate; os quadrados passam a aceitar os itens dessas receitas. Em servidor dedicado o cliente não conhece essas receitas (só o servidor), então o resultado aparece após a resposta do servidor.
- **Pré-prontas `split_cooking`**: receitas de fornalha/blast/smoker/fogueira com vários itens (ex.: ferramentas que viram pepita) viram uma receita por item, editáveis.
- **Editor**: campo de tempo agora tem fundo preto e borda cinza; a mensagem de erro aparece acima do painel.
- Pendente: fletching table (1.4.0).

## 1.3.1
- **Recipes list**: o botão do bloco não some mais quando a lista do bloco escolhido está vazia (ex.: depois de apagar a última receita da grindstone).
- **Grindstone**: receitas do mod aceitam mais de 1 unidade em cada quadrado e gastam só 1 de cada item por vez (o resto fica nos quadrados; shift+clique no resultado repete). Sem receita do mod, o comportamento do jogo (1 por quadrado) continua igual.

## 1.3.2
- **Pré-prontas novas**:
  - `raw_blocks`: bloco de ferro/cobre/ouro bruto → 9 lingotes na fornalha e na blast furnace, levando 9x o tempo do minério bruto.
  - `melt_ingots`: machado, picareta, pá, espada, enxada e lança de ferro/ouro/cobre rendem 1 lingote; bota e capacete 2; calça e armaduras de cavalo e nautilus 3; peitoral 4 (fornalha e blast furnace). Substitui as pepitas do jogo; a armadura de nautilus (que o jogo não derrete) ganha a receita do zero.
  - `horse_armor` / `nautilus_armor`: armaduras de cavalo (`I I / III / I I`) e de nautilus (`__I / III / III`) de ferro, ouro e cobre, se o jogo não tiver receita para elas.
  - `logs_chest` (8 toras em anel → 4 baús) e `logs_sticks` (2 toras em coluna → 16 gravetos), com a tag `#minecraft:logs`.
  - Grindstone, `grindstone_disenchant`: item encantado + livro → livro encantado com os encantamentos; o item perde os encantamentos e não é gasto, só o livro.
- **Grindstone no editor**: container maior; caixa seletora de consumir à esquerda de cada quadrado; campo expansor do modo à direita do resultado (repair, disenchant, craft); no desencantar, campo expansor sob a seta (all, top, down).
  - **repair**: o quadrado de cima só aceita itens com durabilidade (`#minecraft:enchantable/durability`); o resultado é o item de cima reparado e o item de cima é sempre levado.
  - **disenchant**: o de baixo é sempre um livro; o de cima é qualquer item encantado (vazio = qualquer). Maldições não passam para o livro. "top"/"down" seguem a ordem da lista de encantamentos do tooltip.
  - **craft**: qualquer item nos quadrados e qualquer resultado. Receitas da grindstone da versão anterior continuam valendo como craft que gasta os dois itens.
- `melt_ingots` também cobre diamante (devolve diamantes, mesmas quantidades) e netherite (sempre 1 fragmento de netherite).
- `horse_armor` e `nautilus_armor` também têm a versão de diamante (feita com diamantes).

## 1.3.3
- **Receitas não editáveis**: receitas de mesa do jogo com lista de itens num ingrediente agora são trocadas por uma versão editável.
  - Regra `tag_ingredients`: se a lista é uma tag conhecida (`#minecraft:wool`, `wool_carpets`, `beds`, `coals`, `copper`, `sands`, `harnesses`...), usa a tag.
  - Regra `split_ingredients`: nas demais (slabs de purpur, quartzo, arenito...), uma receita por item da lista.
  - Receitas com resultado com componentes (ex.: sopas suspeitas) continuam não editáveis.
- **Harness e outras cores**: as receitas antigas do jogo "item + tinta" que duplicavam as de recolorir deixam de aparecer.
- **Livro de receitas**: receitas que dão o mesmo item entram no mesmo grupo (um só campo, como o vidro), usando o item resultado como `group`.

## 1.4.0
- **Mesa de flecheiro (fletching table)**: clicar com o botão direito abre uma tela própria (agachado, abre a do jogo). Três quadrados em diagonal (topo, meio, baixo), seta e resultado.
  - Flecha: `[flint] [stick] [feather]` → 8 flechas.
  - Flecha espectral: `[glowstone] [flecha] [vazio]` → 1 flecha espectral.
  - Flecha com efeito: `[poção] [flecha] [vazio]` → 1 a 16 (normal), 32 (splash) ou 64 (lingering) flechas, gasta 1 poção e devolve o frasco.
  - Quadrados vazios mostram, em ciclo, os itens que cada receita aceita.
  - Receitas fixas nesta versão; o editor e a Recipes list ficam para a 1.4.1.
- **Caldeirão com água**: clicar com flechas com efeito ou espectrais as transforma em flechas normais, até 64 por carga de água. A contagem fica em memória (zera ao fechar o servidor).
- **Pré-pronta `arrow_cleaning`**: balde de água + 1 a 8 flechas especiais → mesma quantidade de flechas normais (a mesa de trabalho aceita no máximo 8 ingredientes além do balde).

## 1.4.1
- **Mesa de flecheiro editável**: novo bloco "Fletching table" no editor (mesma interface: 3 quadrados em diagonal, seta e resultado; todos aceitam qualquer item ou tag) e na Recipes list (último botão do seletor, abaixo da smithing table).
  - Cada receita gasta 1 de cada item e dá a quantidade escolhida do resultado. Os quadrados vazios precisam estar vazios na mesa.
  - Com `minecraft:tipped_arrow` no resultado aparece, à direita, o campo expansor da poção (ícone e nome; padrão `poison`; rolagem com a roda do mouse).
  - A flecha e a flecha espectral embutidas são editáveis. As três de flecha com efeito (poção normal, splash, lingering) aparecem na lista, não editáveis, e podem ser ligadas e desligadas com o olho.
  - Em servidor dedicado o cliente aceita qualquer item nos quadrados; quem valida é o servidor.
- **Receitas `arrow_cleaning`**: usam a tag `#minecraft:arrows` e agora são editáveis.
- **Caldeirão**: agachado, limpa 1 flecha por clique; em pé, a pilha inteira (até o limite de 64 por carga).

## 1.4.2
- **Poções nos quadrados de craft** (mesa de flecheiro): ao colocar uma poção (normal, splash, lingering ou `#c:potions`) em um quadrado de craft, aparece embaixo do painel um campo expansor de efeito (padrão `poison`), um por quadrado. A receita só vale com aquela poção.
- **Poção no resultado**: o campo ao lado do resultado também aparece quando o resultado é uma poção (ou `#c:potions`), além da flecha com efeito.
- **Barra de rolagem** do campo de poções: agora é uma faixa própria, separada das opções, e dá para clicar e arrastar. A lista abre para cima se não couber embaixo.
- O formato do campo `extra` da receita agora guarda uma poção por quadrado (`índice=poção;...`, resultado = 9). O formato antigo (só a poção do resultado) continua lido.

## 1.4.3
- **Flechas com efeito editáveis**: as três receitas embutidas (poção normal, splash e lingering) agora são receitas comuns, editáveis e com olho. Elas valem para qualquer poção com efeito, e a flecha sai com o mesmo efeito.
- **Campos de efeito**: o topo da lista tem "Automatic" (padrão) e "None".
  - Resultado automático = a poção do ingrediente (sem ingrediente de poção, sem efeito). Ingrediente automático = o efeito escolhido no resultado (resultado sem campo de poção ou "None" = poção sem efeito).
  - Os campos dos ingredientes ficam embaixo da seta, numerados 1 (topo), 2 (meio) e 3 (baixo).
- **Tooltip com efeito**: "Water bottle (regeneration)" nos quadrados do craft e no resultado.
- **Campos Min./Max.** (mesa de flecheiro e pedra de amolar em modo craft): a mesa faz N crafts de uma vez, sendo N a menor pilha entre os ingredientes que empilham (os que não empilham, como poções, gastam 1), limitado ao Máx.; abaixo do Mín. a receita não vale. Sai `quantidade do resultado × N`. Padrão 1 e 1 (igual a antes).
- Ainda sem Min./Max. na mesa de trabalho e na smithing table (precisam de mixins nos menus delas).

## 1.4.4
- **Min./Max. em todas as bancadas que escalam**: mesa de trabalho (e grade 2x2 do inventário), smithing table, pedra de amolar em modo craft e mesa de flecheiro. Na mesa de trabalho e na smithing table o resultado mostrado e o gasto dos ingredientes seguem a regra (N crafts = menor pilha dos ingredientes que empilham, de Min. a Max.).
  - Mixins novos: `CraftingMenuMixin` (resultado), `SmithingMenuMixin` (resultado e gasto) e `ResultSlotMixin` (gasto na mesa). Os de resultado são opcionais (`require = 0`).
  - O crafter não usa Min./Max.
- **Layout**: os campos Min./Max. ficam na parte de baixo do painel, centralizados com a seta, em todos os layouts. Tooltip: "Minimum and maximum craft of the recipe".
- **Pedra de amolar**: o texto dos campos expansores é cortado para caber; tooltips novos por opção (repair, disenchant, craft, all, top, down), também ao passar o mouse sobre as opções com o campo aberto.

## 1.4.5
- **Mesa de flecheiro (layout)**: os campos de efeito dos ingredientes ficam juntos (sem buracos) embaixo da seta, e a linha Min./Max. fica 10 px abaixo do último campo de efeito (ou dos quadrados, se não houver poção). O painel muda de altura conforme aparecem ou somem campos. O campo de efeito do resultado agora tem a mesma margem à direita que os quadrados têm à esquerda (14 px).
- **Limpar flechas**: as 8 receitas `arrow_cleaning` (1 a 8 flechas) viram uma só, com `#minecraft:arrows` e balde de água, Min. 1 e Max. 16 (id `arrow_cleaning/all`). Receitas pré-prontas agora podem ter Min./Max.

## 1.5.0
- **Painel de efeitos e encantamentos** (substitui os campos expansores de poção): em qualquer tela do editor, **ALT + clique** num item que aceita efeito (poção, splash, lingering, flecha com efeito) abre a lista de efeitos; **CTRL + clique** abre a de encantamentos. O painel tem busca, rolagem própria e botões de poção/livro para trocar de lista (desativados se o item não aceita).
  - Efeitos: só o efeito base com nível (I, II, III…) ou "(general)" (qualquer nível). Encantamentos: com nível ou "(general)"; vários por item. "None" no topo limpa.
  - Segurando ALT aparece o ícone de bolhas e segurando CTRL o de livro encantado no canto de baixo; o que foi escolhido aparece em cima à direita.
  - Segurando CTRL o tooltip lista os encantamentos; na Recipes list o resultado mostra "↓" e, com CTRL, "↑" e a lista.
- **CTRL + C + clique** num quadrado pega o item com efeito e encantamentos; clique esquerdo coloca nos outros quadrados (grade e resultado), direito solta.
- **Fletching table**: silhuetas cinza (só o contorno) que acompanham o que já está nos quadrados.
- Mesa de flecheiro e pedra de amolar (modo craft) exigem e entregam efeito/encantamentos. Nas demais bancadas o efeito/encantamento vale para o **resultado**; exigir isso num ingrediente de bancada do jogo fica para a próxima etapa.

## 1.5.1
- Tooltips com várias linhas (encantamentos em tópicos) desenhados pelo mod, sem o "LF" no texto.
- Recipes list: ingredientes e resultado mostram o ícone da poção escolhida (com o brilho dos encantamentos) e o nome "Potion of Strength II"; o tooltip do editor usa o mesmo nome.
- Ingredientes iguais só se agrupam na lista se tiverem o mesmo efeito e encantamentos.
- Silhuetas da fletching table: contorno completo e mais escuro.

## 1.5.2
- Corrige erro de compilação em CustomRecipe.ingredientGroups.

- Tooltip de várias linhas por cima de tudo; flecha com efeito sem efeito na busca e, em "automatic", com o ícone/nome da poção do craft (editor e lista); limpeza de código e textos não usados.

## 1.5.3
- Remove o comando `/newcrafting` (duplicava `/craftingscontrol`).
