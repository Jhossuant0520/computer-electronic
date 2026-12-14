package com.ce.bootstrap.desktop.ui;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.EventQueue;
import java.awt.FlowLayout;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.WindowConstants;

import com.ce.bootstrap.desktop.config.LaunchTarget;
import com.ce.bootstrap.desktop.process.BootstrapLaunchController;
import com.ce.bootstrap.desktop.process.BootstrapProcessLauncher;
import com.ce.bootstrap.desktop.process.InitSubmission;
import com.ce.bootstrap.desktop.process.LaunchRequest;
import com.ce.bootstrap.desktop.process.ProcessExecutionResult;
import com.ce.bootstrap.desktop.security.CharArraySupport;
import com.ce.bootstrap.desktop.validation.CredentialValidator;

public class BootstrapFrame extends JFrame {

    private final CredentialPanel credentials = new CredentialPanel();
    private final DatasourceStatusPanel status = new DatasourceStatusPanel();
    private final InitSubmission submission;
    private final LaunchTarget target;
    private final UiNotice notice;
    private final JButton initialize = new JButton("Inicializar sistema");
    private volatile boolean uiBusy;

    public BootstrapFrame() {
        this(
            new BootstrapLaunchController(new BootstrapProcessLauncher()),
            LaunchTarget.production(),
            ResultDialog::showProcess);
    }

    BootstrapFrame(InitSubmission submission, LaunchTarget target, UiNotice notice) {
        super("Computer & Electronic — Asistente de inicialización");
        this.submission = submission;
        this.target = target;
        this.notice = notice;
        setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        setMinimumSize(new Dimension(700, 480));
        getContentPane().setBackground(UiTheme.NAVY);
        getContentPane().setLayout(new BorderLayout(0, 8));
        ((JPanel) getContentPane()).setBorder(BorderFactory.createEmptyBorder(16, 20, 14, 20));

        getContentPane().add(header(), BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(0, 8));
        center.setOpaque(false);
        center.add(status, BorderLayout.NORTH);
        center.add(credentials, BorderLayout.CENTER);
        getContentPane().add(center, BorderLayout.CENTER);
        getContentPane().add(actions(), BorderLayout.SOUTH);

        credentials.onValidityChanged(this::updateInitialize);
        pack();
        setLocationRelativeTo(null);
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent event) {
                credentials.clearSecrets();
                submission.close();
            }
        });
    }

    private JPanel header() {
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JLabel title = new JLabel("COMPUTER & ELECTRONIC");
        title.setFont(UiTheme.DISPLAY);
        title.setForeground(UiTheme.TEXT);
        JLabel subtitle = new JLabel("Asistente de inicialización");
        subtitle.setFont(UiTheme.SUB);
        subtitle.setForeground(UiTheme.CYAN);
        header.add(title, BorderLayout.NORTH);
        header.add(subtitle, BorderLayout.SOUTH);
        return header;
    }

    private JPanel actions() {
        JPanel bar = new JPanel(new BorderLayout());
        bar.setOpaque(false);

        JLabel note = new JLabel("Una sola inicialización a la vez. Esta ventana no abre MariaDB.");
        note.setFont(UiTheme.SMALL);
        note.setForeground(UiTheme.MUTED);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);

        JButton review = new JButton("Revisar datos");
        styleSecondary(review);
        review.addActionListener(e -> ResultDialog.showValidation(this, credentials.evaluate()));

        stylePrimary(initialize);
        initialize.setEnabled(false);
        initialize.addActionListener(e -> startInitialization());

        buttons.add(review);
        buttons.add(initialize);
        bar.add(note, BorderLayout.WEST);
        bar.add(buttons, BorderLayout.EAST);
        return bar;
    }

    private void updateInitialize(boolean valid) {
        if (uiBusy) {
            initialize.setEnabled(false);
            initialize.setToolTipText("La inicialización ya está en curso.");
            return;
        }
        initialize.setEnabled(valid);
        initialize.setToolTipText(valid
            ? "Inicia el proceso de inicialización en segundo plano."
            : "Completa los datos antes de inicializar.");
    }

    void startInitialization() {
        if (uiBusy || submission.isBusy()) {
            return;
        }
        uiBusy = true;
        initialize.setEnabled(false);
        status.show(InitPresentation.VALIDATING, InitPresentation.Tone.READY);

        char[] password = credentials.copyPassword();
        char[] confirm = credentials.copyConfirm();
        try {
            CredentialValidator.Outcome outcome = CredentialValidator.evaluate(
                credentials.usernameText(),
                credentials.emailText(),
                password,
                confirm,
                credentials.emailOwned());
            if (!outcome.valid()) {
                uiBusy = false;
                status.show(InitPresentation.READY, InitPresentation.Tone.READY);
                updateInitialize(false);
                return;
            }
            LaunchRequest request = target.request(
                credentials.usernameText().trim(),
                credentials.emailText().trim(),
                password,
                credentials.emailOwned());
            password = null;
            status.show(InitPresentation.RUNNING, InitPresentation.Tone.READY);
            submission.submit(request).whenComplete((result, error) ->
                EventQueue.invokeLater(() -> finish(result, error)));
        } catch (RuntimeException ex) {
            finish(null, ex);
        } finally {
            CharArraySupport.clear(confirm);
            CharArraySupport.clear(password);
        }
    }

    private void finish(ProcessExecutionResult result, Throwable error) {
        uiBusy = false;
        credentials.clearSecrets();
        if (error != null) {
            status.show(InitPresentation.FAILED, InitPresentation.Tone.ERROR);
            notice.show(this, InitPresentation.FAILED, InitPresentation.messageFor(error));
        } else {
            InitPresentation.View view = InitPresentation.of(result);
            status.show(view.title(), view.tone());
            notice.show(this, view.title(), view.message());
        }
        updateInitialize(credentials.evaluate().valid());
    }

    private static void stylePrimary(JButton button) {
        button.setFont(UiTheme.LABEL.deriveFont(java.awt.Font.BOLD));
        button.setBackground(UiTheme.CYAN);
        button.setForeground(UiTheme.NAVY);
        button.setFocusPainted(false);
    }

    private static void styleSecondary(JButton button) {
        button.setFont(UiTheme.LABEL);
        button.setBackground(UiTheme.BUTTON);
        button.setForeground(UiTheme.TEXT);
        button.setFocusPainted(false);
    }

    JButton initializeButton() {
        return initialize;
    }

    String statusTitle() {
        return status.titleText();
    }

    InitSubmission submission() {
        return submission;
    }

    void fillForTest(String user, String mail, char[] secret, boolean emailOwned) {
        credentials.fillForTest(user, mail, secret, emailOwned);
    }

    boolean secretsCleared() {
        return credentials.secretsCleared();
    }
}
