# MK_note — Bloco de notas em Java (leitor/editor de `.md`)

Clone do **Bloco de notas do Windows** feito em Java Swing. Abre arquivos `.md`
(ou qualquer texto) e exibe o conteúdo **cru**, exatamente como o Bloco de notas faz —
sem renderizar Markdown. Também permite editar e salvar, com os mesmos menus,
atalhos e barra de status do original.

## Requisitos

- JDK 17 ou superior (testado com JDK 25). Não usa Maven/Gradle: compila com `javac`.

## Como compilar e executar

```bat
build.bat
run.bat
run.bat exemplo.md
```

Ou manualmente:

```bat
javac -encoding UTF-8 -d build src\mk\note\*.java
java -cp build mk.note.NotepadApp exemplo.md
```

Também é possível arrastar um arquivo `.md` e soltá-lo sobre a janela aberta.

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
src/mk/note/NotepadApp.java         ponto de entrada (main)
src/mk/note/NotepadFrame.java       janela, menus, atalhos, barra de status, zoom
src/mk/note/TextFile.java           leitura/gravação: BOM, codificação, CRLF/LF/CR
src/mk/note/FindReplaceDialog.java  diálogo Localizar / Substituir
src/mk/note/FontDialog.java         diálogo Fonte
test/mk/note/TextFileCheck.java     verificação headless da camada de arquivo
build.bat / run.bat                 compilação e execução no Windows
```

## Verificação do I/O

```bat
javac -encoding UTF-8 -d build src\mk\note\*.java test\mk\note\TextFileCheck.java
java -cp build mk.note.TextFileCheck
```

O teste cria arquivos temporários e confere a ida-e-volta de UTF-8, UTF-8 com BOM,
ANSI, UTF-16 LE/BE e CRLF/LF/CR, além da recusa de conteúdo binário.

## Observação

É um bloco de notas, não um visualizador de Markdown: `#`, `**negrito**` e tabelas
aparecem como texto literal, como no aplicativo do Windows.
