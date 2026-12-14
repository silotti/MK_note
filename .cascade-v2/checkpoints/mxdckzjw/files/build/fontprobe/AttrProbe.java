import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.text.DefaultStyledDocument;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;

/**
 * Sonda descartavel: o JTextArea respeita fonte por trecho (atributo em StyledDocument)?
 * Mede a largura preferida e a tinta desenhada para "A" (controle) e para o cadeado U+1F510.
 */
public final class AttrProbe {

    private static final String LOCK = "\uD83D\uDD10";

    public static void main(String[] args) throws Exception {
        System.out.println("controle 'A' Consolas        -> " + amostra("A", "Consolas", null));
        System.out.println("cadeado Consolas             -> " + amostra(LOCK, "Consolas", null));
        System.out.println("cadeado Consolas + atributo  -> " + amostra(LOCK, "Consolas", "Segoe UI Symbol"));
        System.out.println("cadeado Monospaced (controle)-> " + amostra(LOCK, "Monospaced", null));
        System.out.println("cadeado Consolas sem wrap    -> " + amostraSemWrap(LOCK, "Consolas", null));
        System.out.println("cadeado Consolas+atrib s/wrap-> " + amostraSemWrap(LOCK, "Consolas", "Segoe UI Symbol"));
        System.exit(0);
    }

    private static String amostra(String texto, String familia, String familiaDoAtributo) throws Exception {
        return medir(texto, familia, familiaDoAtributo, true);
    }

    private static String amostraSemWrap(String texto, String familia, String familiaDoAtributo) throws Exception {
        return medir(texto, familia, familiaDoAtributo, false);
    }

    private static String medir(String texto, String familia, String familiaDoAtributo, boolean wrap) throws Exception {
        String[] out = new String[1];
        SwingUtilities.invokeAndWait(() -> {
            JTextArea area = new JTextArea();
            StyledDocument doc = new DefaultStyledDocument();
            area.setDocument(doc);
            area.setFont(new Font(familia, Font.PLAIN, 40));
            area.setLineWrap(wrap);
            area.setWrapStyleWord(wrap);
            try {
                doc.insertString(0, texto, null);
                if (familiaDoAtributo != null) {
                    SimpleAttributeSet attrs = new SimpleAttributeSet();
                    StyleConstants.setFontFamily(attrs, familiaDoAtributo);
                    StyleConstants.setFontSize(attrs, 40);
                    doc.setCharacterAttributes(0, texto.length(), attrs, true);
                }
            } catch (Exception ex) {
                out[0] = "ERRO doc " + ex;
                return;
            }
            JFrame frame = new JFrame();
            frame.setContentPane(new JScrollPane(area));
            frame.setSize(300, 120);
            frame.setVisible(true);
            frame.validate();

            int largura = (int) Math.round(area.getPreferredSize().getWidth());
            out[0] = "len=" + doc.getLength() + " size=" + area.getWidth() + "x" + area.getHeight()
                    + " prefW=" + largura + " tinta=" + ink(area);
            frame.dispose();
        });
        return out[0];
    }

    private static int ink(JTextArea area) {
        int w = Math.max(1, area.getWidth());
        int h = Math.max(1, area.getHeight());
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, w, h);
        area.paint(g);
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
