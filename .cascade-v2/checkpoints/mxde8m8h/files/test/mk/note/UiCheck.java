import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.event.InputEvent;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.prefs.Preferences;

import javax.swing.JEditorPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.text.Document;
import javax.swing.text.Segment;

/**
 * Verificação de integração da chave "Ver formatado" (ao lado do menu Ajuda): abre a janela,
 * carrega um .md, marca a chave e confere o texto renderizado, o bloqueio de edição e se a
 * escolha fica memorizada para a próxima abertura.
 *
 * Requer ambiente gráfico. Uso: java -cp "build\classes;build\test-classes" UiCheck
 */
public final class UiCheck {

    private static int checks;
    private static int failures;

    private UiCheck() {
    }

    public static void main(String[] args) throws Exception {
        NotepadFrame[] holder = new NotepadFrame[1];
        SwingUtilities.invokeAndWait(() -> {
            NotepadFrame frame = new NotepadFrame();
            frame.setVisible(true);
            holder[0] = frame;
        });
        NotepadFrame frame = holder[0];

        SwingUtilities.invokeAndWait(() -> frame.openFile(Path.of("exemplo.md")));

        JToggleButton button = findToggle(frame.getJMenuBar());
        check("chave 'Ver formatado' presente no menu", button != null);
        if (button == null) {
            finish(frame);
            return;
        }
        check("texto editavel no modo normal", frame.area().isEditable());

        SwingUtilities.invokeAndWait(button::doClick);

        JEditorPane preview = previewOf(frame);
        String rendered = documentText(preview);
        check("modo formatado ativado", Boolean.TRUE.equals(readField(frame, "formattedMode")));
        check("preview nao esta vazio", rendered != null && !rendered.isBlank());
        check("titulo do exemplo renderizado", rendered != null && rendered.contains("Exemplo de arquivo Markdown"));
        check("acentuacao preservada", rendered != null && rendered.contains("Acentuação"));
        check("lista renderizada", rendered != null && rendered.contains("Primeiro item"));
        check("edicao bloqueada no modo formatado", !frame.area().isEditable());

        // a escolha deve ficar memorizada para a proxima abertura
        Preferences prefs = Preferences.userNodeForPackage(NotepadFrame.class);
        check("preferencia memorizada (formatado)", prefs.getBoolean("verFormatado", false));

        NotepadFrame[] outro = new NotepadFrame[1];
        SwingUtilities.invokeAndWait(() -> {
            NotepadFrame nova = new NotepadFrame();
            nova.setVisible(true);
            outro[0] = nova;
        });
        check("nova abertura lembra o modo formatado",
                Boolean.TRUE.equals(readField(outro[0], "formattedMode")));
        SwingUtilities.invokeAndWait(() -> outro[0].dispose());

        SwingUtilities.invokeAndWait(button::doClick);

        check("modo texto restaurado", !Boolean.TRUE.equals(readField(frame, "formattedMode")));
        check("edicao liberada apos voltar", frame.area().isEditable());
        check("preferencia memorizada (texto puro)", !prefs.getBoolean("verFormatado", false));

        checkRolagemComRoda(frame);

        checkFallbackDeGlifos(frame);

        finish(frame);
    }

    /**
     * A roda do mouse precisa rolar o texto mesmo com o listener de Ctrl+roda no JTextArea
     * (o AWT entrega o evento so ao componente que tem listener, sem subir para o JScrollPane).
     */
    private static void checkRolagemComRoda(NotepadFrame frame) throws Exception {
        JScrollPane scroll = (JScrollPane) readField(frame, "scrollPane");
        JTextArea area = frame.area();
        SwingUtilities.invokeAndWait(() -> {
            frame.setSize(520, 220);
            area.setText("linha de teste\n".repeat(200));
            frame.validate();
        });
        // volta para o topo depois do layout e deixa o EDT terminar a rolagem pendente do caret
        SwingUtilities.invokeAndWait(() -> {
            area.setCaretPosition(0);
            scroll.getVerticalScrollBar().setValue(0);
            scroll.getViewport().setViewPosition(new Point(0, 0));
        });
        SwingUtilities.invokeAndWait(() -> { });
        check("barra de rolagem vertical visivel", scroll.getVerticalScrollBar().isVisible());

        int antes = scroll.getViewport().getViewPosition().y;
        girarRoda(area, 1, 0);
        int depois = scroll.getViewport().getViewPosition().y;
        check("roda para baixo rola o texto", depois > antes);
        girarRoda(area, -1, 0);
        check("roda para cima volta o texto", scroll.getViewport().getViewPosition().y < depois);

        int zoomAntes = (Integer) readField(frame, "zoom");
        int posAntes = scroll.getViewport().getViewPosition().y;
        girarRoda(area, -1, InputEvent.CTRL_DOWN_MASK);
        check("Ctrl+roda aumenta o zoom", (Integer) readField(frame, "zoom") > zoomAntes);
        check("Ctrl+roda nao rola o texto", scroll.getViewport().getViewPosition().y == posAntes);
    }


    private static void girarRoda(JTextArea area, int rotacao, int modificadores) throws Exception {
        SwingUtilities.invokeAndWait(() -> area.dispatchEvent(new MouseWheelEvent(area,
                MouseEvent.MOUSE_WHEEL, System.currentTimeMillis(), modificadores,
                5, 5, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 3, rotacao)));
    }

    /**
     * O emoji 🔐 (U+1F510) precisa aparecer no texto puro: Consolas/Cascadia Mono não têm o
     * glifo e o Swing não troca de fonte física sozinho, então ele sairia como a caixa de
     * "código ausente". A FallbackTextArea desenha esses trechos com uma fonte de reserva.
     */
    private static void checkFallbackDeGlifos(NotepadFrame frame) throws Exception {
        int cadeado = 0x1F510;
        int semGlifo = 0x10FFFD; // nenhuma fonte do sistema desenha este código
        Font editor = frame.area().getFont();
        check("editor usa FallbackTextArea", frame.area() instanceof FallbackTextArea);
        check("fonte do editor nao tem o cadeado", !editor.canDisplay(cadeado));
        check("fonte de reserva desenha o cadeado",
                FallbackTextArea.glyphFont(editor, cadeado).canDisplay(cadeado));

        String cadeadoDesenhado = desenhar(true, editor, new String(Character.toChars(cadeado)));
        String caixaDesenhada = desenhar(true, editor, new String(Character.toChars(semGlifo)));
        check("cadeado sai com glifo, e nao como a caixa de codigo ausente",
                !cadeadoDesenhado.equals(caixaDesenhada));
        check("JTextArea comum desenha a caixa (bug original reproduzido)",
                desenhar(false, editor, new String(Character.toChars(cadeado)))
                        .equals(desenhar(false, editor, new String(Character.toChars(semGlifo)))));
        check("texto normal continua desenhado igual",
                desenhar(true, editor, "Consolas").equals(desenhar(false, editor, "Consolas")));
    }

    /** Pinta uma area de texto fora da tela e devolve um hash dos pixels. */
    private static String desenhar(boolean comFallback, Font fonte, String texto) throws Exception {
        String[] saida = new String[1];
        SwingUtilities.invokeAndWait(() -> {
            JTextArea alvo = comFallback ? new FallbackTextArea() : new JTextArea();
            alvo.setFont(fonte);
            alvo.setSize(90, 40);
            alvo.setText(texto);
            BufferedImage img = new BufferedImage(90, 40, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, 90, 40);
            alvo.paint(g);
            g.dispose();
            long hash = 7;
            for (int y = 0; y < 40; y++) {
                for (int x = 0; x < 90; x++) {
                    hash = hash * 31 + img.getRGB(x, y);
                }
            }
            saida[0] = Long.toHexString(hash);
        });
        return saida[0];
    }

    private static void finish(NotepadFrame frame) {
        SwingUtilities.invokeLater(() -> {
            frame.dispose();
            System.out.println(failures == 0
                    ? "OK: " + checks + " verificacoes de interface passaram"
                    : failures + " de " + checks + " verificacoes de interface falharam");
            System.exit(failures == 0 ? 0 : 1);
        });
    }

    private static void check(String label, boolean condition) {
        checks++;
        if (!condition) {
            failures++;
            System.out.println("FALHOU: " + label);
        }
    }

    /** Conteúdo real do documento HTML (getText() do Swing serializa acentos como entidades). */
    private static String documentText(JEditorPane pane) {
        try {
            Document document = pane.getDocument();
            Segment segment = new Segment();
            document.getText(0, document.getLength(), segment);
            return segment.toString();
        } catch (Exception ex) {
            return "";
        }
    }

    private static JToggleButton findToggle(Container root) {
        for (Component component : root.getComponents()) {
            if (component instanceof JToggleButton toggle) {
                return toggle;
            }
            if (component instanceof Container container) {
                JToggleButton found = findToggle(container);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JEditorPane previewOf(NotepadFrame frame) throws Exception {
        return (JEditorPane) readField(frame, "preview");
    }

    private static Object readField(NotepadFrame frame, String name) throws Exception {
        Field field = NotepadFrame.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(frame);
    }
}
