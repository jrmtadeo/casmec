package com.jane.casmec.ui;

import com.jane.casmec.model.SessionUser;
import com.jane.casmec.service.CasmecService;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.util.Arrays;
import java.util.concurrent.ExecutionException;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LoginFrame extends JFrame {
    private static final Logger LOGGER = Logger.getLogger(LoginFrame.class.getName());

    private final CasmecService service;
    private final JTextField usernameField = new JTextField();
    private final JPasswordField passwordField = new JPasswordField();
    private final JLabel statusLabel = new JLabel("Checking the MySQL connection…");
    private final JButton loginButton = Theme.button("Sign in", true);
    private final JButton setupButton = Theme.button("First-time setup", false);

    public LoginFrame(CasmecService service) {
        this.service = service;
        setTitle("CASMEC — Secure sign in");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(820, 560));
        setSize(930, 640);
        setLocationRelativeTo(null);
        setContentPane(buildContent());
        setupButton.setVisible(false);
        loginButton.addActionListener(event -> signIn());
        setupButton.addActionListener(event -> showFirstAdminSetup());
        passwordField.addActionListener(event -> signIn());
        checkDatabaseSetup();
    }

    private JPanel buildContent() {
        JPanel root = new JPanel(new GridBagLayout());
        root.setBackground(Theme.CREAM);
        GridBagConstraints rootConstraints = new GridBagConstraints();
        rootConstraints.fill = GridBagConstraints.BOTH;
        rootConstraints.weighty = 1;
        rootConstraints.gridx = 0;
        rootConstraints.gridy = 0;
        rootConstraints.weightx = 0.9;
        root.add(buildWelcomePanel(), rootConstraints);

        rootConstraints.gridx = 1;
        rootConstraints.weightx = 1.1;
        root.add(buildLoginPanel(), rootConstraints);
        return root;
    }

    private JPanel buildWelcomePanel() {
        JPanel panel = new WelcomePanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createEmptyBorder(42, 38, 42, 34));

        JLabel monogram = new JLabel("C");
        monogram.setAlignmentX(LEFT_ALIGNMENT);
        monogram.setFont(new Font("Georgia", Font.BOLD, 24));
        monogram.setForeground(Theme.PAPER);
        monogram.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(255, 242, 229, 100)),
                BorderFactory.createEmptyBorder(9, 15, 9, 15)));

        JLabel title = new JLabel("CASMEC");
        title.setAlignmentX(LEFT_ALIGNMENT);
        title.setForeground(Theme.PAPER);
        title.setFont(new Font("Georgia", Font.BOLD, 38));

        JLabel subtitle = new JLabel("<html>Hospital management<br>record system</html>");
        subtitle.setAlignmentX(LEFT_ALIGNMENT);
        subtitle.setForeground(new Color(255, 239, 223));
        subtitle.setFont(new Font("Segoe UI", Font.PLAIN, 18));

        JLabel description = new JLabel(
                "<html><div style='width:250px'>A thoughtful space for appointments, clinical notes, follow-ups, and patient records.</div></html>");
        description.setAlignmentX(LEFT_ALIGNMENT);
        description.setForeground(new Color(242, 221, 207));
        description.setFont(new Font("Segoe UI", Font.PLAIN, 12));

        JLabel privacy = new JLabel(
                "<html><div style='width:250px'>Patient accounts are created by Admin / Front Desk. There is no public self-registration.</div></html>");
        privacy.setAlignmentX(LEFT_ALIGNMENT);
        privacy.setForeground(new Color(255, 230, 215));
        privacy.setFont(new Font("Segoe UI", Font.PLAIN, 11));

        panel.add(monogram);
        panel.add(Box.createVerticalStrut(34));
        panel.add(title);
        panel.add(Box.createVerticalStrut(8));
        panel.add(subtitle);
        panel.add(Box.createVerticalStrut(25));
        panel.add(description);
        panel.add(Box.createVerticalGlue());
        panel.add(privacy);
        return panel;
    }

    private JPanel buildLoginPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setBackground(Theme.CREAM);
        panel.setBorder(BorderFactory.createEmptyBorder(50, 52, 42, 52));

        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

        JLabel eyebrow = Theme.caps("Welcome back");
        eyebrow.setForeground(Theme.RED);
        JLabel heading = new JLabel("Sign in to CASMEC");
        heading.setFont(new Font("Segoe UI", Font.BOLD, 27));
        heading.setForeground(Theme.INK);
        JLabel copy = new JLabel("Use the account created for your role.");
        copy.setForeground(Theme.MUTED);
        copy.setFont(Theme.BODY);

        form.add(eyebrow);
        form.add(Box.createVerticalStrut(8));
        form.add(heading);
        form.add(Box.createVerticalStrut(7));
        form.add(copy);
        form.add(Box.createVerticalStrut(31));
        form.add(fieldLabel("Username"));
        form.add(Box.createVerticalStrut(7));
        Theme.styleField(usernameField);
        usernameField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        form.add(usernameField);
        form.add(Box.createVerticalStrut(17));
        form.add(fieldLabel("Password"));
        form.add(Box.createVerticalStrut(7));
        Theme.styleField(passwordField);
        passwordField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        form.add(passwordField);
        form.add(Box.createVerticalStrut(23));
        loginButton.setAlignmentX(LEFT_ALIGNMENT);
        loginButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        form.add(loginButton);
        form.add(Box.createVerticalStrut(12));
        setupButton.setAlignmentX(LEFT_ALIGNMENT);
        setupButton.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        form.add(setupButton);
        form.add(Box.createVerticalStrut(14));

        statusLabel.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        statusLabel.setForeground(Theme.MUTED);
        statusLabel.setAlignmentX(LEFT_ALIGNMENT);
        form.add(statusLabel);
        form.add(Box.createVerticalStrut(20));

        JLabel passwordHint = new JLabel("Passwords must contain at least 12 characters.");
        passwordHint.setFont(new Font("Segoe UI", Font.PLAIN, 10));
        passwordHint.setForeground(Theme.MUTED);
        passwordHint.setAlignmentX(LEFT_ALIGNMENT);
        form.add(passwordHint);

        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridx = 0;
        constraints.gridy = 0;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.weightx = 1;
        constraints.anchor = GridBagConstraints.CENTER;
        panel.add(form, constraints);
        return panel;
    }

    private JLabel fieldLabel(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.BODY_BOLD);
        label.setForeground(Theme.INK);
        label.setAlignmentX(LEFT_ALIGNMENT);
        return label;
    }

    private void checkDatabaseSetup() {
        SwingWorker<Integer, Void> worker = new SwingWorker<>() {
            @Override
            protected Integer doInBackground() throws Exception {
                return service.countUsers();
            }

            @Override
            protected void done() {
                try {
                    int count = get();
                    setupButton.setVisible(count == 0);
                    statusLabel.setText(count == 0
                            ? "No accounts exist yet. Create the first Admin / Front Desk account."
                            : "Use your assigned username and password.");
                    statusLabel.setForeground(count == 0 ? Theme.RED : Theme.MUTED);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showDatabaseError(exception);
                } catch (ExecutionException exception) {
                    showDatabaseError(exception.getCause());
                }
            }
        };
        worker.execute();
    }

    private void signIn() {
        char[] password = passwordField.getPassword();
        String username = usernameField.getText().trim();
        loginButton.setEnabled(false);
        statusLabel.setText("Signing in…");

        SwingWorker<SessionUser, Void> worker = new SwingWorker<>() {
            @Override
            protected SessionUser doInBackground() throws Exception {
                return service.authenticate(username, password);
            }

            @Override
            protected void done() {
                Arrays.fill(password, '\0');
                passwordField.setText("");
                loginButton.setEnabled(true);
                try {
                    SessionUser user = get();
                    if (user.mustChangePassword() && !changeTemporaryPassword(user)) {
                        statusLabel.setText("Change your temporary password to continue.");
                        return;
                    }
                    new CasmecFrame(user, service).setVisible(true);
                    dispose();
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    showDatabaseError(exception);
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
                    if (cause instanceof IllegalArgumentException) {
                        statusLabel.setText(cause.getMessage());
                        statusLabel.setForeground(Theme.RED);
                    } else {
                        showDatabaseError(cause);
                    }
                }
            }
        };
        worker.execute();
    }

    private boolean changeTemporaryPassword(SessionUser user) {
        JPasswordField newPassword = new JPasswordField(20);
        JPasswordField confirmPassword = new JPasswordField(20);
        Theme.styleField(newPassword);
        Theme.styleField(confirmPassword);
        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(Theme.PAPER);
        addFormRow(form, 0, "New password", newPassword);
        addFormRow(form, 1, "Confirm password", confirmPassword);

        while (true) {
            int choice = JOptionPane.showConfirmDialog(
                    this, form, "Change temporary password",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (choice != JOptionPane.OK_OPTION) {
                return false;
            }
            char[] first = newPassword.getPassword();
            char[] second = confirmPassword.getPassword();
            try {
                if (!Arrays.equals(first, second)) {
                    JOptionPane.showMessageDialog(this, "The passwords do not match.", "Check password",
                            JOptionPane.WARNING_MESSAGE);
                    continue;
                }
                service.changePassword(user, first);
                return true;
            } catch (Exception exception) {
                showError(exception);
                return false;
            } finally {
                Arrays.fill(first, '\0');
                Arrays.fill(second, '\0');
            }
        }
    }

    private void showFirstAdminSetup() {
        JTextField fullName = new JTextField(22);
        JTextField username = new JTextField(22);
        JPasswordField password = new JPasswordField(22);
        JPasswordField confirm = new JPasswordField(22);
        Theme.styleField(fullName);
        Theme.styleField(username);
        Theme.styleField(password);
        Theme.styleField(confirm);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(Theme.PAPER);
        addFormRow(form, 0, "Full name", fullName);
        addFormRow(form, 1, "Username", username);
        addFormRow(form, 2, "Password (12+ characters)", password);
        addFormRow(form, 3, "Confirm password", confirm);
        JLabel note = new JLabel("<html><div style='width:340px'>This creates the first Admin / Front Desk account. Patient accounts can only be created from the signed-in front desk.</div></html>");
        note.setForeground(Theme.MUTED);
        note.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        addFormRow(form, 4, "", note);

        int result = JOptionPane.showConfirmDialog(this, form, "First-time CASMEC setup",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) {
            return;
        }

        char[] first = password.getPassword();
        char[] second = confirm.getPassword();
        try {
            if (!Arrays.equals(first, second)) {
                throw new IllegalArgumentException("The passwords do not match.");
            }
            service.createInitialAdmin(fullName.getText(), username.getText(), first);
            setupButton.setVisible(false);
            statusLabel.setText("Admin account created. Sign in with your new credentials.");
            statusLabel.setForeground(new Color(41, 118, 91));
            usernameField.setText(username.getText().trim());
            passwordField.requestFocusInWindow();
        } catch (Exception exception) {
            showError(exception);
        } finally {
            Arrays.fill(first, '\0');
            Arrays.fill(second, '\0');
        }
    }

    private static void addFormRow(JPanel panel, int row, String labelText, java.awt.Component field) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridy = row;
        constraints.insets = new Insets(6, 8, 6, 8);
        constraints.anchor = GridBagConstraints.WEST;
        if (!labelText.isEmpty()) {
            constraints.gridx = 0;
            panel.add(new JLabel(labelText), constraints);
        }
        constraints.gridx = 1;
        constraints.weightx = 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        panel.add(field, constraints);
    }

    private void showDatabaseError(Throwable error) {
        LOGGER.log(Level.SEVERE, "CASMEC database operation failed.", error);
        statusLabel.setText("Database unavailable. Check MySQL, schema.sql, and casmec.properties.");
        statusLabel.setForeground(Theme.RED);
        JOptionPane.showMessageDialog(this,
                "CASMEC could not connect to MySQL or complete the operation.\n"
                        + "Check that MySQL is running, database\\schema.sql has been applied, and "
                        + "casmec.properties has the correct connection settings.\n\n"
                        + safeMessage(error),
                "Database connection error", JOptionPane.ERROR_MESSAGE);
    }

    private void showError(Throwable error) {
        LOGGER.log(Level.SEVERE, "CASMEC setup or password operation failed.", error);
        JOptionPane.showMessageDialog(this, safeMessage(error), "CASMEC", JOptionPane.ERROR_MESSAGE);
    }

    private static String safeMessage(Throwable error) {
        if (error == null || error.getMessage() == null || error.getMessage().isBlank()) {
            return "An unexpected error occurred.";
        }
        return error.getMessage();
    }

    private static final class WelcomePanel extends JPanel {
        private WelcomePanel() {
            setBackground(Theme.RED_DARK);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(255, 225, 203, 24));
            g.drawOval(getWidth() - 230, getHeight() - 255, 250, 250);
            g.drawOval(getWidth() - 195, getHeight() - 220, 180, 180);
            g.setColor(new Color(255, 225, 203, 12));
            g.fillOval(getWidth() - 155, getHeight() - 180, 100, 100);
            g.dispose();
        }
    }
}
