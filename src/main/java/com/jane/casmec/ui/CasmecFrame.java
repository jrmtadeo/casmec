package com.jane.casmec.ui;

import com.jane.casmec.model.Role;
import com.jane.casmec.model.SessionUser;
import com.jane.casmec.service.CasmecService;
import com.jane.casmec.service.CasmecService.AdminSummary;
import com.jane.casmec.service.CasmecService.AppointmentRow;
import com.jane.casmec.service.CasmecService.DoctorOption;
import com.jane.casmec.service.CasmecService.MedicalRecordRow;
import com.jane.casmec.service.CasmecService.PatientRow;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class CasmecFrame extends JFrame {
    private static final Logger LOGGER = Logger.getLogger(CasmecFrame.class.getName());
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final SessionUser user;
    private final CasmecService service;
    private final CardLayout pageLayout = new CardLayout();
    private final JPanel pageStack = new JPanel(pageLayout);
    private final JPanel navigation = new JPanel();
    private final List<JButton> navigationButtons = new ArrayList<>();

    private JTable appointmentTable;
    private JTable patientTable;
    private JTable doctorTable;
    private JTable recordTable;
    private JTextArea recordDetails;
    private List<AppointmentRow> appointmentRows = List.of();
    private List<MedicalRecordRow> medicalRecords = List.of();
    private String selectedPage;

    public CasmecFrame(SessionUser user, CasmecService service) {
        this.user = user;
        this.service = service;
        setTitle("CASMEC — " + user.role().label());
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(980, 650));
        setSize(1260, 820);
        setLocationRelativeTo(null);
        setContentPane(buildWorkspace());
        buildRolePages();
        if (!navigationButtons.isEmpty()) {
            showPage(navigationButtons.get(0).getActionCommand());
        }
    }

    private JPanel buildWorkspace() {
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(Theme.CREAM);
        root.add(buildTopBar(), BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout());
        body.setBackground(Theme.CREAM);
        body.add(buildSidebar(), BorderLayout.WEST);
        pageStack.setBackground(Theme.CREAM);
        body.add(pageStack, BorderLayout.CENTER);
        root.add(body, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildTopBar() {
        JPanel header = new JPanel(new BorderLayout());
        header.setBackground(Theme.PAPER);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
                new EmptyBorder(10, 22, 10, 24)));

        JPanel brand = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        brand.setOpaque(false);
        JLabel monogram = new JLabel("C");
        monogram.setOpaque(true);
        monogram.setBackground(Theme.RED);
        monogram.setForeground(Theme.PAPER);
        monogram.setHorizontalAlignment(SwingConstants.CENTER);
        monogram.setFont(new Font("Georgia", Font.BOLD, 18));
        monogram.setPreferredSize(new Dimension(37, 37));
        JLabel brandText = new JLabel("<html><b>CASMEC</b><br><span style='font-size:9px;color:#776c63'>HOSPITAL MANAGEMENT RECORD SYSTEM</span></html>");
        brand.add(monogram);
        brand.add(brandText);
        header.add(brand, BorderLayout.WEST);

        JPanel account = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 4));
        account.setOpaque(false);
        JLabel identity = new JLabel("<html><b>" + escapeHtml(user.displayName())
                + "</b><br><span style='font-size:10px;color:#776c63'>" + user.role().label()
                + "</span></html>");
        identity.setHorizontalAlignment(SwingConstants.RIGHT);
        JButton logout = Theme.button("Sign out", false);
        logout.addActionListener(event -> {
            new LoginFrame(service).setVisible(true);
            dispose();
        });
        account.add(identity);
        account.add(logout);
        header.add(account, BorderLayout.EAST);
        return header;
    }

    private JPanel buildSidebar() {
        JPanel sidebar = new JPanel();
        sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
        sidebar.setPreferredSize(new Dimension(225, 0));
        sidebar.setBackground(Theme.RED_DARK);
        sidebar.setBorder(new EmptyBorder(24, 15, 20, 15));

        JLabel roleLabel = new JLabel(user.role().label().toUpperCase());
        roleLabel.setFont(Theme.SMALL_CAPS);
        roleLabel.setForeground(new Color(246, 209, 190));
        roleLabel.setBorder(new EmptyBorder(0, 10, 15, 0));
        roleLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(roleLabel);

        navigation.setLayout(new BoxLayout(navigation, BoxLayout.Y_AXIS));
        navigation.setOpaque(false);
        sidebar.add(navigation);
        sidebar.add(Box.createVerticalGlue());

        JLabel privacy = new JLabel("<html><div style='width:175px'>Role-based access · MySQL-backed records</div></html>");
        privacy.setFont(new Font("Segoe UI", Font.PLAIN, 10));
        privacy.setForeground(new Color(236, 206, 192));
        privacy.setBorder(new EmptyBorder(12, 10, 4, 0));
        privacy.setAlignmentX(Component.LEFT_ALIGNMENT);
        sidebar.add(privacy);
        return sidebar;
    }

    private void buildRolePages() {
        if (user.role() == Role.ADMIN_FRONTDESK) {
            addPage("overview", "Overview", "Today at a glance.", buildAdminOverview());
            addPage("appointments", "Appointments", "Review requests, assign doctors, and check patients in.", buildAdminAppointments());
            addPage("patients", "Patient registry", "Register new patients and issue their sign-in credentials.", buildPatients());
            addPage("doctors", "Doctor accounts", "Maintain active doctor accounts and their specialties.", buildDoctors());
        } else if (user.role() == Role.DOCTOR) {
            addPage("visits", "My appointments", "Appointments assigned to your doctor account.", buildDoctorVisits());
        } else if (user.role() == Role.PATIENT) {
            addPage("records", "My records", "Your visit history and doctor-scheduled follow-ups.", buildPatientRecords());
            addPage("patient-appointments", "Appointments", "Request a visit or review your appointment status.", buildPatientAppointments());
        }
    }

    private void addPage(String key, String title, String subtitle, JPanel content) {
        JPanel page = new JPanel(new BorderLayout(0, 18));
        page.setBackground(Theme.CREAM);
        page.setBorder(new EmptyBorder(28, 30, 30, 30));
        page.add(buildPageHeading(title, subtitle), BorderLayout.NORTH);
        page.add(content, BorderLayout.CENTER);
        pageStack.add(page, key);

        JButton item = new JButton(title);
        item.setActionCommand(key);
        item.setHorizontalAlignment(SwingConstants.LEFT);
        item.setFont(Theme.BODY_BOLD);
        item.setForeground(new Color(245, 225, 214));
        item.setBackground(Theme.RED_DARK);
        item.setOpaque(true);
        item.setBorder(new EmptyBorder(12, 11, 12, 10));
        item.setFocusPainted(false);
        item.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        item.setMaximumSize(new Dimension(Integer.MAX_VALUE, 45));
        item.addActionListener(event -> showPage(key));
        navigationButtons.add(item);
        navigation.add(item);
        navigation.add(Box.createVerticalStrut(5));
    }

    private JPanel buildPageHeading(String title, String subtitle) {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setOpaque(false);
        JLabel heading = new JLabel(title);
        heading.setFont(Theme.TITLE);
        heading.setForeground(Theme.INK);
        JLabel caption = new JLabel(subtitle);
        caption.setFont(Theme.BODY);
        caption.setForeground(Theme.MUTED);
        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        text.add(heading);
        text.add(Box.createVerticalStrut(5));
        text.add(caption);
        panel.add(text, BorderLayout.WEST);
        return panel;
    }

    private void showPage(String key) {
        selectedPage = key;
        pageLayout.show(pageStack, key);
        for (JButton button : navigationButtons) {
            boolean selected = key.equals(button.getActionCommand());
            button.setBackground(selected ? Theme.RED : Theme.RED_DARK);
            button.setForeground(selected ? Color.WHITE : new Color(245, 225, 214));
        }
    }

    private JPanel buildAdminOverview() {
        JPanel panel = new JPanel(new BorderLayout(0, 20));
        panel.setOpaque(false);

        JPanel cards = new JPanel(new java.awt.GridLayout(1, 4, 12, 12));
        cards.setOpaque(false);
        try {
            AdminSummary summary = service.getAdminSummary(user);
            cards.add(metricCard("REGISTERED PATIENTS", String.valueOf(summary.patientCount()), "Active patient accounts"));
            cards.add(metricCard("DOCTOR ACCOUNTS", String.valueOf(summary.doctorCount()), "Active doctor profiles"));
            cards.add(metricCard("REQUESTED", String.valueOf(summary.requestedCount()), "Need front-desk review"));
            cards.add(metricCard("TODAY", String.valueOf(summary.todayCount()), "Confirmed or checked in"));
        } catch (SQLException | SecurityException exception) {
            showError(exception);
            cards.add(metricCard("DATABASE", "Unavailable", "Refresh after reconnecting"));
        }

        JPanel lower = new JPanel(new BorderLayout(16, 0));
        lower.setOpaque(false);
        JPanel welcome = new JPanel();
        welcome.setLayout(new BoxLayout(welcome, BoxLayout.Y_AXIS));
        welcome.setBackground(Theme.PAPER);
        welcome.setBorder(Theme.cardBorder());
        JLabel welcomeTitle = new JLabel("A clear view of clinic activity");
        welcomeTitle.setFont(Theme.BODY_BOLD);
        welcomeTitle.setForeground(Theme.INK);
        JLabel welcomeText = new JLabel("<html><div style='width:310px'>Use the appointment queue to review requests, assign a doctor, and update visit status. Create patient and doctor accounts from their respective pages.</div></html>");
        welcomeText.setFont(Theme.BODY);
        welcomeText.setForeground(Theme.MUTED);
        welcome.add(welcomeTitle);
        welcome.add(Box.createVerticalStrut(9));
        welcome.add(welcomeText);

        JPanel quickActions = new JPanel();
        quickActions.setLayout(new BoxLayout(quickActions, BoxLayout.Y_AXIS));
        quickActions.setBackground(Theme.PALE_RED);
        quickActions.setBorder(Theme.cardBorder());
        JLabel actionsTitle = Theme.caps("Quick actions");
        actionsTitle.setForeground(Theme.RED_DARK);
        quickActions.add(actionsTitle);
        quickActions.add(Box.createVerticalStrut(14));
        quickActions.add(quickAction("Review appointments", "appointments"));
        quickActions.add(Box.createVerticalStrut(8));
        quickActions.add(quickAction("Register a patient", "patients"));
        quickActions.add(Box.createVerticalStrut(8));
        quickActions.add(quickAction("Add a doctor", "doctors"));

        lower.add(welcome, BorderLayout.CENTER);
        lower.add(quickActions, BorderLayout.EAST);
        panel.add(cards, BorderLayout.NORTH);
        panel.add(lower, BorderLayout.CENTER);
        return panel;
    }

    private JPanel metricCard(String label, String value, String note) {
        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(Theme.PAPER);
        card.setBorder(Theme.cardBorder());
        JLabel caption = Theme.caps(label);
        caption.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel number = new JLabel(value);
        number.setFont(new Font("Georgia", Font.BOLD, 26));
        number.setForeground(Theme.RED_DARK);
        number.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel description = new JLabel(note);
        description.setFont(new Font("Segoe UI", Font.PLAIN, 10));
        description.setForeground(Theme.MUTED);
        description.setAlignmentX(Component.LEFT_ALIGNMENT);
        card.add(caption);
        card.add(Box.createVerticalStrut(13));
        card.add(number);
        card.add(Box.createVerticalStrut(5));
        card.add(description);
        return card;
    }

    private JButton quickAction(String text, String page) {
        JButton button = new JButton("›  " + text);
        button.setHorizontalAlignment(SwingConstants.LEFT);
        button.setFont(Theme.BODY_BOLD);
        button.setForeground(Theme.RED_DARK);
        button.setBorderPainted(false);
        button.setContentAreaFilled(false);
        button.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        button.addActionListener(event -> showPage(page));
        return button;
    }

    private JPanel buildAdminAppointments() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);
        appointmentTable = createTable(new String[]{
                "DATE & TIME", "PATIENT", "ASSIGNED DOCTOR", "REQUEST TYPE", "REASON", "STATUS"
        });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        JButton refresh = Theme.button("Refresh", false);
        JButton review = Theme.button("Review selected", true);
        refresh.addActionListener(event -> refreshAppointments());
        review.addActionListener(event -> reviewAppointment());
        actions.add(refresh);
        actions.add(review);
        panel.add(actions, BorderLayout.NORTH);
        panel.add(new JScrollPane(appointmentTable), BorderLayout.CENTER);
        refreshAppointments();
        return panel;
    }

    private JPanel buildPatients() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);
        patientTable = createTable(new String[]{"PATIENT", "USERNAME", "DATE OF BIRTH", "PHONE"});
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        JButton register = Theme.button("Register patient", true);
        JButton refresh = Theme.button("Refresh list", false);
        register.addActionListener(event -> registerPatient());
        refresh.addActionListener(event -> refreshPatients());
        actions.add(register);
        actions.add(refresh);
        panel.add(actions, BorderLayout.NORTH);
        panel.add(new JScrollPane(patientTable), BorderLayout.CENTER);
        refreshPatients();
        return panel;
    }

    private JPanel buildDoctors() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);
        doctorTable = createTable(new String[]{"DOCTOR", "SPECIALIZATION"});
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        JButton add = Theme.button("Create doctor account", true);
        JButton refresh = Theme.button("Refresh list", false);
        add.addActionListener(event -> createDoctor());
        refresh.addActionListener(event -> refreshDoctors());
        actions.add(add);
        actions.add(refresh);
        panel.add(actions, BorderLayout.NORTH);
        panel.add(new JScrollPane(doctorTable), BorderLayout.CENTER);
        refreshDoctors();
        return panel;
    }

    private JPanel buildDoctorVisits() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);
        appointmentTable = createTable(new String[]{"DATE & TIME", "PATIENT", "SPECIALIZATION", "REASON", "STATUS"});
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        JButton refresh = Theme.button("Refresh visits", false);
        JButton record = Theme.button("Record selected visit", true);
        refresh.addActionListener(event -> refreshAppointments());
        record.addActionListener(event -> recordSelectedVisit());
        actions.add(refresh);
        actions.add(record);
        panel.add(actions, BorderLayout.NORTH);
        panel.add(new JScrollPane(appointmentTable), BorderLayout.CENTER);
        refreshAppointments();
        return panel;
    }

    private JPanel buildPatientRecords() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);
        recordTable = createTable(new String[]{"VISIT DATE", "DOCTOR", "SPECIALIZATION", "DIAGNOSIS"});
        recordDetails = new JTextArea(7, 40);
        recordDetails.setEditable(false);
        recordDetails.setLineWrap(true);
        recordDetails.setWrapStyleWord(true);
        recordDetails.setFont(Theme.BODY);
        recordDetails.setForeground(Theme.INK);
        recordDetails.setBackground(Theme.PAPER);
        recordDetails.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Theme.BORDER),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        recordTable.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                showSelectedRecord();
            }
        });

        JPanel lower = new JPanel(new BorderLayout(0, 7));
        lower.setOpaque(false);
        lower.add(Theme.caps("VISIT DETAILS & FOLLOW-UPS"), BorderLayout.NORTH);
        lower.add(new JScrollPane(recordDetails), BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        JButton refresh = Theme.button("Refresh records", false);
        refresh.addActionListener(event -> refreshPatientRecords());
        actions.add(refresh);

        JPanel stack = new JPanel(new BorderLayout(0, 10));
        stack.setOpaque(false);
        stack.add(new JScrollPane(recordTable), BorderLayout.CENTER);
        stack.add(lower, BorderLayout.SOUTH);
        panel.add(actions, BorderLayout.NORTH);
        panel.add(stack, BorderLayout.CENTER);
        refreshPatientRecords();
        return panel;
    }

    private JPanel buildPatientAppointments() {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setOpaque(false);
        appointmentTable = createTable(new String[]{"DATE & TIME", "DOCTOR", "REQUEST", "REASON", "STATUS"});
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        actions.setOpaque(false);
        JButton request = Theme.button("Request an appointment", true);
        JButton refresh = Theme.button("Refresh appointments", false);
        request.addActionListener(event -> requestAppointment());
        refresh.addActionListener(event -> refreshAppointments());
        actions.add(request);
        actions.add(refresh);

        JLabel rule = new JLabel("<html><div style='width:650px'>Choose a doctor who appears in your previous visit records, or request a general doctor. The front desk reviews and assigns general-doctor requests.</div></html>");
        rule.setForeground(Theme.MUTED);
        rule.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        JPanel wrapper = new JPanel(new BorderLayout(0, 10));
        wrapper.setOpaque(false);
        wrapper.add(actions, BorderLayout.NORTH);
        wrapper.add(rule, BorderLayout.CENTER);
        panel.add(wrapper, BorderLayout.NORTH);
        panel.add(new JScrollPane(appointmentTable), BorderLayout.CENTER);
        refreshAppointments();
        return panel;
    }

    private static JTable createTable(String[] columns) {
        DefaultTableModel model = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable table = new JTable(model);
        Theme.styleTable(table);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        return table;
    }

    private static JPanel createCard(String title, java.awt.Component content) {
        JPanel panel = new JPanel(new BorderLayout(0, 12));
        panel.setBackground(Theme.PAPER);
        panel.setBorder(Theme.cardBorder());
        JLabel heading = Theme.caps(title);
        panel.add(heading, BorderLayout.NORTH);
        panel.add(content, BorderLayout.CENTER);
        return panel;
    }

    private void refreshAppointments() {
        try {
            appointmentRows = switch (user.role()) {
                case ADMIN_FRONTDESK -> service.listAppointmentsForFrontdesk(user);
                case DOCTOR -> service.listAppointmentsForDoctor(user);
                case PATIENT -> service.listAppointmentsForPatient(user);
            };
            DefaultTableModel model = (DefaultTableModel) appointmentTable.getModel();
            model.setRowCount(0);
            for (AppointmentRow appointment : appointmentRows) {
                String dateTime = appointment.scheduledAt().format(DATE_TIME_FORMAT);
                if (user.role() == Role.ADMIN_FRONTDESK) {
                    model.addRow(new Object[]{
                            dateTime, appointment.patientName(),
                            appointment.doctorName() + " · " + appointment.specialization(),
                            appointment.requestType().equals("GENERAL_DOCTOR") ? "General doctor" : "Previous doctor",
                            appointment.reason(), appointment.status()
                    });
                } else if (user.role() == Role.DOCTOR) {
                    model.addRow(new Object[]{
                            dateTime, appointment.patientName(), appointment.specialization(),
                            appointment.reason(), appointment.status()
                    });
                } else {
                    model.addRow(new Object[]{
                            dateTime, appointment.doctorName(), appointment.requestType().equals("GENERAL_DOCTOR")
                                    ? "General doctor" : "Previous doctor",
                            appointment.reason(), appointment.status()
                    });
                }
            }
        } catch (SQLException | SecurityException exception) {
            showError(exception);
        }
    }

    private void refreshPatients() {
        try {
            List<PatientRow> patients = service.listPatients(user);
            DefaultTableModel model = (DefaultTableModel) patientTable.getModel();
            model.setRowCount(0);
            for (PatientRow patient : patients) {
                model.addRow(new Object[]{
                        patient.fullName(),
                        patient.username(),
                        patient.dateOfBirth() == null ? "—" : patient.dateOfBirth().format(DATE_FORMAT),
                        patient.phone() == null ? "—" : patient.phone()
                });
            }
        } catch (SQLException | SecurityException exception) {
            showError(exception);
        }
    }

    private void refreshDoctors() {
        try {
            List<DoctorOption> doctors = service.listDoctors(user);
            DefaultTableModel model = (DefaultTableModel) doctorTable.getModel();
            model.setRowCount(0);
            for (DoctorOption doctor : doctors) {
                model.addRow(new Object[]{doctor.displayName(), doctor.specialization()});
            }
        } catch (SQLException | SecurityException exception) {
            showError(exception);
        }
    }

    private void refreshPatientRecords() {
        try {
            medicalRecords = service.listMedicalRecordsForPatient(user);
            DefaultTableModel model = (DefaultTableModel) recordTable.getModel();
            model.setRowCount(0);
            for (MedicalRecordRow record : medicalRecords) {
                model.addRow(new Object[]{
                        record.visitDate().format(DATE_FORMAT),
                        record.doctorName(),
                        record.specialization(),
                        record.diagnosis()
                });
            }
            if (medicalRecords.isEmpty()) {
                recordDetails.setText("No visit records are available for this account yet.");
            } else {
                recordTable.setRowSelectionInterval(0, 0);
                showSelectedRecord();
            }
        } catch (SQLException | SecurityException exception) {
            showError(exception);
        }
    }

    private void showSelectedRecord() {
        if (recordTable == null || recordDetails == null) {
            return;
        }
        int selected = recordTable.getSelectedRow();
        if (selected < 0) {
            recordDetails.setText("Select a visit to view its findings, notes, and follow-up schedule.");
            return;
        }
        int modelRow = recordTable.convertRowIndexToModel(selected);
        if (modelRow >= medicalRecords.size()) {
            return;
        }
        MedicalRecordRow record = medicalRecords.get(modelRow);
        String followUps = record.followUps().isBlank() ? "None scheduled" : record.followUps();
        recordDetails.setText("Diagnosis: " + record.diagnosis()
                + "\n\nFindings:\n" + record.findings()
                + "\n\nDoctor's notes:\n" + record.notes()
                + "\n\nFollow-up schedule:\n" + followUps);
        recordDetails.setCaretPosition(0);
    }

    private AppointmentRow selectedAppointment() {
        int selected = appointmentTable.getSelectedRow();
        if (selected < 0) {
            JOptionPane.showMessageDialog(this, "Select an appointment first.", "No appointment selected",
                    JOptionPane.INFORMATION_MESSAGE);
            return null;
        }
        int modelRow = appointmentTable.convertRowIndexToModel(selected);
        return appointmentRows.get(modelRow);
    }

    private void reviewAppointment() {
        AppointmentRow appointment = selectedAppointment();
        if (appointment == null) {
            return;
        }
        if ("CANCELLED".equals(appointment.status()) || "COMPLETED".equals(appointment.status())) {
            JOptionPane.showMessageDialog(this, "This appointment is already closed.", "Appointment closed",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        try {
            List<DoctorOption> doctors = service.listDoctors(user);
            reviewAppointmentDialog(appointment, doctors);
        } catch (SQLException | SecurityException exception) {
            showError(exception);
        }
    }

    private void reviewAppointmentDialog(AppointmentRow appointment, List<DoctorOption> doctors) {
        DefaultComboBoxModel<DoctorOption> doctorModel = new DefaultComboBoxModel<>();
        DoctorOption unassigned = new DoctorOption(null, "General doctor — front desk assigns", "");
        doctorModel.addElement(unassigned);
        for (DoctorOption doctor : doctors) {
            doctorModel.addElement(doctor);
        }
        JComboBox<DoctorOption> doctorChoice = new JComboBox<>(doctorModel);
        for (int index = 0; index < doctorModel.getSize(); index++) {
            DoctorOption option = doctorModel.getElementAt(index);
            if (appointment.doctorId() != null && appointment.doctorId().equals(option.doctorId())) {
                doctorChoice.setSelectedIndex(index);
                break;
            }
        }

        String[] statuses = switch (appointment.status()) {
            case "REQUESTED" -> new String[]{"REQUESTED", "CONFIRMED", "CANCELLED"};
            case "CONFIRMED" -> new String[]{"CONFIRMED", "CHECKED_IN", "CANCELLED"};
            case "CHECKED_IN" -> new String[]{"CHECKED_IN", "CANCELLED"};
            default -> new String[]{appointment.status()};
        };
        JComboBox<String> statusChoice = new JComboBox<>(statuses);
        JTextField note = new JTextField(22);
        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(Theme.PAPER);
        addFormRow(form, 0, "Appointment", new JLabel(appointment.patientName()));
        addFormRow(form, 1, "Assign doctor", doctorChoice);
        addFormRow(form, 2, "Visit status", statusChoice);
        addFormRow(form, 3, "Front-desk note", note);

        int result = JOptionPane.showConfirmDialog(this, form, "Review appointment",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) {
            return;
        }
        DoctorOption selectedDoctor = (DoctorOption) doctorChoice.getSelectedItem();
        try {
            service.updateAppointment(
                    user,
                    appointment,
                    (String) statusChoice.getSelectedItem(),
                    selectedDoctor == null ? null : selectedDoctor.doctorId(),
                    note.getText());
            refreshAppointments();
            JOptionPane.showMessageDialog(this, "Appointment review saved.", "Saved",
                    JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException | IllegalArgumentException | SecurityException exception) {
            showError(exception);
        }
    }

    private void recordSelectedVisit() {
        AppointmentRow appointment = selectedAppointment();
        if (appointment == null) {
            return;
        }
        if (!"CONFIRMED".equals(appointment.status()) && !"CHECKED_IN".equals(appointment.status())) {
            JOptionPane.showMessageDialog(this,
                    "Only confirmed or checked-in appointments can be recorded.",
                    "Visit not ready", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        JTextField diagnosis = new JTextField(26);
        JTextArea findings = new JTextArea(4, 26);
        JTextArea notes = new JTextArea(3, 26);
        JTextField followUpDate = new JTextField(26);
        JTextField followUpNotes = new JTextField(26);
        styleTextArea(findings);
        styleTextArea(notes);
        Theme.styleField(diagnosis);
        Theme.styleField(followUpDate);
        Theme.styleField(followUpNotes);
        followUpDate.setToolTipText("Optional format: yyyy-MM-dd HH:mm");

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(Theme.PAPER);
        addFormRow(form, 0, "Patient", new JLabel(appointment.patientName()));
        addFormRow(form, 1, "Diagnosis", diagnosis);
        addFormRow(form, 2, "Findings", new JScrollPane(findings));
        addFormRow(form, 3, "Notes", new JScrollPane(notes));
        addFormRow(form, 4, "Follow-up (optional)", followUpDate);
        addFormRow(form, 5, "Follow-up notes", followUpNotes);

        int result = JOptionPane.showConfirmDialog(this, new JScrollPane(form), "Record visit",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) {
            return;
        }
        try {
            LocalDateTime followUpAt = followUpDate.getText().isBlank()
                    ? null : LocalDateTime.parse(followUpDate.getText().trim(), DATE_TIME_FORMAT);
            service.recordVisit(
                    user,
                    appointment.appointmentId(),
                    diagnosis.getText(),
                    findings.getText(),
                    notes.getText(),
                    followUpAt,
                    followUpNotes.getText());
            refreshAppointments();
            JOptionPane.showMessageDialog(this, "Visit record saved.", "Saved",
                    JOptionPane.INFORMATION_MESSAGE);
        } catch (DateTimeParseException exception) {
            showError(new IllegalArgumentException("Enter follow-up time as yyyy-MM-dd HH:mm.", exception));
        } catch (SQLException | IllegalArgumentException | SecurityException exception) {
            showError(exception);
        }
    }

    private void registerPatient() {
        JTextField fullName = new JTextField(24);
        JTextField username = new JTextField(24);
        JPasswordField temporaryPassword = new JPasswordField(24);
        JTextField dateOfBirth = new JTextField(24);
        JTextField phone = new JTextField(24);
        styleFields(fullName, username, temporaryPassword, dateOfBirth, phone);
        dateOfBirth.setToolTipText("Optional format: yyyy-MM-dd");

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(Theme.PAPER);
        addFormRow(form, 0, "Full name", fullName);
        addFormRow(form, 1, "Username", username);
        addFormRow(form, 2, "Temporary password (12+)", temporaryPassword);
        addFormRow(form, 3, "Date of birth (optional)", dateOfBirth);
        addFormRow(form, 4, "Phone (optional)", phone);
        JLabel note = new JLabel("<html><div style='width:390px'>The patient cannot create an account. Share the temporary password securely; the patient will be prompted to change it at first sign-in.</div></html>");
        note.setForeground(Theme.MUTED);
        note.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        addFormRow(form, 5, "", note);

        int result = JOptionPane.showConfirmDialog(this, form, "Register patient",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) {
            return;
        }
        char[] password = temporaryPassword.getPassword();
        try {
            LocalDate dob = dateOfBirth.getText().isBlank()
                    ? null : LocalDate.parse(dateOfBirth.getText().trim(), DATE_FORMAT);
            service.registerPatient(user, fullName.getText(), username.getText(), password, dob, phone.getText());
            refreshPatients();
            JOptionPane.showMessageDialog(this,
                    "Patient account created. The patient must change the temporary password at first sign-in.",
                    "Patient registered", JOptionPane.INFORMATION_MESSAGE);
        } catch (DateTimeParseException exception) {
            showError(new IllegalArgumentException("Enter date of birth as yyyy-MM-dd.", exception));
        } catch (SQLException | IllegalArgumentException | SecurityException exception) {
            showError(exception);
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private void createDoctor() {
        JTextField fullName = new JTextField(24);
        JTextField username = new JTextField(24);
        JPasswordField temporaryPassword = new JPasswordField(24);
        JTextField specialization = new JTextField(24);
        styleFields(fullName, username, temporaryPassword, specialization);
        specialization.setToolTipText("For example, General Medicine or Pediatrics");

        JPanel form = new JPanel(new GridBagLayout());
        form.setBackground(Theme.PAPER);
        addFormRow(form, 0, "Full name", fullName);
        addFormRow(form, 1, "Username", username);
        addFormRow(form, 2, "Specialization", specialization);
        addFormRow(form, 3, "Temporary password (12+)", temporaryPassword);
        JLabel note = new JLabel("<html><div style='width:390px'>Create at least one general-practice doctor so general-doctor requests can be assigned by the front desk.</div></html>");
        note.setForeground(Theme.MUTED);
        note.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        addFormRow(form, 4, "", note);

        int result = JOptionPane.showConfirmDialog(this, form, "Create doctor account",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) {
            return;
        }
        char[] password = temporaryPassword.getPassword();
        try {
            service.createDoctor(user, fullName.getText(), username.getText(), password, specialization.getText());
            refreshDoctors();
            JOptionPane.showMessageDialog(this,
                    "Doctor account created. The doctor must change the temporary password at first sign-in.",
                    "Doctor added", JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException | IllegalArgumentException | SecurityException exception) {
            showError(exception);
        } finally {
            Arrays.fill(password, '\0');
        }
    }

    private void requestAppointment() {
        try {
            List<DoctorOption> previousDoctors = service.listPreviousDoctors(user);
            DefaultComboBoxModel<DoctorOption> model = new DefaultComboBoxModel<>();
            model.addElement(new DoctorOption(null, "General doctor — front desk assigns", ""));
            for (DoctorOption doctor : previousDoctors) {
                model.addElement(doctor);
            }
            JComboBox<DoctorOption> doctorChoice = new JComboBox<>(model);
            JTextField dateTime = new JTextField(25);
            JTextArea reason = new JTextArea(4, 25);
            Theme.styleField(dateTime);
            styleTextArea(reason);
            dateTime.setToolTipText("Format: yyyy-MM-dd HH:mm (24-hour time)");

            JPanel form = new JPanel(new GridBagLayout());
            form.setBackground(Theme.PAPER);
            addFormRow(form, 0, "Doctor", doctorChoice);
            addFormRow(form, 1, "Date & time", dateTime);
            addFormRow(form, 2, "Reason for visit", new JScrollPane(reason));
            int result = JOptionPane.showConfirmDialog(this, form, "Request an appointment",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (result != JOptionPane.OK_OPTION) {
                return;
            }

            DoctorOption selected = (DoctorOption) doctorChoice.getSelectedItem();
            LocalDateTime requestedAt = LocalDateTime.parse(dateTime.getText().trim(), DATE_TIME_FORMAT);
            service.requestAppointment(
                    user,
                    selected == null ? null : selected.doctorId(),
                    selected == null || selected.doctorId() == null ? "GENERAL_DOCTOR" : "PREVIOUS_DOCTOR",
                    requestedAt,
                    reason.getText());
            refreshAppointments();
            JOptionPane.showMessageDialog(this,
                    "Appointment request sent to the front desk for review.",
                    "Request submitted", JOptionPane.INFORMATION_MESSAGE);
        } catch (DateTimeParseException exception) {
            showError(new IllegalArgumentException("Enter date and time as yyyy-MM-dd HH:mm.", exception));
        } catch (SQLException | IllegalArgumentException | SecurityException exception) {
            showError(exception);
        }
    }

    private static void addFormRow(JPanel panel, int row, String labelText, Component field) {
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.gridy = row;
        constraints.insets = new Insets(6, 8, 6, 8);
        constraints.anchor = GridBagConstraints.WEST;
        if (!labelText.isEmpty()) {
            constraints.gridx = 0;
            constraints.weightx = 0;
            constraints.fill = GridBagConstraints.NONE;
            panel.add(new JLabel(labelText), constraints);
        }
        constraints.gridx = 1;
        constraints.weightx = 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        panel.add(field, constraints);
    }

    private static void styleFields(javax.swing.JComponent... fields) {
        for (javax.swing.JComponent field : fields) {
            Theme.styleField(field);
        }
    }

    private static void styleTextArea(JTextArea area) {
        area.setFont(Theme.BODY);
        area.setForeground(Theme.INK);
        area.setBackground(Theme.PAPER);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setBorder(BorderFactory.createEmptyBorder(8, 9, 8, 9));
    }

    private void showError(Throwable error) {
        LOGGER.log(Level.SEVERE, "CASMEC operation failed for " + user.role() + ".", error);
        String message = error.getMessage() == null || error.getMessage().isBlank()
                ? "The operation could not be completed." : error.getMessage();
        JOptionPane.showMessageDialog(this, message, "CASMEC", JOptionPane.ERROR_MESSAGE);
    }

    private static String escapeHtml(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
