package com.ce.bootstrap.desktop.ui;

import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import com.ce.bootstrap.desktop.security.CharArraySupport;
import com.ce.bootstrap.desktop.validation.CredentialValidator;

public class CredentialPanel extends JPanel {

    private final JTextField username = field();
    private final JTextField email = field();
    private final JPasswordField password = passwordField();
    private final JPasswordField confirm = passwordField();
    private final JCheckBox owned = new JCheckBox("Confirmo que controlo este correo");
    private final Map<String, JLabel> ruleLabels = new LinkedHashMap<>();
    private Consumer<Boolean> validityListener = valid -> {
    };

    public CredentialPanel() {
        setLayout(new GridBagLayout());
        setBackground(UiTheme.PANEL);
        setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(UiTheme.LINE),
            BorderFactory.createEmptyBorder(12, 14, 10, 14)));

        owned.setOpaque(false);
        owned.setForeground(UiTheme.TEXT);
        owned.setFont(UiTheme.LABEL);
        owned.addChangeListener(new ChangeListener() {
            @Override
            public void stateChanged(ChangeEvent e) {
                refreshRules();
            }
        });

        DocumentListener listener = new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                refreshRules();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                refreshRules();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                refreshRules();
            }
        };
        username.getDocument().addDocumentListener(listener);
        email.getDocument().addDocumentListener(listener);
        password.getDocument().addDocumentListener(listener);
        confirm.getDocument().addDocumentListener(listener);

        int row = 0;
        row = addRow(row, "Nombre de usuario", username);
        row = addRow(row, "Correo electrónico", email);
        row = addRow(row, "Contraseña", password);
        row = addRow(row, "Confirmación", confirm);

        GridBagConstraints check = constraints(0, row, 2);
        check.insets = new Insets(6, 0, 6, 0);
        add(owned, check);
        row++;

        String[] ids = {"username", "email", "len", "upper", "lower", "digit", "special", "match", "owned"};
        String[] labels = {
            "Usuario de 3 a 50 caracteres",
            "Correo con formato válido",
            "Mínimo 8 caracteres",
            "Al menos una mayúscula",
            "Al menos una minúscula",
            "Al menos un número",
            "Al menos un carácter especial",
            "Las contraseñas coinciden",
            "Propiedad del correo confirmada"
        };
        for (int i = 0; i < ids.length; i++) {
            JLabel rule = new JLabel("○  " + labels[i]);
            rule.setFont(UiTheme.SMALL);
            rule.setForeground(UiTheme.MUTED);
            ruleLabels.put(ids[i], rule);
            GridBagConstraints ruleCell = constraints(i % 2, row, 1);
            ruleCell.weightx = 0.5;
            ruleCell.insets = new Insets(1, 0, 1, 10);
            add(rule, ruleCell);
            if (i % 2 == 1) {
                row++;
            }
        }
        if (ids.length % 2 == 1) {
            row++;
        }
        refreshRules();
    }

    public void onValidityChanged(Consumer<Boolean> listener) {
        validityListener = listener == null ? valid -> {
        } : listener;
        validityListener.accept(evaluate().valid());
    }

    public String usernameText() {
        return username.getText();
    }

    public String emailText() {
        return email.getText();
    }

    public boolean emailOwned() {
        return owned.isSelected();
    }

    public char[] copyPassword() {
        return password.getPassword();
    }

    public char[] copyConfirm() {
        return confirm.getPassword();
    }

    public CredentialValidator.Outcome evaluate() {
        char[] pass = password.getPassword();
        char[] again = confirm.getPassword();
        try {
            return CredentialValidator.evaluate(
                username.getText(),
                email.getText(),
                pass,
                again,
                owned.isSelected());
        } finally {
            CharArraySupport.clear(pass);
            CharArraySupport.clear(again);
        }
    }

    public void clearSecrets() {
        password.setText("");
        confirm.setText("");
    }

    private void refreshRules() {
        CredentialValidator.Outcome outcome = evaluate();
        for (CredentialValidator.Rule rule : outcome.rules()) {
            JLabel label = ruleLabels.get(rule.id());
            if (label == null) {
                continue;
            }
            label.setText((rule.passed() ? "●  " : "○  ") + rule.label());
            label.setForeground(rule.passed() ? UiTheme.OK : UiTheme.MUTED);
        }
        validityListener.accept(outcome.valid());
    }

    void fillForTest(String user, String mail, char[] secret, boolean emailOwned) {
        username.setText(user);
        email.setText(mail);
        password.setText(secret == null ? "" : new String(secret));
        confirm.setText(secret == null ? "" : new String(secret));
        owned.setSelected(emailOwned);
        if (secret != null) {
            CharArraySupport.clear(secret);
        }
    }

    boolean secretsCleared() {
        char[] pass = password.getPassword();
        char[] again = confirm.getPassword();
        try {
            return pass.length == 0 && again.length == 0;
        } finally {
            CharArraySupport.clear(pass);
            CharArraySupport.clear(again);
        }
    }

    private int addRow(int row, String caption, java.awt.Component input) {
        JLabel label = new JLabel(caption);
        label.setFont(UiTheme.LABEL);
        label.setForeground(UiTheme.MUTED);
        add(label, constraints(0, row, 1));
        add(input, constraints(1, row, 1));
        return row + 1;
    }

    private static GridBagConstraints constraints(int x, int y, int width) {
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.gridx = x;
        gbc.gridy = y;
        gbc.gridwidth = width;
        gbc.weightx = x == 1 ? 1 : 0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;
        gbc.insets = new Insets(2, 0, 2, 10);
        return gbc;
    }

    private static JTextField field() {
        JTextField field = new JTextField(28);
        field.setFont(UiTheme.LABEL);
        return field;
    }

    private static JPasswordField passwordField() {
        JPasswordField field = new JPasswordField(28);
        field.setFont(UiTheme.LABEL);
        field.setEchoChar('•');
        return field;
    }
}
