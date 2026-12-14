package mk.note;

import java.nio.file.Path;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Ponto de entrada do Bloco de notas em Java.
 *
 * Uso: {@code java -cp build mk.note.NotepadApp [arquivo.md]}
 */
public final class NotepadApp {

    private NotepadApp() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // Sem o Look and Feel do sistema o Swing usa o padrão (Metal); o app continua funcionando.
            }
            NotepadFrame frame = new NotepadFrame();
            frame.setVisible(true);
            if (args.length > 0) {
                frame.openFile(Path.of(args[0]));
            }
        });
    }
}
