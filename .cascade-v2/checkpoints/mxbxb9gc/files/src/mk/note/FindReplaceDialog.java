package mk.note;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.geom.Rectangle2D;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.text.BadLocationException;

/**
 * Diálogo único de "Localizar" / "Substituir", no estilo do Bloco de notas:
 * direção da busca, diferenciar maiúsculas e busca circular.
 */
public final class FindReplaceDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private final NotepadFrame owner;
    private final JTextField findField = new JTextField(28);
    private final JTextField replaceField = new JTextField(28);
    private final JCheckBox matchCase = new JCheckBox("Diferenciar maiúsculas de minúsculas");
    private final JCheckBox wrapAround = new JCheckBox("Fazer busca circular", true);
    private final JRadioButton up = new JRadioButton("Para cima");
    private final JRadioButton down = new JRadioButton("Para baixo", true);
    private final JLabel message = new JLabel(" ");

    private final JPanel replaceRow = new JPanel(new BorderLayout(8, 0));
    private final JButton findNextButton = new JButton("Localizar próximo");
    private final JButton replaceButton = new JButton("Substituir");
    private final JButton replaceAllButton = new JButton("Substituir tudo");

    public FindReplaceDialog(NotepadFrame owner) {
        super(owner, "Localizar", false);
        this.owner = owner;
        setDefaultCloseOperation(HIDE_ON_CLOSE);
        setContentPane(buildContent());
        setReplaceMode(false);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
    }

    private JPanel buildContent() {
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(3, 6, 3, 6);
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;

        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 0;
        form.add(new JLabel("Localizar:"), c);
        c.gridx = 1;
        c.weightx = 1;
        form.add(findField, c);

        replaceRow.add(new JLabel("Substituir por:"), BorderLayout.WEST);
        replaceRow.add(replaceField, BorderLayout.CENTER);
        c.gridx = 0;
        c.gridy = 1;
        c.gridwidth = 2;
        c.weightx = 0;
        form.add(replaceRow, c);
        c.gridwidth = 1;

        JPanel direction = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        direction.setBorder(BorderFactory.createTitledBorder("Direção"));
        ButtonGroup group = new ButtonGroup();
        group.add(up);
        group.add(down);
        direction.add(up);
        direction.add(down);
        c.gridx = 0;
        c.gridy = 2;
        c.gridwidth = 2;
        form.add(direction, c);

        c.gridy = 3;
        form.add(matchCase, c);
        c.gridy = 4;
        form.add(wrapAround, c);
        c.gridy = 5;
        form.add(message, c);

        findNextButton.addActionListener(e -> findNext());
        replaceButton.addActionListener(e -> replaceCurrent());
        replaceAllButton.addActionListener(e -> replaceAll());
        JButton cancelButton = new JButton("Cancelar");
        cancelButton.addActionListener(e -> setVisible(false));

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 6));
        buttons.add(findNextButton);
        buttons.add(replaceButton);
        buttons.add(replaceAllButton);
        buttons.add(cancelButton);

        JPanel root = new JPanel(new BorderLayout());
        root.setBorder(BorderFactory.createEmptyBorder(6, 6, 0, 6));
        root.add(form, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(findNextButton);
        return root;
    }

    void setReplaceMode(boolean replace) {
        boolean changed = replaceRow.isVisible() != replace;
        setTitle(replace ? "Substituir" : "Localizar");
        replaceRow.setVisible(replace);
        replaceButton.setVisible(replace);
        replaceAllButton.setVisible(replace);
        if (changed) {
            pack();
            setLocationRelativeTo(owner);
        }
    }

    void setFindText(String text) {
        findField.setText(text);
        findField.selectAll();
    }

    void findFieldFocus() {
        findField.requestFocusInWindow();
        findField.selectAll();
    }

    /** Localiza a próxima ocorrência e seleciona no editor, devolvendo o foco a ele. */
    void findNext() {
        JTextArea area = owner.area();
        String needle = findField.getText();
        if (needle.isEmpty()) {
            message.setText("Digite o texto a localizar.");
            return;
        }

        String haystack = area.getText();
        String hay = matchCase.isSelected() ? haystack : haystack.toLowerCase(Locale.ROOT);
        String needleCmp = matchCase.isSelected() ? needle : needle.toLowerCase(Locale.ROOT);

        int found = -1;
        if (down.isSelected()) {
            found = hay.indexOf(needleCmp, area.getSelectionEnd());
            if (found < 0 && wrapAround.isSelected()) {
                found = hay.indexOf(needleCmp);
            }
        } else {
            int from = area.getSelectionStart() - 1;
            if (from >= 0) {
                found = hay.lastIndexOf(needleCmp, from);
            }
            if (found < 0 && wrapAround.isSelected()) {
                found = hay.lastIndexOf(needleCmp);
            }
        }

        if (found < 0) {
            notFound(needle);
            return;
        }
        message.setText(" ");
        area.setCaretPosition(found);
        area.moveCaretPosition(found + needle.length());
        scrollTo(area, found);
        area.requestFocusInWindow();
    }

    private void replaceCurrent() {
        JTextArea area = owner.area();
        String needle = findField.getText();
        if (needle.isEmpty()) {
            message.setText("Digite o texto a localizar.");
            return;
        }
        String selected = area.getSelectedText();
        boolean matches = selected != null && (matchCase.isSelected()
                ? selected.equals(needle)
                : selected.equalsIgnoreCase(needle));
        if (matches) {
            area.replaceSelection(replaceField.getText());
            message.setText(" ");
        }
        findNext();
    }

    private void replaceAll() {
        JTextArea area = owner.area();
        String needle = findField.getText();
        if (needle.isEmpty()) {
            message.setText("Digite o texto a localizar.");
            return;
        }
        String replacement = replaceField.getText();
        String text = area.getText();
        String hay = matchCase.isSelected() ? text : text.toLowerCase(Locale.ROOT);
        String needleCmp = matchCase.isSelected() ? needle : needle.toLowerCase(Locale.ROOT);

        StringBuilder result = new StringBuilder(text.length());
        int cursor = 0;
        int count = 0;
        while (cursor <= hay.length()) {
            int found = hay.indexOf(needleCmp, cursor);
            if (found < 0) {
                break;
            }
            result.append(text, cursor, found).append(replacement);
            cursor = found + needle.length();
            count++;
        }
        result.append(text, cursor, text.length());

        if (count == 0) {
            notFound(needle);
            return;
        }
        int selection = area.getSelectionStart();
        area.setText(result.toString());
        area.setCaretPosition(Math.min(selection, result.length()));
        message.setText(count + (count == 1 ? " ocorrência substituída." : " ocorrências substituídas."));
    }

    private void notFound(String needle) {
        message.setText("Não é possível localizar \"" + needle + "\"");
        Toolkit.getDefaultToolkit().beep();
    }

    private static void scrollTo(JTextArea area, int position) {
        try {
            Rectangle2D rect = area.modelToView2D(position);
            if (rect != null) {
                area.scrollRectToVisible(rect.getBounds());
            }
        } catch (BadLocationException ignored) {
            // posição inválida: nada a rolar
        }
    }
}
