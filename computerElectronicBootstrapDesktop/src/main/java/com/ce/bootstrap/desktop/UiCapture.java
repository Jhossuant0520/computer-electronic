package com.ce.bootstrap.desktop;

import java.awt.image.BufferedImage;
import java.nio.file.Path;

import javax.imageio.ImageIO;
import javax.swing.UIManager;

import com.ce.bootstrap.desktop.ui.BootstrapFrame;
import com.ce.bootstrap.desktop.ui.UiTheme;
import com.formdev.flatlaf.FlatDarkLaf;

/** Exporta una captura estática de la ventana D1. No inicia el backend. */
public final class UiCapture {

    private UiCapture() {
    }

    public static void main(String[] args) throws Exception {
        FlatDarkLaf.setup();
        UIManager.put("TextField.background", UiTheme.NAVY);
        UIManager.put("TextField.foreground", UiTheme.TEXT);
        UIManager.put("PasswordField.background", UiTheme.NAVY);
        UIManager.put("PasswordField.foreground", UiTheme.TEXT);

        BootstrapFrame frame = new BootstrapFrame();
        frame.pack();
        frame.setVisible(true);
        frame.validate();
        Thread.sleep(400);
        BufferedImage image = new BufferedImage(frame.getWidth(), frame.getHeight(), BufferedImage.TYPE_INT_RGB);
        java.awt.Graphics2D graphics = image.createGraphics();
        graphics.setColor(UiTheme.NAVY);
        graphics.fillRect(0, 0, frame.getWidth(), frame.getHeight());
        frame.getRootPane().printAll(graphics);
        graphics.dispose();
        Path out = Path.of(args.length > 0 ? args[0] : "docs/capturas/d1-asistente.png");
        if (out.getParent() != null) {
            java.nio.file.Files.createDirectories(out.getParent());
        }
        ImageIO.write(image, "png", out.toFile());
        frame.dispose();
    }
}
