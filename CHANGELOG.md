# Histórico de versões / Changelog

## v1.10.0
- Atualização pelo próprio app: verifica uma vez por dia se há versão nova, pergunta e instala por cima. Botão "Procurar atualização" nas Configurações. Depende do repositório público TVTV-releases.

## v1.9.6
- Mesmo app da v1.9.5, para confirmar que a atualização instala por cima.

## v1.9.5
- Assinatura fixa: a partir desta versão os novos APKs instalam por cima. Para instalar esta, desinstale a versão anterior uma única vez.

## v1.9.3
- Configurações: opção de buffer de vídeo (15, 30, 45 ou 60 s; padrão 30 s). Início da reprodução mais rápido (1,5 s de buffer) e recuperação de travadas em 4 s.
- Ordenação global (listas, busca e Configurações): A–Z, Z–A, mais recente e mais antigo. Ao abrir o app começa sempre em A–Z. Filmes e séries usam a data de inclusão do servidor (canais ao vivo não têm data).
- A categoria escolhida fica destacada e o cursor não pula mais sozinho para a lista de itens: use a seta para a direita para ir aos itens.

## v1.9.1
- Filmes que não iniciavam: indicador de carregamento, nova tentativa automática com outro identificador (VLC), decodificador de reserva, tempo de espera maior e mensagem de erro detalhada que não some sozinha.

## v1.9.0
- Novo botão EPG no topo (ao lado de TV ao vivo): lista os canais e mostra a programação do canal selecionado; OK abre o canal.

## v1.8.0
- Filmes favoritos saem automaticamente dos favoritos quando o vídeo chega ao fim (séries e canais não são afetados).

## v1.7.5
- Corrigido o fechamento do app ao focar/clicar numa temporada (troca de temporada durante o layout da lista).

## v1.7.4
- Se o app fechar por erro, na próxima abertura mostra o texto do erro (para diagnosticar o reinício ao segurar OK nos episódios).

## v1.7.3
- Botões de temporada: texto sempre visível (cor do texto corrigida) e cor de foco própria de cada tema.

## v1.7.2
- Títulos longos nas listas rolam de lado quando a linha está em foco e voltam ao normal ao sair.

## v1.7.1
- Categorias mostram a quantidade de itens entre parênteses.

## v1.7.0
- Séries com várias temporadas: botões de temporada no topo e, abaixo, só os episódios da temporada escolhida; cartaz no cabeçalho.

## v1.6.0
- Filmes e Séries em grade de cartazes (capas baixadas aos poucos, reduzidas e guardadas no aparelho). TV ao vivo continua em lista.

## v1.5.4
- Todos os elementos das telas com fundo opaco: evita a imagem fantasma duplicada ao rolar no Fire TV.

## v1.5.3
- Fonte das listas volta ao tamanho original (22sp) em TV e celular: fontes menores causavam imagem embaralhada no Fire TV Stick 4K.

## v1.5.2
- Configurações: "Diagnóstico gráfico" com 4 listas de teste para investigar o defeito visual no Fire TV Stick 4K.

## v1.5.1
- Corrige o fechamento do app ao abrir a lista (barra de rolagem da nova lista).

## v1.5.0
- Listas reescritas com RecyclerView (corrige texto duplicado/embaralhado no Fire TV).

## v1.4.4
- Listas: desenho por software nas telas de lista/login (corrige texto duplicado/embaralhado em TVs) e fonte da TV um pouco maior.

## v1.4.3
- Login: campos com fundo opaco e sem sugestões (corrige texto sobreposto ao digitar); ícone de olho para mostrar/ocultar a senha.

## v1.4.2
- Corrige o visual embaralhado/piscando na TV (seletores de cor agora criados no código).
- Aba selecionada no topo com preenchimento + contorno na cor do tema, em todos os 6 esquemas.
- Ao trocar de canal ao vivo (cima/baixo/esquerda/direita) o EPG aparece por ~4 s e some; tecla Menu abre a barra completa.
- Padrões: formato ao vivo MPEG-TS e ordem A–Z.

## v1.4.1
- Corrige o app que abria e fechava sozinho (crash na tela de login).

## v1.4
- Login salvo: a tela de login só aparece se a autenticação falhar.
- Dica "Segure o botão OK ... Favoritos".
- Cache de canais, filmes e séries; verificação de novidades 1x por semana.
- 6 esquemas de cores (Dark padrão, Light, Amoled, Ocean, Forest, Sunset).
- Fontes menores nas listas da TV; aba selecionada destacada.

## v1.3
- Busca global com ordem A–Z / Z–A; engrenagem de configurações (idioma EN/ES/PT-BR/KO/ZH/JA, HLS ou MPEG-TS).
- Barra inferior com controles (filmes/séries) e EPG (ao vivo); favoritos e continuar assistindo.

## v1.2
- Ícone do app, splash e banner do Fire TV; controles de filmes/séries; EPG nos canais ao vivo.

## v1.1
- Filmes e séries (VOD), interface 16:9 para TV.

## v1.0
- Primeira versão: player IPTV (Xtream Codes / M3U) com Media3 ExoPlayer, HLS e MPEG-TS.
