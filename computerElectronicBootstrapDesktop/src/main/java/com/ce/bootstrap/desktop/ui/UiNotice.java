package com.ce.bootstrap.desktop.ui;

import javax.swing.JFrame;

/** Aviso modal de la ventana. Las pruebas pueden sustituirlo para no abrir un diálogo. */
@FunctionalInterface
public interface UiNotice {

    void show(JFrame owner, String title, String message);
}
