import java.awt.Font;
import java.awt.geom.Rectangle2D;

import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

/**
 * Sonda descartavel: mede o avanco (largura) do cadeado U+1F510 no JTextPane com e sem
 * atributo de fonte com glifo. Avancos diferentes = o atributo por trecho e respeitado.
 */
public final class PaneProbe2 {

    private static final String LOCK = "\uD83D\uDD10";

    public static void main(String[] args) throws Exception {
        System.out.println("Consolas, sem atributo       -> " + medir("Consolas", null));
        System.out.println("Consolas + atributo Segoe    -> " + medir("Consolas", "Segoe UI Symbol"));
        System.out.println("Consolas + atributo Emoji    -> " + medir("Consolas", "Segoe UI Emoji"));
        System.out.println("Monospaced (fallback)        -> " + medir("Monospaced", null));
        System.out.println("Segoe UI Symbol no componente-> " + medir("Segoe UI Symbol", null));
        System.exit(0);
    }

    private static String medir(String familiaComponente, String familiaDoAtributo) throws Exception {
        String[] out = new String[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                JTextPane pane = new JTextPane();
                pane.setFont(new Font(familiaComponente, Font.PLAIN, 40));
                StyledDocument doc = pane.getStyledDocument();
                doc.insertString(0, "A" + LOCK + "B", null);
                if (familiaDoAtributo != null) {
                    SimpleAttributeSet attrs = new SimpleAttributeSet();
                    StyleConstants.setFontFamily(attrs, familiaDoAtributo);
                    StyleConstants.setFontSize(attrs, 40);
                    doc.setCharacterAttributes(1, LOCK.length(), attrs, true);
                }
                JFrame frame = new JFrame();
                frame.setContentPane(new JScrollPane(pane));
                frame.setSize(400, 120);
                frame.setVisible(true);
                frame.validate();

                Rectangle2D inicio = pane.modelToView2D(1);
                Rectangle2D fim = pane.modelToView2D(3);
                Rectangle2D todo = pane.modelToView2D(0);
                Rectangle2D finalDoTexto = pane.modelToView2D(doc.getLength());
                out[0] = String.format("avancoCadeado=%.1f larguraTotal=%.1f altura=%.1f",
                        fim.getX() - inicio.getX(), finalDoTexto.getX() - todo.getX(), todo.getHeight());
                frame.dispose();
            } catch (Exception ex) {
                out[0] = "ERRO " + ex;
            }
        });
        return out[0];
    }
}
