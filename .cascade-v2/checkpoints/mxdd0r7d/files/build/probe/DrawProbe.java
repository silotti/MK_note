import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import javax.swing.JTextArea;

/** Sonda descartavel: conta os pixels de tinta ao desenhar cada texto em cada area. */
public final class DrawProbe {

    private static final int LOCK = 0x1F510;
    private static final int FALTA = 0x10FFFD;

    public static void main(String[] args) {
        Font consolas = new Font("Consolas", Font.PLAIN, 15);
        for (JTextArea area : new JTextArea[] { new JTextArea(), new FallbackTextArea() }) {
            System.out.println("=== " + area.getClass().getSimpleName() + " ===");
            System.out.println("  vazio   = " + ink(area, consolas, ""));
            System.out.println("  letra   = " + ink(area, consolas, "M"));
            System.out.println("  cadeado = " + ink(area, consolas, new String(Character.toChars(LOCK))));
            System.out.println("  ausente = " + ink(area, consolas, new String(Character.toChars(FALTA))));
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
