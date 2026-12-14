package com.ce.bootstrap.desktop.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

import com.ce.bootstrap.desktop.config.DesktopPaths;

/** Estado del motor. No abre conexiones. */
public class DatasourceStatusPanel extends JPanel {

    private final JLabel title = new JLabel(DesktopPaths.ENGINE_STATUS);

    public DatasourceStatusPanel() {
        setLayout(new BorderLayout(8, 4));
        setBackground(UiTheme.PANEL);
        setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(UiTheme.LINE),
            BorderFactory.createEmptyBorder(10, 14, 10, 14)));

        title.setFont(UiTheme.LABEL.deriveFont(java.awt.Font.BOLD, 14f));
        title.setForeground(UiTheme.CYAN);

        JLabel hint = new JLabel(DesktopPaths.ENGINE_HINT);
        hint.setFont(UiTheme.SMALL);
        hint.setForeground(UiTheme.MUTED);

        add(title, BorderLayout.NORTH);
        add(hint, BorderLayout.CENTER);
        setPreferredSize(new Dimension(640, 58));
    }

    public void show(String text, InitPresentation.Tone tone) {
        title.setText(text);
        title.setForeground(color(tone));
    }

    String titleText() {
        return title.getText();
    }

    private static Color color(InitPresentation.Tone tone) {
        return switch (tone) {
            case SUCCESS -> UiTheme.OK;
            case ERROR -> UiTheme.BAD;
            case READY -> UiTheme.CYAN;
        };
    }
}
