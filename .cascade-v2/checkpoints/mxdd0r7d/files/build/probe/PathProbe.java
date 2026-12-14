import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;

import javax.swing.JTextArea;
import javax.swing.plaf.TextUI;
import javax.swing.text.View;

/** Sonda descartavel: separa a pintura pelo componente e a pintura direta da view. */
public final class PathProbe {

    public static void main(String[] args) {
        Font consolas = new Font("Consolas", Font.PLAIN, 15);
        String texto = new String(Character.toChars(0x1F510));
        FallbackTextArea area = new FallbackTextArea();
        area.setFont(consolas);
        area.setSize(60, 40);
        area.setText(texto);

        TextUI ui = (TextUI) area.getUI();
        View root = ui.getRootView(area);
        System.out.println("ui=" + ui.getClass().getName() + " root=" + root.getClass().getName()
                + " filhos=" + root.getViewCount() + " leaf=" + root.getElement().isLeaf());

        FallbackTextArea.DEBUG_LOG = "";
        System.out.println("paint do componente  -> tinta=" + tinta(g -> area.paint(g))
                + " log=" + FallbackTextArea.DEBUG_LOG);

        FallbackTextArea.DEBUG_LOG = "";
        System.out.println("paint direto na view -> tinta=" + tinta(g -> {
            root.setSize(60, 40);
            g.setClip(0, 0, 60, 40);
            root.paint(g, new Rectangle(0, 0, 60, 40));
        }) + " log=" + FallbackTextArea.DEBUG_LOG);
    }

    private static int tinta(java.util.function.Consumer<Graphics2D> desenho) {
        BufferedImage img = new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 60, 40);
        desenho.accept(g);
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
