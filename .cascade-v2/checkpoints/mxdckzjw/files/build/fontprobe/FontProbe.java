import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JTextArea;

/**
 * Sonda descartavel: quais fontes instaladas desenham o cadeado (U+1F510) e o que o
 * JTextArea faz hoje com a fonte Consolas.
 */
public final class FontProbe {

    private static final int LOCK = 0x1F510;

    public static void main(String[] args) throws Exception {
        System.out.println("headless=" + GraphicsEnvironment.isHeadless());

        String[] testadas = { "Consolas", "Cascadia Mono", "Monospaced", "Dialog", "Segoe UI",
                "Segoe UI Symbol", "Segoe UI Emoji" };
        for (String familia : testadas) {
            Font f = new Font(familia, Font.PLAIN, 15);
            System.out.println(pad(familia) + " familiaReal=" + pad(f.getFamily())
                    + " canDisplay=" + f.canDisplay(LOCK));
        }

        List<String> comGlifo = new ArrayList<>();
        for (String familia : GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()) {
            if (new Font(familia, Font.PLAIN, 15).canDisplay(LOCK)) {
                comGlifo.add(familia);
            }
        }
        System.out.println();
        System.out.println("Familias com o glifo U+1F510 (" + comGlifo.size() + "):");
        for (String familia : comGlifo) {
            System.out.println("  " + familia);
        }

        System.out.println();
        System.out.println("Desenho no JTextArea (pixels de tinta para o cadeado):");
        for (String familia : new String[] { "Consolas", "Cascadia Mono", "Monospaced", "Dialog" }) {
            System.out.println("  " + pad(familia) + " tinta=" + inkOf(familia));
        }
    }

    /** Quantos pixels nao-brancos o JTextArea pinta para o texto com o cadeado. */
    private static int inkOf(String familia) {
        JTextArea area = new JTextArea("\uD83D\uDD10");
        area.setFont(new Font(familia, Font.PLAIN, 20));
        area.setSize(60, 40);
        area.setOpaque(true);
        BufferedImage img = new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(java.awt.Color.WHITE);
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

    private static String pad(String value) {
        return (value + "                    ").substring(0, 20);
    }
}
