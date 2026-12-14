# MK_note — Bloco de notas em Java (leitor/editor de `.md`)

Clone do **Bloco de notas do Windows** feito em Java Swing. Abre arquivos `.md`
(ou qualquer texto) e exibe o conteúdo **cru**, exatamente como o Bloco de notas faz —
sem renderizar Markdown. Também permite editar e salvar, com os mesmos menus,
atalhos e barra de status do original.

A entrega é um **único arquivo executável**: `BlocoDeNotas.jar`.

## Executar

```bat
java -jar BlocoDeNotas.jar
java -jar BlocoDeNotas.jar exemplo.md
run.bat                       :: mesmo efeito, via javaw (sem console)
run.bat exemplo.md
```

- Duplo clique no `.jar` funciona quando o Windows tem `.jar` associado ao Java
  (caso contrário, use `run.bat`).
- Requisito: **Java 17 ou superior** (o jar é compilado com `--release 17`).
- Também é possível arrastar um arquivo `.md` e soltá-lo sobre a janela aberta.

### Recompilar (opcional)

```bat
build.bat
```

`build.bat` compila `src\mk\note\*.java` em `build\classes` e regera `BlocoDeNotas.jar`
(detecta a ferramenta `jar` no PATH, no `JAVA_HOME` ou em `C:\Program Files\Java\jdk-*`).

Manualmente:

```bat
javac --release 17 -encoding UTF-8 -d build\classes src\mk\note\*.java
jar --create --file BlocoDeNotas.jar --main-class mk.note.NotepadApp -C build\classes mk
```

### Por que não um `.exe` de arquivo único

No JDK atual não há como produzir isso:

- `jpackage --type app-image` gera uma **pasta** (`.exe` + runtime embutido), não um arquivo.
- `jpackage --type exe` gera um **instalador**, e exige o WiX Toolset (não instalado).
- Um `.exe` autocontido exigiria **GraalVM native-image + workload "Desenvolvimento para
  desktop com C++"** do Visual Studio. Nesta máquina o VS 2022 está sem o compilador MSVC
  (`VC\Tools\MSVC` ausente) e `C:` tem apenas 0,2 GB livres — inviável no momento.

## O que foi replicado do Bloco de notas

| Recurso | Detalhe |
| --- | --- |
| Menus | Arquivo, Editar, Formatar, Exibir, Ajuda (com os mesmos itens) |
| Título | `nome.md - Bloco de notas`, com `*` na frente quando há alterações não salvas |
| Barra de status | `Ln 1, Col 1`, zoom, codificação e fim de linha (`Windows (CRLF)`) |
| Arquivo | Novo, Abrir, Salvar, Salvar como (acrescenta `.md` se não houver extensão) |
| Codificação | UTF-8, UTF-8 com BOM, ANSI (Windows-1252), UTF-16 LE/BE — detectada na leitura e preservada ao salvar |
| Editar | Desfazer, Refazer, Recortar, Copiar, Colar, Excluir, Localizar, Localizar próxima, Substituir, Ir para, Selecionar tudo, Hora/data |
| Formatar | Quebra automática de linha (ligada por padrão) e Fonte (família/estilo/tamanho com prévia `AaBbYyZz`) |
| Exibir | Zoom de 10% a 500%, em passos de 10%, e barra de status opcional |
| Comportamentos | Confirmação ao fechar/abrir com alterações pendentes, recusa de arquivo binário, limite de 128 MB |

### Atalhos

`Ctrl+N` novo · `Ctrl+O` abrir · `Ctrl+S` salvar · `Ctrl+Shift+S` salvar como ·
`Ctrl+Z` desfazer · `Ctrl+Y` refazer · `Ctrl+X/C/V` recortar/copiar/colar ·
`Ctrl+F` localizar · `F3` localizar próxima · `Ctrl+H` substituir · `Ctrl+G` ir para ·
`Ctrl+A` selecionar tudo · `F5` hora/data · `Ctrl+=` / `Ctrl+-` / `Ctrl+0` zoom ·
`Ctrl+roda do mouse` zoom

## Estrutura

```
BlocoDeNotas.jar                    arquivo executável único (entrega)
build.bat / run.bat                 compilar+e-montar o jar / abrir o jar
src/mk/note/NotepadApp.java         ponto de entrada (main)
src/mk/note/NotepadFrame.java       janela, menus, atalhos, barra de status, zoom
src/mk/note/TextFile.java           leitura/gravação: BOM, codificação, CRLF/LF/CR
src/mk/note/FindReplaceDialog.java  diálogo Localizar / Substituir
src/mk/note/FontDialog.java         diálogo Fonte
test/mk/note/TextFileCheck.java     verificação headless (I/O + desfazer)
exemplo.md                          arquivo de teste com acentos e Markdown
```

## Verificação do I/O

```bat
javac --release 17 -encoding UTF-8 -cp build\classes -d build\test-classes test\mk\note\TextFileCheck.java
java -cp "build\classes;build\test-classes" mk.note.TextFileCheck
```

45 verificações: ida-e-volta de UTF-8, UTF-8 com BOM, ANSI, UTF-16 LE/BE, CRLF/LF/CR,
recusa de conteúdo binário e desfazer/refazer. Passando caminhos como argumento, o mesmo
programa inspeciona arquivos (codificação, fim de linha e tamanho):

```bat
java -cp "build\classes;build\test-classes" mk.note.TextFileCheck exemplo.md
:: exemplo.md -> UTF-8, Windows (CRLF), 657 caracteres
```

## Observação

É um bloco de notas, não um visualizador de Markdown: `#`, `**negrito**` e tabelas
aparecem como texto literal, como no aplicativo do Windows.
