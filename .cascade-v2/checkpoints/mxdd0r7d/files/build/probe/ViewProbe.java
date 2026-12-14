import java.awt.Font;

import javax.swing.JTextArea;
import javax.swing.plaf.TextUI;
import javax.swing.text.View;

/** Sonda descartavel: mostra a UI e a view usadas pela FallbackTextArea. */
public final class ViewProbe {

    public static void main(String[] args) {
        JTextArea comum = new JTextArea();
        JTextArea fallback = new FallbackTextArea();
        for (JTextArea area : new JTextArea[] { comum, fallback }) {
            area.setFont(new Font("Consolas", Font.PLAIN, 15));
            area.setSize(60, 40);
            area.setText("x");
            TextUI ui = (TextUI) area.getUI();
            View view = ui.getRootView(area);
            while (view.getViewCount() > 0) {
                view = view.getView(0);
            }
            System.out.println(area.getClass().getSimpleName()
                    + ": ui=" + ui.getClass().getName()
                    + " view=" + view.getClass().getName());
        }
    }
}
