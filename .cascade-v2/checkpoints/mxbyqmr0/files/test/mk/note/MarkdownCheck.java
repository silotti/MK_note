package mk.note;

import java.awt.Font;

import javax.swing.JEditorPane;

/**
 * Verificação headless do conversor Markdown -> HTML usado pelo botão "Ver formatado".
 *
 * Uso: java -cp "build\classes;build\test-classes" mk.note.MarkdownCheck
 */
public final class MarkdownCheck {

    private static final Font FONT = new Font("SansSerif", Font.PLAIN, 12);

    private static int checks;
    private static int failures;

    private MarkdownCheck() {
    }

    public static void main(String[] args) {
        contains("titulo h1", "# Titulo", "<h1>Titulo</h1>");
        contains("titulo h2 acentuado", "## Ação e coração", "<h2>Ação e coração</h2>");
        contains("titulo setext", "Titulo\n=====", "<h1>Titulo</h1>");
        contains("negrito", "texto **forte** aqui", "<b>forte</b>");
        contains("negrito com underline", "__forte__", "<b>forte</b>");
        contains("italico", "texto *leve* aqui", "<i>leve</i>");
        contains("riscado", "~~velho~~", "<strike>velho</strike>");
        contains("codigo em linha", "use `x < y` sempre", "<code>x &lt; y</code>");
        contains("escapou html", "<script>alert(1)</script>", "&lt;script&gt;");
        contains("lista com marcadores", "- um\n- dois", "<ul><li>um</li><li>dois</li></ul>");
        contains("lista numerada", "1. um\n2. dois", "<ol><li>um</li><li>dois</li></ol>");
        contains("lista aninhada", "- pai\n  - filho", "<ul><li>pai<ul><li>filho</li></ul></li></ul>");
        contains("citacao", "> citado aqui", "<blockquote><p>citado aqui</p></blockquote>");
        contains("bloco de codigo", "```java\nint a = 1;\n```", "<pre>int a = 1;\n</pre>");
        contains("bloco de codigo nao interpreta markdown", "```\n**sem negrito**\n```", "<pre>**sem negrito**\n</pre>");
        contains("tabela", "| a | b |\n|---|---|\n| 1 | 2 |", "<th>a</th>");
        contains("tabela celula", "| a | b |\n|---|---|\n| 1 | 2 |", "<td>1</td>");
        contains("link", "veja [o site](https://example.com)", "href=\"https://example.com\"");
        contains("link com titulo", "[x](https://example.com \"Titulo\")", "href=\"https://example.com\"");
        contains("autolink", "<https://example.com>", "href=\"https://example.com\"");
        contains("imagem", "![logo](imagem.png)", "<img src=\"imagem.png\" alt=\"logo\">");
        contains("regra horizontal", "---", "<hr>");
        contains("paragrafo junta linhas", "linha um\nlinha dois", "<p>linha um linha dois</p>");
        contains("documento vazio", "   ", "Documento vazio");
        notContains("snake_case nao vira italico", "nome_da_variavel", "<i>");
        notContains("url com underline intacta", "https://a.com/b_c_d", "<i>");

        String html = MarkdownRenderer.toHtml("# Teste", FONT, "Consolas", "file:/tmp/");        checks++;
        if (!html.contains("<base href=\"file:/tmp/\">")) {
            failures++;
            System.out.println("FALHOU: base href ausente\n  obtido: " + html);
        }
        checks++;
        if (!html.contains("font-family: \"Consolas\"")) {
            failures++;
            System.out.println("FALHOU: familia monospace do codigo ausente\n  obtido: " + html);
        }

        JEditorPane pane = new JEditorPane();
        pane.setContentType("text/html");
        pane.setText(MarkdownRenderer.toHtml(
                "# Titulo\n\n- item um\n- item dois\n\n| a | b |\n|---|---|\n| 1 | 2 |\n\n`codigo`\n",
                FONT, "Monospaced", null));
        String rendered = pane.getText();
        checks++;
        if (rendered.isBlank()) {
            failures++;
            System.out.println("FALHOU: JEditorPane nao interpretou o HTML gerado");
        }
        checks++;
        if (!rendered.contains("Titulo") || !rendered.contains("item um")) {
            failures++;
            System.out.println("FALHOU: conteudo ausente no HTML interpretado\n  obtido: " + rendered);
        }

        System.out.println(failures == 0
                ? "OK: " + checks + " verificacoes de Markdown passaram"
                : failures + " de " + checks + " verificacoes de Markdown falharam");
        if (failures > 0) {
            System.exit(1);
        }
    }

    private static void contains(String label, String markdown, String expected) {
        String html = MarkdownRenderer.toHtml(markdown, FONT, "Monospaced", null);
        checks++;
        if (!html.contains(expected)) {
            failures++;
            System.out.println("FALHOU: " + label + "\n  esperado conter: " + expected + "\n  obtido: " + html);
        }
    }

    private static void notContains(String label, String markdown, String unexpected) {
        String html = MarkdownRenderer.toHtml(markdown, FONT, "Monospaced", null);
        checks++;
        if (html.contains(unexpected)) {
            failures++;
            System.out.println("FALHOU: " + label + "\n  nao deveria conter: " + unexpected + "\n  obtido: " + html);
        }
    }
}
