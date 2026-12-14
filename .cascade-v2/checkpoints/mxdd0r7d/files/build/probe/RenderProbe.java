import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import javax.swing.JTextArea;

/** Sonda descartavel: compara o desenho do cadeado em FallbackTextArea e em JTextArea comum. */
public final class RenderProbe {

    private static final int LOCK = 0x1F510;   // 🔐
    private static final int FALTA = 0x10FFFD; // código sem glifo em qualquer fonte (caixa)

    public static void main(String[] args) throws Exception {
        Font consolas = new Font("Consolas", Font.PLAIN, 15);
        System.out.println("JTextArea comum (Consolas):");
        System.out.println("  cadeado = " + desenhar(new JTextArea(), consolas, LOCK));
        System.out.println("  ausente = " + desenhar(new JTextArea(), consolas, FALTA));
        System.out.println("FallbackTextArea (Consolas):");
        System.out.println("  cadeado = " + desenhar(new FallbackTextArea(), consolas, LOCK));
        System.out.println("  ausente = " + desenhar(new FallbackTextArea(), consolas, FALTA));
    }

    private static String desenhar(JTextArea area, Font fonte, int codigo) {
        area.setFont(fonte);
        area.setLineWrap(false);
        area.setSize(60, 40);
        area.setText(new String(Character.toChars(codigo)));
        BufferedImage img = new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 60, 40);
        area.paint(g);
        g.dispose();
        long hash = 7;
        int tinta = 0;
        for (int y = 0; y < 40; y++) {
            for (int x = 0; x < 60; x++) {
                int pixel = img.getRGB(x, y);
                hash = hash * 31 + pixel;
                if ((pixel & 0xFFFFFF) != 0xFFFFFF) {
                    tinta++;
                }
            }
        }
        return "px=" + tinta + " hash=" + Long.toHexString(hash).substring(0, 8);
    }
}
