package mk.note;

import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Conversor de Markdown para HTML compatível com o {@code JEditorPane} do Swing (HTML 3.2).
 *
 * Cobre o subconjunto usado em documentos .md do dia a dia: títulos ATX e setext, listas
 * (com aninhamento simples), citações, blocos de código cercados, tabelas, ênfase,
 * código em linha, links, imagens, regras horizontais e escapes com barra invertida.
 */
public final class MarkdownRenderer {

    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.*)$");
    private static final Pattern SETEXT = Pattern.compile("^(=+|-+)$");
    private static final Pattern HORIZONTAL_RULE = Pattern.compile("^([-*_])(?:\\s*\\1){2,}$");
    private static final Pattern LIST_ITEM = Pattern.compile("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)$");
    private static final int MAX_INLINE_DEPTH = 16;

    private MarkdownRenderer() {
    }

    /**
     * Converte o Markdown em um documento HTML completo, já estilizado.
     *
     * @param bodyFont    fonte base do texto (família e tamanho usados no body)
     * @param codeFamily  família monoespaçada para código
     * @param baseHref    URL base para imagens/caminhos relativos (pode ser nula)
     */
    public static String toHtml(String markdown, Font bodyFont, String codeFamily, String baseHref) {
        String body = markdown == null || markdown.isBlank()
                ? "<p><i>Documento vazio — escreva algo ou abra um arquivo .md.</i></p>"
                : renderBlocks(normalize(markdown));
        return buildDocument(body, bodyFont, codeFamily, baseHref);
    }

    // ------------------------------------------------------------------
    // Blocos
    // ------------------------------------------------------------------

    private static String renderBlocks(String text) {
        String[] lines = text.split("\n", -1);
        StringBuilder html = new StringBuilder();
        StringBuilder paragraph = new StringBuilder();
        int i = 0;

        while (i < lines.length) {
            String line = lines[i].stripTrailing();
            String trimmed = line.strip();

            if (trimmed.isEmpty()) {
                flushParagraph(html, paragraph);
                i++;
                continue;
            }

            if (isFence(trimmed)) {
                flushParagraph(html, paragraph);
                String fence = trimmed.startsWith("```") ? "```" : "~~~";
                StringBuilder code = new StringBuilder();
                i++;
                while (i < lines.length && !lines[i].strip().startsWith(fence)) {
                    code.append(lines[i]).append('\n');
                    i++;
                }
                i++;
                html.append("<pre>").append(escapeHtml(code.toString())).append("</pre>");
                continue;
            }

            Matcher heading = HEADING.matcher(trimmed);
            if (heading.matches()) {
                flushParagraph(html, paragraph);
                int level = heading.group(1).length();
                html.append("<h").append(level).append('>')
                        .append(inline(heading.group(2).strip(), 0))
                        .append("</h").append(level).append('>');
                i++;
                continue;
            }

            if (i + 1 < lines.length && SETEXT.matcher(lines[i + 1].strip()).matches()) {
                flushParagraph(html, paragraph);
                int level = lines[i + 1].strip().startsWith("=") ? 1 : 2;
                html.append("<h").append(level).append('>')
                        .append(inline(trimmed, 0))
                        .append("</h").append(level).append('>');
                i += 2;
                continue;
            }

            if (HORIZONTAL_RULE.matcher(trimmed).matches()) {
                flushParagraph(html, paragraph);
                html.append("<hr>");
                i++;
                continue;
            }

            if (trimmed.startsWith(">")) {
                flushParagraph(html, paragraph);
                StringBuilder quote = new StringBuilder();
                while (i < lines.length && lines[i].strip().startsWith(">")) {
                    String content = lines[i].strip().substring(1);
                    if (content.startsWith(" ")) {
                        content = content.substring(1);
                    }
                    quote.append(content).append('\n');
                    i++;
                }
                html.append("<blockquote>").append(renderBlocks(quote.toString())).append("</blockquote>");
                continue;
            }

            if (trimmed.startsWith("|") && i + 1 < lines.length && isTableSeparator(lines[i + 1])) {
                flushParagraph(html, paragraph);
                i = renderTable(lines, i, html);
                continue;
            }

            if (LIST_ITEM.matcher(line).matches()) {
                flushParagraph(html, paragraph);
                i = renderList(lines, i, html);
                continue;
            }

            if (paragraph.length() > 0) {
                paragraph.append(' ');
            }
            paragraph.append(trimmed);
            i++;
        }

        flushParagraph(html, paragraph);
        return html.toString();
    }

    private static void flushParagraph(StringBuilder html, StringBuilder paragraph) {
        if (paragraph.length() == 0) {
            return;
        }
        html.append("<p>").append(inline(paragraph.toString(), 0)).append("</p>");
        paragraph.setLength(0);
    }

    private static int renderList(String[] lines, int start, StringBuilder html) {
        List<int[]> stack = new ArrayList<>(); // {recuo, ordenada(0/1)}
        boolean itemOpen = false;
        int i = start;

        while (i < lines.length) {
            String line = lines[i];
            String stripped = line.strip();
            if (stripped.isEmpty()) {
                break;
            }
            Matcher item = LIST_ITEM.matcher(line);
            if (item.matches()) {
                int indent = item.group(1).replace("\t", "    ").length();
                boolean ordered = Character.isDigit(item.group(2).charAt(0));

                while (!stack.isEmpty() && indent < stack.get(stack.size() - 1)[0]) {
                    if (itemOpen) {
                        html.append("</li>");
                    }
                    html.append(stack.remove(stack.size() - 1)[1] == 1 ? "</ol>" : "</ul>");
                    itemOpen = !stack.isEmpty();
                }
                if (stack.isEmpty() || indent > stack.get(stack.size() - 1)[0]) {
                    // sublista entra dentro do <li> atual, então ele não é fechado aqui
                    stack.add(new int[] { indent, ordered ? 1 : 0 });
                    html.append(ordered ? "<ol>" : "<ul>");
                } else if (itemOpen) {
                    html.append("</li>");
                }
                html.append("<li>").append(inline(item.group(3).strip(), 0));
                itemOpen = true;
                i++;
                continue;
            }
            if (itemOpen && (line.startsWith("  ") || line.startsWith("\t"))) {
                html.append(' ').append(inline(stripped, 0));
                i++;
                continue;
            }
            break;
        }

        while (!stack.isEmpty()) {
            if (itemOpen) {
                html.append("</li>");
            }
            html.append(stack.remove(stack.size() - 1)[1] == 1 ? "</ol>" : "</ul>");
            itemOpen = !stack.isEmpty();
        }
        return i;
    }

    private static int renderTable(String[] lines, int start, StringBuilder html) {
        List<String> header = splitRow(lines[start]);
        List<List<String>> rows = new ArrayList<>();
        int i = start + 2;
        while (i < lines.length && lines[i].strip().startsWith("|")) {
            rows.add(splitRow(lines[i]));
            i++;
        }

        html.append("<table border=\"1\" cellspacing=\"0\" cellpadding=\"4\">");
        html.append("<tr>");
        for (String cell : header) {
            html.append("<th>").append(inline(cell, 0)).append("</th>");
        }
        html.append("</tr>");
        for (List<String> row : rows) {
            html.append("<tr>");
            for (int c = 0; c < header.size(); c++) {
                html.append("<td>").append(inline(c < row.size() ? row.get(c) : "", 0)).append("</td>");
            }
            html.append("</tr>");
        }
        html.append("</table>");
        return i;
    }

    private static List<String> splitRow(String line) {
        String value = line.strip();
        if (value.startsWith("|")) {
            value = value.substring(1);
        }
        if (value.endsWith("|")) {
            value = value.substring(0, value.length() - 1);
        }
        List<String> cells = new ArrayList<>();
        for (String cell : value.split("\\|", -1)) {
            cells.add(cell.strip());
        }
        return cells;
    }

    private static boolean isTableSeparator(String line) {
        String value = line.strip();
        if (value.indexOf('|') < 0 || value.indexOf('-') < 0) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch != '|' && ch != '-' && ch != ':' && ch != ' ' && ch != '\t') {
                return false;
            }
        }
        return true;
    }

    private static boolean isFence(String trimmed) {
        return trimmed.startsWith("```") || trimmed.startsWith("~~~");
    }

    // ------------------------------------------------------------------
    // Trechos em linha
    // ------------------------------------------------------------------

    private static String inline(String text, int depth) {
        if (depth > MAX_INLINE_DEPTH) {
            return escapeHtml(text);
        }
        StringBuilder out = new StringBuilder(text.length() + 16);
        int i = 0;
        while (i < text.length()) {
            char ch = text.charAt(i);

            if (ch == '\\' && i + 1 < text.length() && isPunctuation(text.charAt(i + 1))) {
                out.append(escapeChar(text.charAt(i + 1)));
                i += 2;
                continue;
            }

            if (ch == '`') {
                int end = text.indexOf('`', i + 1);
                if (end > i + 1) {
                    out.append("<code>").append(escapeHtml(text.substring(i + 1, end))).append("</code>");
                    i = end + 1;
                    continue;
                }
            }

            if (ch == '<') {
                int end = text.indexOf('>', i + 1);
                if (end > i + 1) {
                    String candidate = text.substring(i + 1, end);
                    if (candidate.startsWith("http://") || candidate.startsWith("https://")) {
                        out.append("<a href=\"").append(escapeAttribute(candidate)).append("\">")
                                .append(escapeHtml(candidate)).append("</a>");
                        i = end + 1;
                        continue;
                    }
                }
            }

            if (ch == '!' && i + 1 < text.length() && text.charAt(i + 1) == '[') {
                int close = text.indexOf(']', i + 2);
                if (close > 0 && close + 1 < text.length() && text.charAt(close + 1) == '(') {
                    int paren = text.indexOf(')', close + 2);
                    if (paren > 0) {
                        String alt = text.substring(i + 2, close);
                        String src = stripTitle(text.substring(close + 2, paren));
                        out.append("<img src=\"").append(escapeAttribute(src))
                                .append("\" alt=\"").append(escapeAttribute(alt)).append("\">");
                        i = paren + 1;
                        continue;
                    }
                }
            }

            if (ch == '[') {
                int close = text.indexOf(']', i + 1);
                if (close > 0 && close + 1 < text.length() && text.charAt(close + 1) == '(') {
                    int paren = text.indexOf(')', close + 2);
                    if (paren > 0) {
                        String label = text.substring(i + 1, close);
                        String href = stripTitle(text.substring(close + 2, paren));
                        out.append("<a href=\"").append(escapeAttribute(href)).append("\">")
                                .append(inline(label, depth + 1)).append("</a>");
                        i = paren + 1;
                        continue;
                    }
                }
            }

            if (text.startsWith("~~", i) && canOpen(text, i, 2)) {
                int end = text.indexOf("~~", i + 2);
                if (end > i + 2) {
                    out.append("<strike>").append(inline(text.substring(i + 2, end), depth + 1))
                            .append("</strike>");
                    i = end + 2;
                    continue;
                }
            }

            if ((text.startsWith("**", i) || text.startsWith("__", i)) && canOpen(text, i, 2)) {
                String marker = text.substring(i, i + 2);
                int end = text.indexOf(marker, i + 2);
                if (end > i + 2) {
                    out.append("<b>").append(inline(text.substring(i + 2, end), depth + 1)).append("</b>");
                    i = end + 2;
                    continue;
                }
            }

            if ((ch == '*' || ch == '_') && canOpen(text, i, 1)) {
                int end = text.indexOf(ch, i + 1);
                if (end > i + 1) {
                    out.append("<i>").append(inline(text.substring(i + 1, end), depth + 1)).append("</i>");
                    i = end + 1;
                    continue;
                }
            }

            out.append(escapeChar(ch));
            i++;
        }
        return out.toString();
    }

    private static boolean canOpen(String text, int index, int markerLength) {
        boolean previousOk = index == 0 || !Character.isLetterOrDigit(text.charAt(index - 1));
        int next = index + markerLength;
        boolean nextOk = next < text.length() && !Character.isWhitespace(text.charAt(next));
        return previousOk && nextOk;
    }

    private static String stripTitle(String target) {
        String value = target.trim();
        int space = value.indexOf(' ');
        if (space > 0 && (value.indexOf('"', space) > 0 || value.indexOf('\'', space) > 0)) {
            value = value.substring(0, space);
        }
        return value;
    }

    private static boolean isPunctuation(char ch) {
        return !Character.isLetterOrDigit(ch) && !Character.isWhitespace(ch);
    }

    // ------------------------------------------------------------------
    // Documento e escapes
    // ------------------------------------------------------------------

    private static String buildDocument(String body, Font bodyFont, String codeFamily, String baseHref) {
        int size = bodyFont == null ? 12 : bodyFont.getSize();
        String family = bodyFont == null ? "SansSerif" : bodyFont.getFamily();
        String code = codeFamily == null || codeFamily.isEmpty() ? "Monospaced" : codeFamily;

        StringBuilder html = new StringBuilder(body.length() + 512);
        html.append("<html><head>");
        if (baseHref != null && !baseHref.isEmpty()) {
            html.append("<base href=\"").append(escapeAttribute(baseHref)).append("\">");
        }
        html.append("<style type=\"text/css\">");
        html.append("body { font-family: \"").append(family).append("\"; font-size: ").append(size)
                .append("pt; color: #202020; }");
        html.append("h1 { font-size: ").append(size * 2).append("pt; color: #10305a; }");
        html.append("h2 { font-size: ").append(Math.round(size * 1.55f)).append("pt; color: #10305a; }");
        html.append("h3 { font-size: ").append(Math.round(size * 1.3f)).append("pt; color: #10305a; }");
        html.append("h4 { font-size: ").append(size + 2).append("pt; color: #10305a; }");
        html.append("h5 { font-size: ").append(size + 1).append("pt; color: #10305a; }");
        html.append("h6 { font-size: ").append(size).append("pt; color: #10305a; }");
        html.append("code { font-family: \"").append(code).append("\"; background-color: #f2f4f7; }");
        html.append("pre { font-family: \"").append(code).append("\"; background-color: #f2f4f7; }");
        html.append("blockquote { margin-left: 16pt; color: #4a4a4a; }");
        html.append("a { color: #1155cc; }");
        html.append("th { background-color: #e8eef7; }");
        html.append("</style></head><body>");
        html.append(body);
        html.append("</body></html>");
        return html.toString();
    }

    private static String normalize(String text) {
        return text.replace("\r\n", "\n").replace('\r', '\n');
    }

    private static String escapeHtml(String text) {
        StringBuilder out = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            out.append(escapeChar(text.charAt(i)));
        }
        return out.toString();
    }

    private static String escapeChar(char ch) {
        return switch (ch) {
            case '&' -> "&amp;";
            case '<' -> "&lt;";
            case '>' -> "&gt;";
            default -> String.valueOf(ch);
        };
    }

    private static String escapeAttribute(String value) {
        StringBuilder out = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                default -> out.append(ch);
            }
        }
        return out.toString();
    }
}
