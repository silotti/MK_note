package mk.note;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;

/**
 * Diálogo "Fonte" do Bloco de notas: família, estilo e tamanho, com a prévia "AaBbYyZz".
 */
public final class FontDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    private static final String[] STYLE_NAMES = { "Normal", "Itálico", "Negrito", "Negrito itálico" };
    private static final int[] STYLE_VALUES = { Font.PLAIN, Font.ITALIC, Font.BOLD, Font.BOLD | Font.ITALIC };
    private static final Integer[] SIZE_VALUES = { 8, 9, 10, 11, 12, 14, 16, 18, 20, 22, 24, 28, 32, 36, 48, 72 };

    private final JList<String> familyList;
    private final JComboBox<String> styleBox = new JComboBox<>(STYLE_NAMES);
    private final JComboBox<Integer> sizeBox = new JComboBox<>(SIZE_VALUES);
    private final JLabel preview = new JLabel("AaBbYyZz", JLabel.CENTER);

    private Font result;

    private FontDialog(Window owner, Font current) {
        super(owner, "Fonte", ModalityType.APPLICATION_MODAL);

        String[] families = GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames();
        familyList = new JList<>(families);
        familyList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        familyList.setVisibleRowCount(12);
        familyList.setFixedCellWidth(230);
        familyList.setSelectedValue(current.getFamily(), true);

        styleBox.setSelectedIndex(styleIndex(current.getStyle()));
        sizeBox.setEditable(true);
        sizeBox.setSelectedItem(Integer.valueOf(current.getSize()));

        setContentPane(buildContent());
        setResizable(false);
        pack();
        setLocationRelativeTo(owner);
        updatePreview();
    }

    /** Mostra o diálogo e devolve a fonte escolhida, ou {@code null} se cancelado. */
    public static Font showDialog(Window owner, Font current) {
        FontDialog dialog = new FontDialog(owner, current);
        dialog.setVisible(true);
        return dialog.result;
    }

    private JPanel buildContent() {
        JScrollPane scroll = new JScrollPane(familyList);
        scroll.setPreferredSize(new Dimension(250, 260));

        JPanel options = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(2, 2, 2, 2);
        c.anchor = GridBagConstraints.WEST;
        c.gridx = 0;

        c.gridy = 0;
        options.add(new JLabel("Estilo:"), c);
        c.gridy = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        options.add(styleBox, c);

        c.gridy = 2;
        c.fill = GridBagConstraints.NONE;
        c.weightx = 0;
        options.add(new JLabel("Tamanho:"), c);
        c.gridy = 3;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        options.add(sizeBox, c);

        preview.setOpaque(true);
        preview.setBackground(java.awt.Color.WHITE);
        preview.setBorder(BorderFactory.createEtchedBorder());
        preview.setPreferredSize(new Dimension(190, 64));
        c.gridy = 4;
        c.insets = new Insets(12, 2, 2, 2);
        options.add(preview, c);

        JPanel center = new JPanel(new BorderLayout(10, 0));
        center.add(scroll, BorderLayout.WEST);
        center.add(options, BorderLayout.CENTER);

        JButton okButton = new JButton("OK");
        okButton.addActionListener(e -> accept());
        JButton cancelButton = new JButton("Cancelar");
        cancelButton.addActionListener(e -> dispose());

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 6));
        buttons.add(okButton);
        buttons.add(cancelButton);

        JPanel root = new JPanel(new BorderLayout());
        root.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));
        root.add(center, BorderLayout.CENTER);
        root.add(buttons, BorderLayout.SOUTH);

        familyList.addListSelectionListener(e -> updatePreview());
        styleBox.addActionListener(e -> updatePreview());
        sizeBox.addActionListener(e -> updatePreview());
        getRootPane().setDefaultButton(okButton);
        return root;
    }

    private void updatePreview() {
        String family = familyList.getSelectedValue();
        if (family == null) {
            return;
        }
        int size = Math.min(Math.max(currentSize(), 8), 36);
        preview.setFont(new Font(family, currentStyle(), size));
    }

    private void accept() {
        String family = familyList.getSelectedValue();
        int size = currentSize();
        if (family == null) {
            return;
        }
        if (size <= 0) {
            JOptionPane.showMessageDialog(this, "Informe um tamanho de fonte válido (ex.: 11).",
                    "Fonte", JOptionPane.ERROR_MESSAGE);
            return;
        }
        result = new Font(family, currentStyle(), size);
        dispose();
    }

    private int currentStyle() {
        int index = Math.max(0, styleBox.getSelectedIndex());
        return STYLE_VALUES[index];
    }

    private int currentSize() {
        Object item = sizeBox.getSelectedItem();
        if (item instanceof Integer value) {
            return value;
        }
        try {
            return Integer.parseInt(String.valueOf(item).trim());
        } catch (NumberFormatException ex) {
            return -1;
        }
    }

    private static int styleIndex(int style) {
        for (int i = 0; i < STYLE_VALUES.length; i++) {
            if (STYLE_VALUES[i] == style) {
                return i;
            }
        }
        return 0;
    }
}
