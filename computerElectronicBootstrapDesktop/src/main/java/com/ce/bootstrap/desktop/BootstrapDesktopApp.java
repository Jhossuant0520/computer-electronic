package com.ce.bootstrap.desktop;

import java.awt.EventQueue;

import javax.swing.UIManager;

import com.ce.bootstrap.desktop.ui.BootstrapFrame;
import com.ce.bootstrap.desktop.ui.UiTheme;
import com.formdev.flatlaf.FlatDarkLaf;

public final class BootstrapDesktopApp {

    private BootstrapDesktopApp() {
    }

    public static void main(String[] args) {
        FlatDarkLaf.setup();
        UIManager.put("Component.focusWidth", 1);
        UIManager.put("TextField.background", UiTheme.NAVY);
        UIManager.put("TextField.foreground", UiTheme.TEXT);
        UIManager.put("PasswordField.background", UiTheme.NAVY);
        UIManager.put("PasswordField.foreground", UiTheme.TEXT);
        EventQueue.invokeLater(() -> {
            BootstrapFrame frame = new BootstrapFrame();
            frame.setVisible(true);
        });
    }
}
