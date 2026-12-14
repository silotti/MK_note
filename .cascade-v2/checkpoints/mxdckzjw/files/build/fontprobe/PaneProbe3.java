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

/** Sonda descartavel: desenha SO o cadeado e conta os pixels de tinta. */
public final class PaneProbe3 {

    private static final String LOCK = "\uD83D\uDD10";

    public static void main(String[] args) throws Exception {
        System.out.println("Consolas, sem atributo    -> " + medir(null));
        System.out.println("Consolas + Segoe UI Symbol-> " + medir("Segoe UI Symbol"));
        System.out.println("Consolas + Segoe UI Emoji -> " + medir("Segoe UI Emoji"));
        System.out.println("Consolas + Arial          -> " + medir("Arial"));
        System.exit(0);
    }

    private static String medir(String familiaDoAtributo) throws Exception {
        String[] out = new String[1];
        SwingUtilities.invokeAndWait(() -> {
            try {
                JTextPane pane = new JTextPane();
                pane.setFont(new Font("Consolas", Font.PLAIN, 40));
                StyledDocument doc = pane.getStyledDocument();
                doc.insertString(0, LOCK, null);
                if (familiaDoAtributo != null) {
                    SimpleAttributeSet attrs = new SimpleAttributeSet();
                    StyleConstants.setFontFamily(attrs, familiaDoAtributo);
                    StyleConstants.setFontSize(attrs, 40);
                    doc.setCharacterAttributes(0, LOCK.length(), attrs, true);
                }
                JFrame frame = new JFrame();
                frame.setContentPane(new JScrollPane(pane));
                frame.setSize(200, 120);
                frame.setVisible(true);
                frame.validate();

                int tinta = 0;
                int w = pane.getWidth();
                int h = pane.getHeight();
                BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = img.createGraphics();
                g.setColor(java.awt.Color.WHITE);
                g.fillRect(0, 0, w, h);
                pane.paint(g);
                g.dispose();
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        if ((img.getRGB(x, y) & 0xFFFFFF) != 0xFFFFFF) {
                            tinta++;
                        }
                    }
                }
                out[0] = "tinta=" + tinta + " area=" + w + "x" + h;
                frame.dispose();
            } catch (Exception ex) {
                out[0] = "ERRO " + ex;
            }
        });
        return out[0];
    }
}
