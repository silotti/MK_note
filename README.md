# MK_note — Bloco de notas em Java (leitor/editor de `.md`)

Clone do **Bloco de notas do Windows** feito em Java Swing. Abre arquivos `.md`
(ou qualquer texto) e exibe o conteúdo cru, como o Bloco de notas faz — com um botão
**"Ver formatado"** que mostra o Markdown renderizado quando você quiser.

A entrega é um **único arquivo executável**: `BlocoDeNotas.jar`.
O código-fonte também é **um único arquivo**: `MK_note.java`, que contém a aplicação inteira.

## Executar

```bat
java -jar BlocoDeNotas.jar
java -jar BlocoDeNotas.jar exemplo.md
run.bat                       :: mesmo efeito, via javaw (sem console)
run.bat exemplo.md

java MK_note.java             :: roda direto do fonte, sem compilar (Java 11+)
java MK_note.java exemplo.md
```

- Duplo clique no `.jar` funciona quando o Windows tem `.jar` associado ao Java
  (caso contrário, use `run.bat`).
- Requisito: **Java 17 ou superior** (o jar é compilado com `--release 17`).
- Também é possível arrastar um arquivo `.md` e soltá-lo sobre a janela aberta.

## Ver texto formatado

A **chave de seleção "Ver formatado"** fica na barra de menus, **ao lado de *Ajuda***
(também em *Exibir → Ver texto formatado*, atalho **Ctrl+Shift+P**):

- Alterna entre o **texto puro editável** (comportamento do Bloco de notas) e a
  **visualização formatada** (somente leitura) do Markdown.
- A escolha é **memorizada** (`java.util.prefs`): na próxima abertura do programa — e ao
  abrir outro arquivo — o MK_note volta no mesmo modo em que você deixou.
- Enquanto a visualização está ativa, a edição fica bloqueada; desmarque a chave para voltar.
- A visualização se atualiza quando você abre outro arquivo, altera o texto
  (desfazer/refazer, substituir tudo) ou muda o zoom/tamanho da fonte. A fonte do texto
  renderizado acompanha o zoom, ficando em 3/4 do tamanho da fonte do editor.
- O renderizador é próprio (`MarkdownRenderer`), sem dependências: títulos ATX e setext,
  listas com aninhamento, citações, blocos de código cercados, tabelas, negrito/itálico/riscado,
  código em linha, links, imagens e réguas horizontais.
- Links `http/https/mailto` abrem no navegador padrão ao serem clicados; imagens com
  caminho relativo são resolvidas a partir da pasta do arquivo aberto.
- Limites: o motor HTML do Swing implementa HTML 3.2 (sem CSS moderno, sem numeração
  automática de sumário) e documentos acima de 400 mil caracteres não são renderizados.

## Instalador (usar como padrão para abrir `.md`)

```bat
build-instalador.bat                      :: gera Instalador-MK_note.exe na raiz do projeto
Instalador-MK_note.exe /dry-run           :: simula tudo, sem alterar nada
Instalador-MK_note.exe                    :: instala (por usuário, sem admin)
Instalador-MK_note.exe /set-default       :: abre o seletor oficial do Windows
Instalador-MK_note.exe /uninstall         :: desinstala
```

`/set-default` **não escreve nada no registro**: ele só abre o seletor oficial do Windows
(o mesmo do duplo clique) e, no final, lê o `UserChoice` para dizer se o `.md` já aponta
para o MK_note. Quem grava a escolha é o próprio Windows, quando você marca
"*Sempre usar este aplicativo para abrir arquivos .md*".

`Instalador-MK_note.exe` (na raiz do projeto) é um **único .exe** com o app embutido. Ele:

1. copia `MK_note.exe` (launcher nativo), `BlocoDeNotas.jar`, o ícone e um `exemplo.md`
   para `%LOCALAPPDATA%\Programs\MK_note` — **sem administrador**;
2. registra em `HKEY_CURRENT_USER`: ProgID `MK_note.md`, `.md\OpenWithProgids`,
   `Applications\MK_note.exe` (FriendlyAppName/SupportedTypes),
   `Capabilities` + `RegisteredApplications` e a entrada de desinstalação
   (aparece em *Configurações → Aplicativos*);
3. cria atalho no Menu Iniciar;
4. abre o seletor oficial do Windows para você confirmar o MK_note como padrão.

### Por que a confirmação é manual (importante)

O Windows 10/11 guarda o app padrão em `HKCU\...\Explorer\FileExts\.md\UserChoice`
**com um hash**. Nenhum instalador consegue alterar isso silenciosamente — é proteção
contra sequestro de associação. Neste PC o `.md` está hoje com `Tinta.MarkdownFile`.

Então o instalador registra o app e abre o diálogo **"Como você deseja abrir?"**:
escolha **MK_note** e marque **"Sempre usar este aplicativo para abrir arquivos .md"**.
Alternativa manual: *Configurações → Aplicativos → Aplicativos padrão →
Escolher aplicativos padrão por tipo de arquivo → `.md` → MK_note*.

O launcher `MK_note.exe` procura o Java em `java.txt` (gravado pelo instalador),
`JAVA_HOME`, `javapath`, `PATH` e `C:\Program Files\Java\jdk-*` — se não achar,
mostra uma mensagem clara em vez de falhar em silêncio.

## Recompilar (opcional)

```bat
build.bat
```

`build.bat` compila `MK_note.java` em `build\classes` e regera `BlocoDeNotas.jar`
(detecta a ferramenta `jar` no PATH, no `JAVA_HOME` ou em `C:\Program Files\Java\jdk-*`).

Manualmente:

```bat
javac --release 17 -encoding UTF-8 -d build\classes MK_note.java
jar --create --file BlocoDeNotas.jar --main-class MK_note -C build\classes .
```

### Por que não um `.exe` de arquivo único

No JDK atual não há como produzir isso:

- `jpackage --type app-image` gera uma **pasta** (`.exe` + runtime embutido), não um arquivo.
- `jpackage --type exe` gera um **instalador**, e exige o WiX Toolset (não instalado).
- Um `.exe` autocontido exigiria **GraalVM native-image + workload "Desenvolvimento para
  desktop com C++"** do Visual Studio. Nesta máquina o VS 2022 está sem o compilador MSVC
  (`VC\Tools\MSVC` ausente) e `C:` tem apenas 0,2 GB livres — inviável no momento.

### Atualizar a versão instalada

`build.bat` **não instala nada**: ele apenas compila `MK_note.java` e gera
`BlocoDeNotas.jar` na pasta do projeto. Quem atualiza a cópia usada pelo `.md`
(em `%LOCALAPPDATA%\Programs\MK_note`) é o instalador — que embute uma **cópia** do jar
no momento em que é compilado. Depois de editar `MK_note.java`:

```bat
build-instalador.bat                  :: recompila o app e reembute o jar no instalador
Instalador-MK_note.exe
```

Feche antes as janelas do MK_note: se o `BlocoDeNotas.jar` estiver em uso, o instalador
avisa e **cancela sem alterar nada** (proteção para não perder texto não salvo).

Para conferir se a cópia instalada é o build atual, compare os bytes da classe
(e não o hash do jar, que muda só por causa dos timestamps):

```powershell
Add-Type -AssemblyName System.IO.Compression.FileSystem
# o MK_note.class extraído dos dois jars deve ser idêntico
```

### Ícone

O ícone é gerado por `installer/GerarIcone.cs` (compilado no `build-instalador.bat`) e
produz um `.ico` **multi-tamanho válido** — 16, 24, 32, 48 e 64 px em DIB 32bpp e
128/256 px em PNG. A arte é a **folha branca com borda e linhas azuis** (a original,
escolhida pelo usuário), desenhada nativamente em cada tamanho — assim fica nítida no
Explorer, no Menu Iniciar e na barra de tarefas.

Depois de trocar o ícone, o Explorer pode continuar mostrando o anterior (cache do shell).
Para forçar:

```powershell
# avisa o Windows que as associações mudaram (não fecha nada)
Add-Type -Namespace Win32 -Name Shell32 -MemberDefinition `
  '[DllImport("shell32.dll")] public static extern void SHChangeNotify(int e, int f, IntPtr a, IntPtr b);'
[Win32.Shell32]::SHChangeNotify(0x08000000, 0, [IntPtr]::Zero, [IntPtr]::Zero)
```

`ie4uinit.exe -show` / `-ClearIconCache` nem sempre bastam; reiniciar o Explorer ou o PC
sempre resolve.

## O que foi replicado do Bloco de notas

| Recurso | Detalhe |
| --- | --- |
| Menus | Arquivo, Editar, Formatar, Exibir, Ajuda (com os mesmos itens), em barra branca com filete de 2 px embaixo |
| Título | `nome.md - MK_note`, com `*` na frente quando há alterações não salvas |
| Barra de status | campos separados por linha: `Ln 1, Col 1`, zoom, fim de linha (`Windows (CRLF)`) e codificação |
| Arquivo | Novo, Abrir, Salvar, Salvar como (acrescenta `.md` se não houver extensão) |
| Codificação | UTF-8, UTF-8 com BOM, ANSI (Windows-1252), UTF-16 LE/BE — detectada na leitura e preservada ao salvar |
| Editar | Desfazer, Refazer, Recortar, Copiar, Colar, Excluir, Localizar, Localizar próxima, Substituir, Ir para, Selecionar tudo, Hora/data |
| Formatar | Quebra automática de linha (desligada por padrão; a barra horizontal aparece quando o texto não cabe) e Fonte (família/estilo/tamanho com prévia `AaBbYyZz`) |
| Exibir | Zoom de 10% a 500% em passos de 10%, ver texto formatado e barra de status opcional |
| Caracteres sem glifo | emoji (`🔐`, `😀`) e símbolos que a fonte do editor não possui são desenhados com uma fonte de reserva (Segoe UI Emoji / Symbol) — o editor usa o layout simples do Swing, sem reordenação de texto RTL |
| Comportamentos | Confirmação ao fechar/abrir com alterações pendentes, recusa de arquivo binário, limite de 128 MB |

### Atalhos

`Ctrl+N` novo · `Ctrl+O` abrir · `Ctrl+S` salvar · `Ctrl+Shift+S` salvar como ·
`Ctrl+Z` desfazer · `Ctrl+Y` refazer · `Ctrl+X/C/V` recortar/copiar/colar ·
`Ctrl+F` localizar · `F3` localizar próxima · `Ctrl+H` substituir · `Ctrl+G` ir para ·
`Ctrl+A` selecionar tudo · `F5` hora/data · `Ctrl+Shift+P` ver formatado ·
`Ctrl+=` / `Ctrl+-` / `Ctrl+0` zoom · `Ctrl+roda do mouse` zoom

## Estrutura

```
BlocoDeNotas.jar                    arquivo executável único (entrega)
Instalador-MK_note.exe              instalador único: app + launcher + ícone embutidos
build.bat / run.bat                 compilar+e-montar o jar / abrir o jar
build-instalador.bat                gera Instalador-MK_note.exe (raiz do projeto)
installer/MK_note.cs                launcher nativo MK_note.exe (C#, csc)
installer/Instalador.cs             instalador/desinstalador (C#)
installer/gerar-icone.ps1           gera mk_note.ico
MK_note.java                        FONTE ÚNICO: MK_note (main), NotepadFrame,
                                    FallbackTextArea, TextFile, MarkdownRenderer,
                                    FindReplaceDialog e FontDialog
test/mk/note/TextFileCheck.java     verificação headless de I/O + desfazer (45)
test/mk/note/MarkdownCheck.java     verificação headless do renderizador (30)
test/mk/note/UiCheck.java           verificação da janela: Ver formatado, roda do mouse e
                                    emoji desenhado com fonte de reserva (24)
exemplo.md                          arquivo de teste com acentos e Markdown
```

## Verificações

```bat
build.bat                                            :: compila MK_note.java e monta o jar
javac --release 17 -encoding UTF-8 -cp build\classes -d build\test-classes test\mk\note\*.java
java -Djava.awt.headless=true -cp "build\classes;build\test-classes" TextFileCheck
java -Djava.awt.headless=true -cp "build\classes;build\test-classes" MarkdownCheck
java -cp "build\classes;build\test-classes" UiCheck     :: abre uma janela e fecha
```

- `TextFileCheck` (45): ida-e-volta de UTF-8/BOM/ANSI/UTF-16 LE/BE, CRLF/LF/CR, recusa de
  binário e desfazer/refazer. Passando caminhos como argumento, inspeciona arquivos:
  `java -cp "build\classes;build\test-classes" TextFileCheck exemplo.md`
- `MarkdownCheck` (30): blocos e trechos em linha do renderizador, escapes de HTML e o
  parser HTML do Swing interpretando o documento gerado.
- `UiCheck` (24): abre a janela, carrega `exemplo.md`, clica na chave "Ver formatado" e
  confere conteúdo renderizado, acentuação, bloqueio de edição e retorno ao modo texto;
  também gira a roda do mouse (para baixo, para cima e com `Ctrl`, que faz zoom sem rolar)
  e desenha o emoji 🔐 fora da tela para conferir que ele sai como glifo (fonte de reserva)
  e não como a caixa de "código ausente", sem mudar o desenho do texto normal.

## Observação

Por padrão o texto é exibido cru, como no Bloco de notas (`#`, `**negrito**` e tabelas
aparecem literalmente). O Markdown só é renderizado quando você ativa o botão
**Ver formatado**.
# MK_note
