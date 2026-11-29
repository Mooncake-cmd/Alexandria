# Alexandria — projeto Android

**Versão:** 0.32.0  
**Pacote:** `com.alexandria.reader`  
**Plataforma:** Android 6.0 ou superior (API 23+)  
**Idioma da interface:** Português (Brasil)

> **Versão web em construção:** a pasta [`web/`](web) tem o Alexandria para navegador (computador), publicado em
> https://mooncake-cmd.github.io/Alexandria/. Plano e andamento: [`docs/PLANO-VERSAO-WEB.md`](docs/PLANO-VERSAO-WEB.md).

## O que esta versão contém

- Aplicativo Android nativo em Kotlin. A única biblioteca de terceiros no APK é a GramJS (MIT), em `assets/cloud`, usada só pela nuvem opcional do Telegram.
- Abas com ícones: livro (Biblioteca), caneta pena (Notas), ábaco (Estatísticas) e bússola (Ajustes).
- Ícone próprio (farol sobre livros), adaptativo e com versão monocromática para ícones temáticos (Android 13+).

### Biblioteca

- **Abrir com / Compartilhar**: o Alexandria aparece na lista ao abrir ou compartilhar PDF, EPUB, MOBI/AZW3, DJVU,
  CBZ/CBR e DOCX em outros apps (WhatsApp, Gmail, Arquivos, Drive…). O arquivo é copiado para o app (a permissão do
  outro app é temporária), entra na biblioteca e abre na hora. O mesmo livro (mesmo nome e tamanho) aberto de novo
  volta ao ponto onde parou, sem duplicar. TXT ficou de fora para o app não aparecer em qualquer arquivo de texto.
- **Liberar espaço de um livro concluído** (toque longo → "Liberar espaço (manter na Estante)"): o arquivo é apagado,
  mas capa, nome, datas, tempo, anotações e glossário ficam na Estante. Importar ou abrir o arquivo de novo traz o
  livro de volta ao mesmo lugar. O arquivo do celular só é apagado se o app tiver permissão de escrita nele (a
  importação pede essa permissão desde a 0.10.0; para livros importados antes, o app avisa para apagar pelo Arquivos).

- Importação de vários documentos de uma vez (Storage Access Framework), guardados no SQLite local.
- Cartões com **capa** (PDF, EPUB e CBZ), formato, progresso em texto e barra de progresso.
- **Lendo agora** e **Estante** (livros concluídos, recolhível), ordenados pelo que foi lido por último.
- **Estante de madeira**: os concluídos ficam em pé num móvel de madeira, com capa, lombada, páginas e sombra; na
  prateleira de cima, uma planta e um globo. Tocar num livro faz ele girar um pouco em 3D e abre; manter pressionado
  mostra as opções (com data de conclusão e tempo de leitura no topo). Cada prateleira com nome ganha uma **placa de
  latão**: tocar abre ou fecha a prateleira, manter pressionado renomeia. Livro sem capa ganha capa de couro com o título.
- **Trocar capa** (toque longo → "Trocar capa…"): escolha uma imagem da galeria; ela é cortada no centro na proporção
  de livro (2:3), endireitada se a foto estiver deitada, e guardada no app. "Restaurar capa original" volta à automática.
- **Prateleiras**: toque longo num livro → mover para prateleira; toque longo no nome da prateleira → renomear.
- Toque longo também permite marcar como concluído/não concluído e remover (apaga as anotações do livro).

### Leitores

| Formato | Como é exibido | Recursos |
|---|---|---|
| PDF | motor **EraPDF** (MuPDF, o mesmo do ReadEra) | **texto selecionável**, glossário sublinhado, busca, anotar trecho, zoom, ir para página |
| CBZ | imagens do ZIP em ordem natural (pág. 2 antes da 10) | os mesmos do PDF |
| CBR | RAR 4/5 pelo motor **EraComic** (ou como CBZ, se for ZIP disfarçado) | os mesmos do PDF |
| DJVU | motor **EraDjVu** (DjVuLibre) | os mesmos do PDF |
| EPUB 2 e 3 | WebView do sistema, capítulo por capítulo | sumário, busca, letra maior/menor, tema escuro, **notas de rodapé em janela** |
| MOBI, AZW, AZW3 | convertido em EPUB pelo motor **EraMOBI** (libmobi) na primeira leitura | os mesmos do EPUB |
| DOCX | texto com títulos, listas, negrito, itálico, sublinhado, tachado, tamanhos de letra, alinhamento e recuos; **imagens no tamanho do documento** (logos de cabeçalho lado a lado, rodapé desenhado no fim) e **tabelas** com colunas, células mescladas e bordas | busca, letra, tema escuro |
| TXT | blocos numa lista (fluido mesmo em arquivos grandes) | UTF-8/UTF-16/Windows-1252, busca, letra, tema escuro |

Em todos os formatos:

- **Modo de leitura** (menu ⋮), lembrado entre as leituras:
  - **Páginas**: uma página (ou uma tela de texto) por vez. **Toque duas vezes na borda direita** para avançar e na
    **esquerda** para voltar; deslizar não vira a página. Em PDF, DJVU e quadrinhos a página aparece **inteira** na
    tela; toque duplo no meio ou pinça dão zoom, e com zoom o dedo arrasta a página.
  - **Rolagem contínua**: o texto corre livremente; em PDF, DJVU e quadrinhos as páginas ficam uma embaixo da outra.
- **Zoom também na rolagem contínua**: pinça ou toque duplo ampliam a coluna de páginas; com zoom, o dedo arrasta para
  os lados e a rolagem vertical continua normal.
- **Régua de leitura** (menu ⋮): faixa sobre a linha lida. A alça fica escondida: **toque na régua** para ela aparecer
  à direita por 3 segundos e arraste-a (com o leitor de tela ligado, a alça fica sempre à vista). Espessura (1, 2 ou 3
  linhas), cor, opacidade e o que fazer fora da régua (normal, escurecer ou preto) ficam no Conforto visual.
- **Páginas com linhas inteiras** (modo páginas de EPUB, MOBI, TXT e DOCX): cada página termina na última linha que
  cabe inteira (a cortada fica coberta com a cor da página) e a próxima começa exatamente na linha seguinte, sem repetir
  nem pular. Título ou imagem que não cabe vai inteiro para a próxima página. Ao abrir, mudar a letra ou pular para
  uma anotação, a primeira linha também fica inteira no topo.
- **Apagar o tempo de um livro**: toque longo no livro → "Apagar tempo de leitura…", ou toque no livro em Estatísticas →
  "Mais tempo de leitura". O tempo dele é zerado e sai do total, do calendário e da sequência (o tempo de antes da 0.15,
  que não tem dia por livro, sai dos dias antigos na mesma proporção).
- **Tela limpa**: o livro abre ocupando a tela inteira, sem barras (nem as do sistema). **Um toque no meio** mostra a barra
  de cima e os controles de baixo; outro toque esconde. Toque duplo (virar página, zoom), toque num termo do glossário,
  na régua ou numa seleção não mexem nos controles. Prefere as barras sempre à vista? Menu ⋮ → "Controles sempre
  visíveis" (o livro fica entre as barras).
- **Bloquear movimento para os lados** (PDF, DJVU, quadrinhos): com os controles à vista, o botão **⟷ Bloquear** no
  canto de baixo à direita trava o arrastar para os lados; zoom (pinça e toque duplo) e o movimento para cima e para
  baixo continuam. A escolha vale para todos os livros até ser desligada.
- **Marcadores de página**: toque no **canto de cima, à direita** da página (um botão invisível) para marcá-la; aparece
  a fita azul e o aviso "Adicionado marcador…" com **MUDAR** para trocar o nome. Tocar de novo no canto desmarca. O
  botão **🔖** da barra de cima abre a lista: tocar num marcador leva à página dele; **⋮** edita o nome ou exclui. Ao
  escolher um marcador, a barra de baixo mostra **✕** (sair), **☰** (voltar à lista), "1 de 3" e as setas **‹ ›** para
  ir de um marcador a outro.
- **Notas de rodapé e links** (EPUB, MOBI): tocar no número de uma nota abre o texto dela numa **janela**, sem sair da
  página ("Ir para a nota" mostra no lugar). O toque não precisa ser exato: vale o link mais perto do dedo (até ~3 mm).
  Notas no fim do livro ou em arquivos fora da ordem de leitura também abrem. Outros links internos pulam direto, e o
  botão **↩ Voltar** leva de volta ao ponto de antes.
- **Modo foco** (menu ⋮ → "Modo foco (só o texto da régua)"): liga a régua e deixa **preto** tudo fora dela; só o texto
  sob a faixa fica visível. O mesmo menu desliga (volta a só escurecer).
- **Glossário do livro**: selecione uma palavra ou expressão ("Arrakis", "Casa Atreides") e toque em **"Definir termo"**.
  Nas próximas vezes em que ela aparecer no livro, fica **sublinhada**: um toque mostra a definição (com editar e remover).
  Vale sem diferenciar maiúsculas e acentos, só para palavras inteiras, e cada livro tem o seu glossário (menu ⋮ →
  "Glossário do livro"; todos aparecem também na aba Notas). Vale também no PDF. Em DJVU e quadrinhos o texto é
  imagem: dá para cadastrar termos pelo menu, mas não há sublinhado.
- **Nuvem pelo Telegram** (opcional, 0.20): os livros viajam entre o celular e o site pelas **Mensagens salvas da
  sua própria conta do Telegram**, e a posição de leitura vai junto. Ajustes → "Nuvem pelo Telegram" → "Entrar no
  Telegram": crie o seu **api_id** e **api_hash** em my.telegram.org ("API development tools"), cole no app com o
  telefone e digite o código que o Telegram manda (e a senha de duas etapas, se a conta tiver). Na biblioteca, toque
  longo num livro → "☁ Enviar para a nuvem (Telegram)"; o cartão ganha ☁. Em outro aparelho, a seção **"☁ Na nuvem"**
  lista os livros que ainda não estão nele: um toque baixa, coloca na biblioteca e abre (toque longo → apagar da
  nuvem). Cada livro é uma mensagem com a etiqueta `#alexandria_livro`; as posições ficam num arquivo
  `alexandria-posicoes.json` com a etiqueta `#alexandria_posicoes`. O livro é reconhecido pelo nome e tamanho (mesmo
  código no app e no site), e enviar de novo não duplica. Uma transferência por vez, e o app respeita as esperas que o
  Telegram pede.
  - **Grupo privado** (0.22): Ajustes → "Nuvem pelo Telegram" → "Usar um grupo privado…" leva a nuvem para um grupo,
    onde várias contas da pessoa (números diferentes) usam os mesmos livros e a mesma posição de leitura. Dá para criar o
    grupo pelo app, entrar com o link de convite (t.me/+…) ou escolher um grupo que já existe; "Trazer livros das
    Mensagens salvas" encaminha para o grupo só o que falta e junta as posições, sem apagar nada. Grupo, e não canal,
    porque num grupo todo membro pode enviar arquivos. A lista "Na nuvem" mostra quem enviou cada livro.
    No grupo (0.22.1), **qualquer arquivo de livro** conta, mesmo sem a marca: entram os livros mandados por contas que
    não usam o Alexandria e os encaminhados de outras conversas (encaminhar não deixa pôr legenda no arquivo).
  - **Marca escrita à mão** (nas Mensagens salvas): um arquivo de livro (PDF, EPUB, MOBI/AZW3, DJVU, CBZ, CBR, DOCX, TXT) mandado pelo próprio
    Telegram, com `#alexandria_livro` na legenda, também entra na nuvem; o código sai do nome e do tamanho do arquivo.
  - **Mensagens patrocinadas** (item 3.3 das regras: quem acessa conversas de canais deve mostrar os anúncios oficiais):
    na nuvem de um grupo, o app pede os anúncios ao abrir a lista (guardados por 5 minutos) e, se vier algum, mostra
    depois de todos os livros, com "Patrocinado"/"Recomendado", registra a visualização e o clique e pede confirmação
    antes de abrir endereços fora do Telegram, como manda core.telegram.org/api/sponsored-messages.
  - **Regras da API do Telegram**: cada pessoa usa o próprio api_id; o app avisa que usa a API do Telegram e não é um
    app oficial; não usa o logo nem "Telegram" no nome. O Telegram deixa contas que entram por apps não oficiais sob
    observação (core.telegram.org/api/obtaining_api_id) — use por sua conta e risco.
  - **Por dentro**: a conexão roda num WebView escondido, com o mesmo código do site (GramJS), gerado por
    `npm run build:android-cloud` na pasta `web/` para `app/src/main/assets/cloud`. O WebView só carrega as páginas do
    próprio app e só se conecta a `wss://*.web.telegram.org`. A sessão fica só no aparelho (backup do Android desligado).
- **Sincronizar só a posição pelo GitHub** (alternativa): os arquivos não viajam — carregue o mesmo livro nos dois.
  A posição vai num **gist secreto da sua conta do GitHub**, com um código no lugar do nome do livro.
  Ajustes → "Sincronizar a posição pelo GitHub": crie um token *fine-grained* no GitHub com a permissão de conta
  **Gists: Read and write** e cole no app e no site. Com o Telegram e o GitHub ligados, Ajustes mostra por onde a
  posição vai. Ao abrir um livro lido depois em outro aparelho, ele continua de lá (com "↩ Voltar"); ao sair do livro,
  e a cada 3 minutos de leitura, a posição é gravada. Sem nada configurado, nada é enviado. No site, token e sessão
  não vão para o backup.
- **Tempo de leitura**: o cronômetro aparece embaixo do título ao abrir o livro. Para quando o app sai da tela, e conta
  só o tempo de leitura de verdade:
  - **pelo seu ritmo**: o app aprende quanto tempo você costuma ficar em cada página daquele livro e pausa depois de
    3 vezes esse tempo sem toque (entre 1 e 5 minutos; antes de aprender, 5 minutos);
  - **sem a espera**: depois do último toque, só o tempo normal de uma página conta direto. O que passar disso só vale
    se você virar a página ou tocar antes da pausa; se a pausa chegar ou você fechar o livro, esse tempo sai;
  - **pausa manual**: toque no ⏱ para pausar; toque de novo, ou vire a página, para retomar.

  O total de cada livro aparece no cartão da biblioteca.
- **Limpar estatísticas** (aba Estatísticas): zera tempo de leitura e sequência, sem mexer em livros, progresso,
  Estante, anotações e glossário.
- **Sequência de dias**: um dia conta a partir de 5 minutos de leitura. A biblioteca mostra "🔥 N dias seguidos" e a aba
  Estatísticas mostra sequência atual, melhor sequência, tempo de hoje, tempo total, livros com mais tempo e um
  calendário do mês com os dias lidos.
- **Seleção de texto**: funciona em **PDF**, EPUB, MOBI, DOCX e TXT. No PDF: **toque longo** numa palavra a seleciona
  (continuar arrastando estende), as **alças azuis** ajustam o começo e o fim e a barra oferece Copiar, Definir termo e
  Anotar. Funciona nos dois modos de leitura. Em DJVU e quadrinhos a página é imagem; PDF escaneado (foto de papel)
  também não tem texto.
- **Conforto visual** (menu ⋮ ou Ajustes), com efeito ao vivo enquanto se ajusta:
  - **Cor da página**: Claro, Sépia, Cinza suave, Escuro suave e Escuro. Vale também para PDF, DJVU e quadrinhos: nos
    temas claros o papel ganha a cor escolhida; nos escuros a luminosidade é invertida mantendo o matiz das imagens.
  - **Luz e filtro**: brilho próprio do app (pode ficar abaixo do mínimo do sistema), luz quente e sobreposição colorida
    opcional (cor e opacidade).
  - **Tipografia** (EPUB, MOBI, DOCX, TXT): fonte (original, serifada, sem serifa ou Atkinson Hyperlegible), espaçamento
    entre linhas e entre letras, margens, largura máxima da linha (~55 a 75 caracteres) e alinhamento.

- **Progresso salvo** por documento.
- **Anotações**: selecione um trecho e toque em "Anotar" (EPUB, DOCX, TXT); em PDF e CBZ, use 📝 → "Anotar esta página". A lista de anotações do livro leva direto ao trecho.
- **Busca no livro** (🔍) que ignora maiúsculas e acentos ("acao" encontra "Ação"), com lista de resultados.
- Ao chegar no fim, aparece **🏁 Concluir livro**, que move o livro para a Estante.

### Atualização pelo próprio app (0.21)

- Uma vez por dia (ao abrir o app) o Alexandria consulta a última Release do GitHub do projeto. Havendo versão
  nova, mostra as novidades e o botão **Atualizar**: baixa o APK, confere que é o Alexandria, de versão mais nova e
  assinado com a mesma chave, e entrega ao instalador do Android, que pede a confirmação. Na primeira vez, o Android
  pede para permitir que o Alexandria instale apps ("Permitir desta fonte"). Biblioteca, notas e marcadores ficam.
- Ajustes → **Atualizações**: versão instalada, última verificação, ligar/desligar a verificação diária e
  "Procurar atualização agora".
- **Publicação**: `.github/workflows/release.yml` roda quando a versão em `app/build.gradle.kts` muda. Monta o APK com
  a chave oficial (segredo `ALEXANDRIA_KEYSTORE` do repositório, o `.keystore` em base64), confere a impressão digital
  da assinatura (SHA-256 `d382a64b…22ca41`) e publica a Release `vX.Y.Z` com o texto da seção da versão em
  [`NOVIDADES.md`](NOVIDADES.md). Sem o segredo, nada é publicado.
- **A chave de assinatura** não fica no repositório (`.chave/` e `*.keystore` estão no `.gitignore`). Perdê-la
  significa que versões novas não instalam por cima das antigas (seria preciso desinstalar e perder os dados).

### Abas (0.23)

- A Biblioteca tem uma fileira de abas no topo (no site, na barra lateral). A aba principal, **Livros**, sempre existe;
  o "＋" cria outras, de três tipos: **Livros** (biblioteca com leitor, como a principal), **Filmes** e **Cursos**.
  Segurar uma aba (ou o ⋯ ao lado do nome) mostra Renomear, **Grupo da nuvem** e Apagar.
- **Cada aba, um grupo**: a nuvem de cada aba é um grupo privado do Telegram, onde qualquer membro (mesmo sem o
  Alexandria) envia arquivos. A aba principal sem grupo usa as Mensagens salvas; as outras, sem grupo, ficam só no
  aparelho. O grupo escolhido antes das abas passou para a aba principal.
- **Livros por aba**: o que for importado (ou chegar por "Abrir com") entra na aba de livros aberta; "Mover para outra
  aba…" troca o livro de aba; apagar uma aba devolve os livros dela para a principal. A posição de leitura vai para o
  grupo da aba do livro. Notas e Estatísticas continuam juntando todas as abas.
- **Filmes e Cursos**: a aba lista os vídeos do grupo (enviados como vídeo ou como arquivo), com duração, tamanho e
  quem enviou. Próxima etapa: assistir offline, legendas `.srt` e busca.
- **Títulos pela legenda** (0.27): a primeira linha da legenda do Telegram é o título (sem mudar nada: emojis e
  marcações como `#F001` ficam); o resto é a descrição, recolhida na lista e no player. Sem legenda, o nome do arquivo
  limpo (sem extensão, `_` e `.` viram espaços, e o que vem depois do ano ou das etiquetas técnicas sai). A posição
  salva continua presa ao arquivo, então editar a legenda não perde o progresso.
- **Playlists pelos tópicos** (0.25): com os tópicos ativados no grupo, cada tópico é um **curso** (aba Cursos) ou uma
  **coleção** (aba Filmes); o "Geral" e os vídeos sem tópico ficam em "Vídeos soltos". Aulas em ordem pelo número no
  nome quando todas têm número (2 antes de 10; o 4 de ".mp4" não conta), senão pela ordem de envio. Com código no começo
  de todos os títulos (`#F001`), a ordem segue o código. Cada curso mostra
  aulas assistidas e Começar/Continuar (a primeira não assistida); nos cursos, a próxima aula começa sozinha em 5 s.
  "＋ Novo curso/coleção" cria o tópico (ativando os tópicos do grupo, se for o dono ou administrador); segurar
  (app) ou ⋯ (site) renomeia.
- **Streaming** (0.24): o vídeo toca enquanto baixa. O arquivo é lido em blocos de 512 KB (o que o Telegram entrega
  por pedido), com memória limitada e os próximos blocos pedidos antes. No celular, o player é o do próprio Android
  (MediaPlayer com uma fonte de dados que lê pelo motor da nuvem; nada é instalado a mais). No site, um service worker
  (`web/public/stream-sw.js`) atende os pedidos de trechos do `<video>` e a página busca os pedaços no Telegram.
  Formatos: o celular toca o que o Android do aparelho toca (MP4 e, em geral, MKV); o navegador toca bem MP4 H.264/AAC,
  e MKV com áudio AC3/DTS ou vídeo HEVC costuma falhar no computador.
- **Gestos do player no app** (0.28): toque mostra/esconde os controles; toque duplo no terço esquerdo volta 10 s, no
  direito avança 10 s, no meio pausa; arrastar para os lados anda no vídeo (a largura da tela vale 2 minutos), com aviso
  "+0:35 / 34:10". Enquanto a barra é arrastada (ou um salto não terminou), o tempo do vídeo não mexe nela; os saltos
  vão ao ponto exato (`SEEK_CLOSEST`, Android 8+). Regras em `VideoGestures` (testadas).
- **Continuar assistindo**: a posição de cada vídeo vai para o arquivo de posições do grupo da aba (o mesmo dos
  livros), a cada 15 s tocando, ao pausar, ao sair e no fim. A lista mostra "Continuar assistindo", "Parou em…" e
  "✓ Assistido" (perto do fim, sem contar os créditos).

### Sincronização da organização (0.26)

- Com o Telegram conectado (a mesma conta nos aparelhos), a organização da biblioteca fica igual em todos: abas
  (nome, tipo, grupo, ordem, apagadas), e de cada livro a aba, a prateleira e a Estante, além dos livros removidos.
- Fica num arquivo `alexandria-config.json` nas Mensagens salvas (etiqueta `#alexandria_config`); cada item leva a
  hora da última mudança e vale a mais recente (como a posição de leitura). Regras em `web/src/core/librarySync.ts`
  (site) e `LibrarySync.kt` (app), com os mesmos testes.
- Tempo real: o Telegram entrega a mensagem nova pela conexão que o Alexandria já mantém aberta, e o outro aparelho
  aplica em segundos. Com o Alexandria fechado, aplica ao abrir (e o site, também ao voltar para a janela).
- Na primeira sincronização o aparelho compara com o que já está na nuvem (a nuvem ganha), e numa aba com o mesmo
  peso nos dois lados a que tem grupo ganha (0.28.1). Ao abrir um livro, a posição é procurada no grupo da aba e nas
  Mensagens salvas, e vale a mais recente.
- Cada aparelho guarda o último documento combinado e a lista dos livros que tinha: o que sumiu daqui foi removido
  aqui (vai como remoção para os outros). Na primeira sincronização e para livros que acabaram de chegar (baixados da
  nuvem), vale a organização que já está na nuvem. O espelho não vai para o backup do site.
- **Ícone da nuvem** (0.29): no cabeçalho, ☁✓ (tudo enviado), ☁↑ (enviando) ou ☁! (erro), com a hora ou o erro ao
  tocar. Conta os envios em andamento (posições, organização, livros) e só mostra "enviado" quando todos terminam;
  some sem nuvem ligada. Site: `cloud/status.ts`; app: `CloudStatus.kt`.
- Fora da sincronização: o arquivo de cada livro (cada aparelho tem a sua cópia), "Liberar espaço", notas,
  marcadores, glossário e tempo de leitura.

### Notas, Estatísticas e Ajustes

- **Notas**: todas as anotações, agrupadas por livro; tocar abre o livro no trecho anotado.
- **Estatísticas**: livros na biblioteca, em leitura, concluídos, anotações e contagem por formato.
- **Ajustes**: versão, espaço usado pelas cópias em cache (com botão para liberar) e licenças de código aberto.

### Motores do OpenReadEra (0.5.0)

MOBI/AZW/AZW3, DJVU e CBR em RAR são lidos pelos motores **EraMOBI**, **EraDjVu** e **EraComic** do projeto de
código aberto [OpenReadEra](https://readera.org/book-reader/OpenReadEra), os mesmos que o ReadEra usa. Nada foi
copiado do APK do ReadEra (que é um app fechado): os motores são compilados aqui, a partir das fontes abertas, que
estão em `app/src/main/cpp/openreadera`.

- São **programas separados**, empacotados como `lib<motor>.so`. O app inicia o programa e conversa com ele por dois
  pipes nomeados, com o protocolo binário do OpenReadEra (`OreEngine.kt`). Nenhum código deles é ligado ao app.
- O APK tem ~14,5 MB (quatro motores × três arquiteturas: arm64-v8a, armeabi-v7a, x86_64; o EraPDF é o maior; as fontes Liberation somam ~2,4 MB). No aparelho só os motores da arquitetura dele são instalados.
- Licenças (AGPL-3.0, GPL-2.0 e outras) e obrigações ao distribuir o APK: veja [`TERCEIROS.md`](TERCEIROS.md).

### Origem dos novos recursos

Os recursos da 0.4.0 vieram da Biblioteca do site RPG Hardcore (HTML/JavaScript), **reescritos em Kotlin**. Nada do código web nem das bibliotecas JavaScript/WASM dele (pdf.js, epub.js, JSZip, mammoth, libarchive, mobi-parser, djvu-rs) entrou no app. O app usa só o que o Android já oferece (`PdfRenderer`, `java.util.zip`, `XmlPullParser`, `WebView`), então não há licenças de terceiros a acompanhar. Ficaram de fora, por serem do site e não da biblioteca: XP ao concluir, cartões SRS, limite diário de quadrinhos e backup.

## Limitações desta etapa

- MOBI/AZW3 com DRM não abre. A primeira abertura de um MOBI demora um pouco mais (conversão para EPUB).
- DJVU não tem busca nem seleção de texto nesta versão (o motor oferece; falta ligar à interface).
- PDFs que citam fontes sem embuti-las (Times New Roman, Arial, Courier New, comuns em arquivos do Word) são desenhados
  com as fontes **Liberation**, que vêm no app e têm as mesmas medidas; fontes de outras famílias não embutidas usam a
  mais parecida das três.
- PDF protegido por senha ainda não abre. PDF escaneado não tem texto (precisaria de reconhecimento de texto).
- A seleção no PDF fica dentro de uma página (não atravessa para a seguinte).
- Se o motor EraPDF não iniciar num aparelho, o PDF abre pelo renderizador do Android, sem seleção nem busca.
- EPUB com DRM não abre. O livro é exibido com o estilo de leitura do app (cores e margens); scripts do livro são bloqueados.
- Arquivos TXT acima de 8 MB são exibidos só até esse limite.
- EPUB, CBZ e DOCX são copiados para o cache do app na primeira leitura (acesso aleatório ao ZIP). Se o Android limpar o cache, a cópia é refeita.
- Os gestos do PDF/CBZ e a exibição do EPUB no WebView **só podem ser validados num aparelho real**: o simulador dos testes não renderiza PDF, imagens nem páginas web.
- Os motores foram testados de verdade, mas no Linux (veja Testes). Rodar no Android depende de o aparelho permitir executar os programas instalados com o app, o que o Android permite para arquivos `lib*.so` extraídos; ainda assim, **teste num aparelho real** antes de distribuir.

## Testes

Os testes rodam na JVM, sem emulador (115 no total):

- Lógica pura: `FormatsTest`, `TextDecodingTest`, `TextChunkerTest`, `ReadingStatusTest`, `BookHelpersTest` (ordem natural, busca sem acentos, caminhos em ZIP, preparo do HTML do EPUB, prateleiras, blocos do DOCX).
- `ZipFormatsTest` (Robolectric): EPUB 2 e 3 (capítulos, sumário, capa), DOCX (títulos com estilos em português, listas, estilos, tabelas, caixas de texto), CBZ.
- `LibraryDatabaseTest` (Robolectric): migrações 0.2 → 0.4 e 0.3 → 0.4 sem perda de dados, anotações, Estante e prateleiras.
- `TextReaderTest`, `ReaderFormatsTest` (Robolectric): abre TXT, DOCX e EPUB no leitor, salva e restaura posição, busca, CBR em RAR com erro claro.
- `LinePagerTest` e `ReadingModesTest`: página termina na linha inteira e a próxima começa na seguinte.
- `ReaderChromeTest` (Robolectric): tela limpa (toque mostra/esconde, toque duplo não), controles sempre visíveis sem cobrir o livro, bloqueio lateral com zoom.
- `MainActivityTest` (Robolectric): biblioteca com prateleiras e Estante de madeira (placas que abrem e fecham, troca de capa pela galeria), abas Notas, Estatísticas e Ajustes.
- `ShelfPreviewTest`: gera imagens da Estante quando `SHELF_PREVIEW` aponta para uma pasta com capas de exemplo (sem a variável, é pulado).
- `IncomingBooksTest`: migração para o banco v6, "Abrir com" e "Compartilhar" oferecidos para os formatos certos (e
  não para TXT), livro repetido reaproveitado, liberar espaço mantendo na Estante, livro arquivado voltando com
  anotações e glossário, limpar estatísticas.
- `PageTextModelTest`, `PdfTextTest`: texto do PDF por caractere com posição (EraPDF real, com acentos), toque longo
  selecionando palavras nos dois modos, termo do glossário tocado no PDF e busca sem acentos.
- `ReadingLogicTest`, `GlossaryAndTimeTest`: sequência de dias, cronômetro com pausa por inatividade e virada de dia,
  migração para o banco v5, glossário (palavras inteiras, sem acentos, HTML), termo sublinhado e tocado no TXT (com
  medida de texto real), termos marcados no EPUB, tempo salvo no livro e no dia, sequência na biblioteca e estatísticas.
- `ComfortMathTest`, `ComfortTest`: cores dos temas (papel sépia, escuro mantendo o matiz), brilho abaixo do mínimo,
  CSS do EPUB, fonte servida de dentro do app, tema/fonte/espaçamento no TXT, estilo da régua, painel e zoom na rolagem.
- `ReadingModesTest`, `PageTurnTest`: toque duplo nas bordas vira a página (DJVU pelo motor real e TXT), no meio dá
  zoom; rolagem contínua lista todas as páginas; página inteira na tela; régua de leitura.
- `OreEnginesTest` e parte do `ReaderFormatsTest`: os **motores de verdade**, compilados para Linux a partir das mesmas
  fontes (`app/src/test/native/build_host_engines.py`), conversam com o app pelo mesmo protocolo: MOBI vira EPUB legível
  (inclusive com compressão HUFF/CDIC), DJVU é desenhado com as cores certas, páginas de um CBR RAR5 saem idênticas às
  originais, e o leitor abre MOBI, DJVU e CBR. Precisam de python3, gcc, g++, make, nasm e zlib; sem eles (ex.: no
  Windows) esses testes são pulados, exceto no CI, onde são obrigatórios.

```
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Os relatórios ficam em `app/build/reports/`.

## Requisitos para compilar

- Android Studio compatível com Android Gradle Plugin 8.7.3.
- JDK 17 ou superior.
- Android SDK Platform 35.
- Android NDK 27.0.12077973 (o Android Studio oferece instalar; no terminal: `sdkmanager "ndk;27.0.12077973"`).
- O Gradle é baixado automaticamente pelo Gradle Wrapper (`gradlew`, versão 8.14.3).
- O NDK 27 não roda no Windows 7. Nesse caso, compile pelo GitHub Actions (abaixo).

## Como compilar

1. Abra a pasta do projeto no Android Studio.
2. Aguarde a sincronização do Gradle e a instalação dos componentes solicitados.
3. Execute `Build > Build Bundle(s) / APK(s) > Build APK(s)`, ou no terminal: `./gradlew assembleDebug` (no Windows, `gradlew.bat assembleDebug`).
4. O APK de depuração será gerado em `app/build/outputs/apk/debug/app-debug.apk`.

## Próximas etapas sugeridas

1. Testar em aparelho real: MOBI/AZW3, DJVU e CBR (motores), gestos do PDF/CBZ, EPUBs variados e arquivos do Google Drive.
2. Busca e seleção de texto no DJVU (o EraDjVu já oferece os comandos).
3. Exportar/importar backup da biblioteca e das anotações.
4. Ajustes: tema, tamanho de letra padrão, ordem da biblioteca.

## Licença

Alexandria (app e site) é software livre sob a **AGPL-3.0-or-later**: pode ser usado, estudado, modificado e
redistribuído, desde que o código-fonte acompanhe com a mesma licença. Texto completo em [`LICENSE`](LICENSE);
componentes de terceiros em [`TERCEIROS.md`](TERCEIROS.md).

## Ícone

Gerado por `art/gerar_icones.py` a partir de `art/icone-original.jpg` (requer Python com Pillow): o farol é recortado, separado do fundo creme e montado em todas as densidades. O nome "Alexandria" da arte original ficou de fora do ícone, porque fica ilegível no tamanho do ícone e o Android já mostra o nome do app embaixo dele.

## Privacidade

A aplicação não contém analytics nem anúncios. Os documentos são selecionados pelo usuário e seus identificadores são armazenados localmente no banco SQLite do aplicativo. A internet é usada para procurar atualizações (uma consulta por dia às Releases públicas do GitHub, que dá para desligar em Ajustes) e pelas funções opcionais (nuvem pelo Telegram e posição pelo GitHub); nenhum dado dos livros sai do aparelho sem elas. O leitor de EPUB e os motores continuam sem acesso à rede. O backup automático e a transferência entre aparelhos estão desligados (`allowBackup`, `fullBackupContent` e `dataExtractionRules`), porque as permissões de acesso aos arquivos não são restauradas em outro aparelho.

## Alternativa de compilação na nuvem (GitHub Actions)

O repositório inclui `.github/workflows/android.yml`. A cada pull request ou commit em `main`/`master` (ou manualmente, na aba **Actions**, em **Build Alexandria APK**), ele roda os testes, o lint e gera o APK. Ao concluir, baixe o artefato `Alexandria-debug-apk` na execução; os relatórios de testes e lint ficam no artefato `Alexandria-reports`. Isso permite compilar sem instalar Android Studio nem o NDK no Windows 7. O workflow instala o NDK e as ferramentas dos testes dos motores sozinho.
