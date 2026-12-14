package com.ce.bootstrap.desktop.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;

import javax.swing.BorderFactory;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;

import com.ce.bootstrap.desktop.validation.CredentialValidator;

/** Diálogos del asistente. El texto de inicialización no incluye secretos ni logs. */
public final class ResultDialog {

    private ResultDialog() {
    }

    public static void showValidation(JFrame owner, CredentialValidator.Outcome outcome) {
        JDialog dialog = new JDialog(owner, "Revisión local", true);
        dialog.setLayout(new BorderLayout());
        dialog.getContentPane().setBackground(UiTheme.NAVY);

        JLabel title = new JLabel(outcome.valid()
            ? "Los datos cumplen las reglas locales."
            : "Hay datos por corregir.");
        title.setForeground(outcome.valid() ? UiTheme.OK : UiTheme.BAD);
        title.setFont(UiTheme.LABEL.deriveFont(java.awt.Font.BOLD, 14f));
        title.setBorder(BorderFactory.createEmptyBorder(16, 16, 8, 16));

        JTextArea body = new JTextArea();
        body.setEditable(false);
        body.setLineWrap(true);
        body.setWrapStyleWord(true);
        body.setBackground(UiTheme.PANEL);
        body.setForeground(UiTheme.TEXT);
        body.setFont(UiTheme.SMALL);
        body.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        if (outcome.valid()) {
            body.setText("La revisión es solo local.\nNo se inició el proceso.\nEste escritorio no abre MariaDB.");
        } else {
            body.setText(String.join("\n", outcome.errors()));
        }

        dialog.add(title, BorderLayout.NORTH);
        dialog.add(new JScrollPane(body), BorderLayout.CENTER);
        dialog.setSize(new Dimension(460, 240));
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }

    public static void showProcess(JFrame owner, String titleText, String message) {
        JDialog dialog = new JDialog(owner, "Inicialización", true);
        dialog.setLayout(new BorderLayout());
        dialog.getContentPane().setBackground(UiTheme.NAVY);

        JLabel title = new JLabel(titleText);
        title.setForeground(InitPresentation.FAILED.equals(titleText) ? UiTheme.BAD : UiTheme.OK);
        title.setFont(UiTheme.LABEL.deriveFont(java.awt.Font.BOLD, 14f));
        title.setBorder(BorderFactory.createEmptyBorder(16, 16, 8, 16));

        JTextArea body = new JTextArea(message == null ? "" : message);
        body.setEditable(false);
        body.setLineWrap(true);
        body.setWrapStyleWord(true);
        body.setBackground(UiTheme.PANEL);
        body.setForeground(UiTheme.TEXT);
        body.setFont(UiTheme.SMALL);
        body.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        dialog.add(title, BorderLayout.NORTH);
        dialog.add(new JScrollPane(body), BorderLayout.CENTER);
        dialog.setSize(new Dimension(460, 220));
        dialog.setLocationRelativeTo(owner);
        dialog.setVisible(true);
    }
}
