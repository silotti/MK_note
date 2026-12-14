import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

/**
 * Sonda descartavel: o JTextPane desenha o cadeado U+1F510 quando o trecho recebe um
 * atributo de fonte com glifo (Segoe UI Symbol) e continua com Consolas no resto?
 */
public final class PaneProbe {

    private static final String LOCK = "\uD83D\uDD10";

    public static void main(String[] args) throws Exception {
        System.out.println("JTextPane Consolas, sem atributo  -> " + medir(null));
        System.out.println("JTextPane Consolas, atributo Segoe -> " + medir("Segoe UI Symbol"));
        System.exit(0);
    }

    private static String medir(String familiaDoAtributo) throws Exception {
        String[] out = new String[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                JTextPane pane = new JTextPane();
                pane.setFont(new Font("Consolas", Font.PLAIN, 40));
                StyledDocument doc = pane.getStyledDocument();
                String texto = "A" + LOCK + "B";
                doc.insertString(0, texto, null);
                if (familiaDoAtributo != null) {
                    SimpleAttributeSet attrs = new SimpleAttributeSet();
                    StyleConstants.setFontFamily(attrs, familiaDoAtributo);
                    StyleConstants.setFontSize(attrs, 40);
                    doc.setCharacterAttributes(1, LOCK.length(), attrs, true);
                }
                JFrame frame = new JFrame();
                frame.setContentPane(new JScrollPane(pane));
                frame.setSize(300, 120);
                frame.setVisible(true);
                frame.validate();

                out[0] = "len=" + doc.getLength() + " size=" + pane.getWidth() + "x" + pane.getHeight()
                        + " tinta=" + ink(pane);
                frame.dispose();
            } catch (Exception ex) {
                out[0] = "ERRO " + ex;
            }
        });
        return out[0];
    }

    private static int ink(JTextPane pane) {
        int w = Math.max(1, pane.getWidth());
        int h = Math.max(1, pane.getHeight());
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, w, h);
        pane.paint(g);
        g.dispose();
        int tinta = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if ((img.getRGB(x, y) & 0xFFFFFF) != 0xFFFFFF) {
                    tinta++;
                }
            }
        }
        return tinta;
    }
}
