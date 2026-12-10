package com.jane.casmec.ui;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.UIManager;
import javax.swing.border.Border;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Font;
import java.awt.Insets;

public final class Theme {
    public static final Color RED = new Color(151, 54, 48);
    public static final Color RED_DARK = new Color(105, 38, 35);
    public static final Color RED_LIGHT = new Color(183, 85, 74);
    public static final Color CREAM = new Color(247, 241, 229);
    public static final Color PAPER = new Color(255, 253, 248);
    public static final Color INK = new Color(54, 43, 37);
    public static final Color MUTED = new Color(119, 106, 96);
    public static final Color BORDER = new Color(226, 216, 201);
    public static final Color PALE_RED = new Color(248, 231, 223);
    public static final Color GOLD = new Color(188, 132, 74);
    public static final Font BODY = new Font("Segoe UI", Font.PLAIN, 13);
    public static final Font BODY_BOLD = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font TITLE = new Font("Segoe UI", Font.BOLD, 25);
    public static final Font SMALL_CAPS = new Font("Segoe UI", Font.BOLD, 10);

    private Theme() {
    }

    public static void install() {
        UIManager.put("OptionPane.background", PAPER);
        UIManager.put("Panel.background", PAPER);
        UIManager.put("Button.font", BODY_BOLD);
        UIManager.put("Label.font", BODY);
        UIManager.put("TextField.font", BODY);
        UIManager.put("PasswordField.font", BODY);
        UIManager.put("TextArea.font", BODY);
        UIManager.put("ComboBox.font", BODY);
        UIManager.put("Table.font", BODY);
        UIManager.put("Table.rowHeight", 34);
    }

    public static JButton button(String text, boolean primary) {
        JButton button = new JButton(text);
        button.setFont(BODY_BOLD);
        button.setOpaque(true);
        button.setFocusPainted(false);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.setMargin(new Insets(10, 17, 10, 17));
        button.setForeground(PAPER);
        button.setBackground(primary ? RED : RED_DARK);
        button.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(primary ? RED : RED_DARK),
                BorderFactory.createEmptyBorder(3, 5, 3, 5)));
        return button;
    }

    public static Border cardBorder() {
        return BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                BorderFactory.createEmptyBorder(18, 19, 18, 19));
    }

    public static void styleTable(JTable table) {
        table.setFont(BODY);
        table.setForeground(INK);
        table.setBackground(PAPER);
        table.setSelectionBackground(PALE_RED);
        table.setSelectionForeground(RED_DARK);
        table.setRowHeight(35);
        table.setShowGrid(false);
        table.setIntercellSpacing(new java.awt.Dimension(0, 1));
        table.getTableHeader().setFont(SMALL_CAPS);
        table.getTableHeader().setForeground(MUTED);
        table.getTableHeader().setBackground(CREAM);
        table.getTableHeader().setReorderingAllowed(false);
        table.setFillsViewportHeight(true);
    }

    public static JLabel caps(String text) {
        JLabel label = new JLabel(text.toUpperCase());
        label.setFont(SMALL_CAPS);
        label.setForeground(MUTED);
        return label;
    }

    public static void styleField(JComponent component) {
        component.setFont(BODY);
        component.setForeground(INK);
        component.setBackground(PAPER);
        component.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                BorderFactory.createEmptyBorder(8, 10, 8, 10)));
    }
}
