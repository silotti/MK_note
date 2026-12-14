package mk.note;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.swing.JTextArea;
import javax.swing.undo.UndoManager;

/**
 * Verificação headless da camada de arquivo (TextFile): ida-e-volta de codificações,
 * detecção/preservação de fim de linha e recusa de arquivos binários.
 *
 * Uso: java -cp build mk.note.TextFileCheck
 */
public final class TextFileCheck {

    private static int failures;
    private static int checks;

    private TextFileCheck() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length > 0) {
            for (String arg : args) {
                TextFile.Content content = TextFile.read(Path.of(arg));
                System.out.println(arg + " -> " + content.encoding().label()
                        + ", " + TextFile.eolLabel(content.eol())
                        + ", " + content.text().length() + " caracteres");
            }
            return;
        }
        runSuite();
    }

    private static void runSuite() throws IOException {
        Path dir = Files.createTempDirectory("mk-notepad-check");

        roundTrip(dir, "utf8.md", "# Título\r\n\r\nAção, coração, ünïcödé.\r\n",
                TextFile.Encoding.UTF_8, TextFile.CRLF);
        roundTrip(dir, "utf8-bom.md", "# Título com BOM\n\n- item\n",
                TextFile.Encoding.UTF_8_BOM, TextFile.LF);
        roundTrip(dir, "ansi.md", "Ação em ANSI: ção, ão, é.\r\n",
                TextFile.Encoding.WINDOWS_1252, TextFile.CRLF);
        roundTrip(dir, "utf16le.md", "Linha 1\nLinha 2\n",
                TextFile.Encoding.UTF_16_LE, TextFile.LF);
        roundTrip(dir, "utf16be.md", "Linha 1\r\nLinha 2\r\n",
                TextFile.Encoding.UTF_16_BE, TextFile.CRLF);
        roundTrip(dir, "mac.md", "Linha 1\nLinha 2\n",
                TextFile.Encoding.UTF_8, TextFile.CR);

        check("eolLabel CRLF", "Windows (CRLF)".equals(TextFile.eolLabel(TextFile.CRLF)));
        check("eolLabel LF", "Unix (LF)".equals(TextFile.eolLabel(TextFile.LF)));
        check("eolLabel CR", "Macintosh (CR)".equals(TextFile.eolLabel(TextFile.CR)));

        Path binary = dir.resolve("binario.dat");
        Files.write(binary, new byte[] { 0x50, 0x4B, 0x00, 0x01, 0x02 });
        boolean refused = false;
        try {
            TextFile.read(binary);
        } catch (TextFile.BinaryFileException ex) {
            refused = true;
        } catch (IOException ex) {
            refused = false;
        }
        check("arquivo binario recusado", refused);

        checkUndo();

        System.out.println(failures == 0
                ? "OK: " + checks + " verificacoes passaram"
                : failures + " de " + checks + " verificacoes falharam");
        if (failures > 0) {
            System.exit(1);
        }
    }

    private static void roundTrip(Path dir, String name, String text,
            TextFile.Encoding encoding, String eol) throws IOException {
        Path file = dir.resolve(name);
        TextFile.write(file, text.replace("\r\n", "\n"), encoding, eol);

        byte[] raw = Files.readAllBytes(file);
        int bomLength = encoding.bom().length;
        check(name + " (BOM)", bomLength == 0 || raw.length >= bomLength);

        TextFile.Content content = TextFile.read(file);
        check(name + " (codificacao)", content.encoding() == encoding);
        check(name + " (fim de linha)", eol.equals(content.eol()));
        check(name + " (conteudo)", content.text().equals(text.replace("\r\n", "\n")));
        check(name + " (sem CR no texto)", content.text().indexOf('\r') < 0);
        check(name + " (UTF-8 valido quando UTF-8)",
                encoding != TextFile.Encoding.UTF_8 && encoding != TextFile.Encoding.UTF_8_BOM
                        || isUtf8(file));
    }

    private static void checkUndo() {
        JTextArea area = new JTextArea();
        UndoManager manager = new UndoManager();
        area.getDocument().addUndoableEditListener(manager);

        area.setText("linha inicial");
        manager.discardAllEdits();
        check("sem edicoes apos descartar", !manager.canUndo());

        area.append("\nlinha nova");
        check("desfazer disponivel apos editar", manager.canUndo());

        manager.undo();
        check("desfazer restaurou o texto", "linha inicial".equals(area.getText()));
        check("refazer disponivel", manager.canRedo());

        manager.redo();
        check("refazer restaurou a edicao", area.getText().endsWith("linha nova"));
    }

    private static boolean isUtf8(Path file) throws IOException {
        byte[] raw = Files.readAllBytes(file);
        int offset = raw.length >= 3 && (raw[0] & 0xFF) == 0xEF ? 3 : 0;
        try {
            StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                    .decode(java.nio.ByteBuffer.wrap(raw, offset, raw.length - offset));
            return true;
        } catch (java.nio.charset.CharacterCodingException ex) {
            return false;
        }
    }

    private static void check(String label, boolean condition) {
        checks++;
        if (!condition) {
            failures++;
            System.out.println("FALHOU: " + label);
        }
    }
}
