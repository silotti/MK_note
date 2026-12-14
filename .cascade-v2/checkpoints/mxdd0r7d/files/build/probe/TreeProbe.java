import java.awt.Font;

import javax.swing.JTextArea;
import javax.swing.plaf.TextUI;
import javax.swing.text.View;

/** Sonda descartavel: imprime a arvore de views da FallbackTextArea. */
public final class TreeProbe {

    public static void main(String[] args) {
        JTextArea area = new FallbackTextArea();
        area.setFont(new Font("Consolas", Font.PLAIN, 15));
        area.setSize(60, 40);
        area.setText(new String(Character.toChars(0x1F510)));
        TextUI ui = (TextUI) area.getUI();
        imprimir(ui.getRootView(area), 0);
    }

    private static void imprimir(View view, int nivel) {
        System.out.println("  ".repeat(nivel) + view.getClass().getName()
                + " elem=" + view.getElement().getClass().getSimpleName()
                + " leaf=" + view.getElement().isLeaf()
                + " range=" + view.getStartOffset() + ".." + view.getEndOffset()
                + " filhos=" + view.getViewCount());
        for (int i = 0; i < view.getViewCount(); i++) {
            imprimir(view.getView(i), nivel + 1);
        }
    }
}
