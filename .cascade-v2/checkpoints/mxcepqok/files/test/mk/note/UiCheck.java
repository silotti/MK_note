import java.awt.Component;
import java.awt.Container;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.prefs.Preferences;

import javax.swing.JEditorPane;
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

        finish(frame);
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
