import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import javax.swing.JTextArea;

/** Sonda descartavel: pinta o cadeado e mostra o que a FallbackTextArea desenhou. */
public final class TraceProbe {

    public static void main(String[] args) {
        Font consolas = new Font("Consolas", Font.PLAIN, 15);
        for (JTextArea area : new JTextArea[] { new JTextArea(), new FallbackTextArea() }) {
            FallbackTextArea.DEBUG_LOG = "";
            int tinta = ink(area, consolas, new String(Character.toChars(0x1F510)));
            System.out.println(area.getClass().getSimpleName() + " tinta=" + tinta
                    + " log=" + FallbackTextArea.DEBUG_LOG);
        }
    }

    private static int ink(JTextArea area, Font fonte, String texto) {
        area.setFont(fonte);
        area.setSize(60, 40);
        area.setText(texto);
        BufferedImage img = new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 60, 40);
        area.paint(g);
        g.dispose();
        int tinta = 0;
        for (int y = 0; y < 40; y++) {
            for (int x = 0; x < 60; x++) {
                if ((img.getRGB(x, y) & 0xFFFFFF) != 0xFFFFFF) {
                    tinta++;
                }
            }
        }
        return tinta;
    }
}
