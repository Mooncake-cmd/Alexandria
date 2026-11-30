# Novidades do Alexandria

Cada seção vira o texto da Release no GitHub e aparece no aviso de atualização do app.
A versão mais nova fica em cima.

## 0.34.0
- Interruptor rápido de tema: com os controles escondidos, um toque no canto de cima, à esquerda, alterna entre o tema atual e a Sépia (o outro tema pode ser trocado em Conforto visual → Cor da página → "Interruptor rápido"). No site, também com a tecla T. Também está no menu ⋮ ("Alternar tema").
- Cantos de baixo (invisíveis, com os controles escondidos): à esquerda liga e desliga a régua; à direita, o modo foco.
- Quadrinhos (CBZ/CBR) ficam com as cores originais nos temas escuros (antes as cores eram invertidas, como um negativo). PDF e DJVU continuam acompanhando o tema.
- Quadrinhos no modo rolagem: as páginas são desenhadas na largura da tela (antes podiam vir até o dobro, e as páginas à vista não cabiam juntas na memória e piscavam) e só a página que fica pronta é trocada na tela.
- Site: player de vídeo com os gestos do app: clique pausa, clique duplo à esquerda volta 10 s e à direita avança 10 s, arrastar para os lados avança ou volta (a largura vale 2 minutos).
- Site: no modo páginas, a roda do mouse rola o texto (sem virar a página); o espaço e as setas viram a página.

## 0.33.2
- Em Telegram → Configurações → Dispositivos, cada login do Alexandria agora diz de onde é: "Alexandria · celular (modelo do aparelho)", com a versão do Android e do app, e "Alexandria · computador (navegador no Windows)" para o site. O nome muda na próxima vez que o app ou o site se conectar; se algum continuar como "Alexandria Leitor", saia e entre de novo no Telegram por ele.

## 0.33.1
- Régua também na rolagem contínua: o texto rola como sempre, mas no limite (fim ou começo do capítulo) continuar puxando move a régua no sentido do texto, suave, junto com o dedo. No EPUB e no MOBI, passando do fim do capítulo, abre o próximo com a régua no topo (e, do começo para cima, o anterior). Ao voltar a rolar, a régua primeiro volta para onde estava e só depois o texto rola.
- Site: no modo páginas, a roda do mouse move a régua (e vira a página no fim, com a régua indo para o topo).

## 0.33.0
- Régua de leitura no modo página por página (EPUB, MOBI, TXT, DOCX, PDF, DJVU e quadrinhos): deslizar para cima ou para baixo em qualquer lugar da tela move a régua junto com o dedo, de forma contínua. Continuando a deslizar depois do fim da página, a página vira e a régua volta para o topo; subindo além do topo, volta para a página anterior com a régua embaixo. Funciona com e sem o modo foco. Deslizar para os lados e tocar continuam como antes; em PDF ampliado, o dedo arrasta a página.

## 0.32.0
- Sincronização de marcadores de página, anotações, tempo de leitura e sequência de dias (🔥) entre o celular e o computador, pela mesma conta do Telegram (como a organização da biblioteca).
  - Marcadores e anotações criados, renomeados, editados ou apagados num aparelho aparecem no outro, nos livros que estão nos dois.
  - O tempo de leitura soma: cada aparelho conta o próprio tempo, e as estatísticas, a sequência, o calendário e o tempo de cada livro mostram o total de todos.
  - "Limpar estatísticas" e "Apagar tempo de leitura" de um livro passam a valer em todos os aparelhos.
  - O tempo lido no computador vai para a nuvem no máximo a cada 5 minutos; no celular, ao voltar para a biblioteca.

## 0.31.0
- Sete cores de página novas, no app e no site: Dia (branco), Sépia, Sépia contrastada, Crepúsculo, Noite (preto com texto cinza), Noite contrastada (preto com branco) e Matrix (preto com verde). A Sépia que já existia passa a se chamar Sépia clara. Em PDF, DJVU e quadrinhos a página também muda de cor.
- Seis fontes novas: Alice, Comfortaa, Merriweather, Noto Serif, Roboto e Roboto Condensed (EPUB, MOBI, TXT e DOCX). Vêm com o app e o site, então funcionam sem internet e em qualquer computador. No livro: menu ⋮ → Conforto visual… → Cor da página / Fonte.
- Site: a fonte Atkinson Hyperlegible agora também vale no TXT e no DOCX.

## 0.30.1
- MOBI antigo dividido em capítulos no app, nas quebras de página do próprio livro (antes era um capítulo só). Os capítulos ganham o nome do título que abre cada um, e os botões "‹ Cap." e "Cap. ›" e o sumário passam a funcionar nesses livros. O site já dividia assim; agora app e site têm os mesmos capítulos, e a posição sincronizada cai no mesmo lugar.
- Na primeira vez que um MOBI antigo for aberto depois da atualização, ele é preparado de novo (alguns segundos) e pode abrir um pouco antes ou depois de onde você parou.

## 0.30.0
- MOBI como nos leitores de Kindle (e no ReadEra): parágrafos com recuo na primeira linha e sem espaço extra entre eles, letra com serifa quando o livro não escolhe outra, e os recuos e espaços que o próprio livro marca. Vale para os MOBI antigos (sem CSS), no app e no site.
- Texto justificado agora quebra as palavras com hífen, sem os buracos entre as palavras (EPUB e MOBI, no idioma do livro). Para justificar: no livro, menu ⋮ → Conforto visual… → Tipografia → Alinhamento → Justificado.

## 0.29.1
- Site: PDFs voltam a mostrar o texto no Chrome 109 (Windows 7). As páginas ficavam em branco porque a biblioteca de PDF usa um recurso que só existe a partir do Chrome 114; o site agora traz esse recurso. As capas que não tinham saído são geradas de novo.
- Quadrinhos .cbz que na verdade são RAR (comum em arquivos baixados): o formato agora é reconhecido pelo conteúdo do arquivo, não pela extensão. No site eles abrem (antes dava "Arquivo ZIP inválido") e, no app e no site, ganham miniatura.
- App: as páginas de quadrinhos não piscam mais no modo rolagem. Páginas com imagem menor que a tela eram redesenhadas sem parar.
- Site: a roda do mouse só rola, nunca troca de página ou capítulo. No modo páginas, vire pelas setas do teclado, pelos botões ou com clique duplo na borda. Ctrl + roda continua mudando a letra ou o zoom.

## 0.29.0
- Ícone discreto da nuvem no cabeçalho (app e site): ☁✓ quando as mudanças foram enviadas, ☁↑ enquanto envia e ☁! se não deu para enviar. Toque nele para ver a hora do último envio ou o erro. Vale para a posição de leitura (livros, filmes e cursos), a organização da biblioteca e os livros enviados para a nuvem.

## 0.28.1
- Corrige a posição de leitura que não passava do celular para o computador: na primeira sincronização, cada aparelho podia ficar com a aba Livros ligada a um lugar diferente (grupo num, Mensagens salvas no outro). Agora a aba com grupo vale nos dois, e os aparelhos refazem a primeira sincronização uma vez.
- Ao abrir um livro, a posição é procurada no grupo da aba e nas Mensagens salvas, e vale a mais recente.

## 0.28.0
- Player de filmes e cursos: a barra de tempo não pula mais enquanto você arrasta, e o vídeo vai para o ponto exato escolhido.
- Toque duplo: à esquerda volta 10 s, à direita avança 10 s, no meio pausa ou continua.
- Arrastar o dedo pela tela (para os lados) anda no vídeo com precisão: a largura da tela vale 2 minutos, e o aviso mostra quanto vai andar e para onde.
- O player segue a trava de rotação do celular.

## 0.27.0
- Filmes e cursos com o título da legenda do Telegram: a primeira linha da legenda vira o título (como está, com emojis e marcações como #F001) e o resto vira uma descrição, recolhida ("Descrição ▸"; no player, o botão ⓘ).
- Sem legenda, o título é o nome do arquivo limpo ("Tau.2018.1080p.WEB-DL.x264" vira "Tau (2018)").
- Nos cursos, se todas as aulas têm código no começo do título (#F001, #F002…), a ordem segue o código.

## 0.26.0
- Abas e organização iguais em todos os aparelhos (com a mesma conta do Telegram): criar, renomear e apagar abas, o grupo de cada aba, prateleiras, Estante e a aba de cada livro passam de um aparelho para o outro em segundos, com o Alexandria aberto nos dois (ou ao abrir).
- Remover um livro tira ele dos outros aparelhos também (o arquivo continua na nuvem, se estiver lá, para baixar de novo).
- Um livro baixado da nuvem já entra na aba e na prateleira em que estava no outro aparelho.

## 0.25.0
- Cursos e coleções pelos tópicos do grupo: na aba de Cursos, cada tópico é um curso, com as aulas em ordem (pelo número no nome, "Aula 2" antes de "Aula 10", ou pela ordem de envio), quantas você já assistiu e o botão Começar/Continuar. Na aba de Filmes, cada tópico é uma coleção.
- Nos cursos, a próxima aula começa sozinha depois de 5 segundos (dá para cancelar), e o player mostra "aula 2 de 12" e "Próxima ›".
- "＋ Novo curso" / "＋ Nova coleção" cria o tópico no grupo (e ativa os tópicos, se ainda não estiverem ativos). Segure um curso para renomear.

## 0.24.1
- Corrige o app fechando ao abrir para quem já tinha livros antes das abas (o banco de dados não recebia a coluna nova das abas).
- Se uma tela der erro, o app mostra o problema e o botão "Procurar atualização" em vez de fechar.

## 0.24.0
- Assistir nas abas de Filmes e Cursos: toque num vídeo e ele toca enquanto baixa do grupo (streaming), sem esperar o arquivo inteiro. Dá para pular para qualquer ponto.
- Continuar assistindo: o ponto onde você parou fica salvo no grupo da aba; ao abrir de novo (no celular ou no computador), o vídeo continua de lá, com a opção de voltar ao início. A lista mostra "Parou em…" e "✓ Assistido".
- No celular, o player gira com o aparelho e toca em tela cheia.

## 0.23.0
- Abas na tela inicial: além de Livros, crie abas de Livros, Filmes ou Cursos (o "＋" na fileira de abas). Cada aba pode ter o seu grupo privado do Telegram: toque em ⋯ ao lado do nome da aba → Grupo da nuvem.
- Abas de livros separam os livros (por exemplo, HQs à parte): o que você importa entra na aba aberta, e "Mover para outra aba" troca de lugar. A posição de leitura vai para o grupo da aba do livro.
- Abas de filmes e cursos já mostram os vídeos do grupo (nome, duração, tamanho, quem enviou). Assistir com streaming chega na próxima atualização.
- O grupo da nuvem agora é escolhido em cada aba (antes ficava em Ajustes); o grupo que você já usava passou para a aba Livros.

## 0.22.2
- Posição de leitura na nuvem do Telegram mais confiável: é gravada ao sair do livro mesmo quando a conexão demorou a responder na abertura; a posição recém-gravada é encontrada logo (sem esperar a busca do Telegram) e as dos outros livros não se perdem; um pedido sem resposta não trava mais a nuvem.
- Ajustes → Nuvem pelo Telegram mostra quando a posição foi gravada pela última vez, ou o erro, se não foi.

## 0.22.1
- No grupo da nuvem, qualquer arquivo de livro aparece em "Na nuvem", mesmo sem #alexandria_livro na legenda: livros mandados por contas que não usam o Alexandria e livros encaminhados de outras conversas também entram. Nas Mensagens salvas, a marca continua sendo necessária.

## 0.22.0
- Nuvem num grupo privado do Telegram: várias contas suas usam os mesmos livros e a mesma posição de leitura. Em Ajustes → Nuvem pelo Telegram → "Usar um grupo privado…": crie o grupo, entre com o link de convite ou escolha um grupo que você já tem.
- "Trazer livros das Mensagens salvas" copia para o grupo os livros e posições que já estavam na nuvem.
- Livros mandados pelo próprio Telegram também entram na nuvem quando a legenda tem #alexandria_livro.
- Na lista "Na nuvem" de um grupo aparece quem enviou cada livro.

## 0.21.1
- Primeira versão entregue pela atualização do próprio app. Se você está lendo isto no aviso do Alexandria, a atualização automática está funcionando.

## 0.21.0
- Atualização pelo próprio app: uma vez por dia o Alexandria procura versão nova (dá para desligar em Ajustes → Atualizações), baixa e abre o instalador do Android.
- Ajustes → Atualizações: versão instalada, última verificação e o botão "Procurar atualização agora".

## 0.20.1
- Corrige o envio para a nuvem de livros acima de 20 MB.

## 0.20.0
- Nuvem pelo Telegram: livros e posição de leitura viajam pelas suas Mensagens salvas.
