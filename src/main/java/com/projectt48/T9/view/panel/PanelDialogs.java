/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.vaadinUi.vaadinComposant.formcomposant.ButtonClass;
import com.projectt48.vaadinUi.vaadinComposant.popup.Popup;
import com.projectt48.vaadinUi.vaadinComposant.snackbar.SnackBar;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.row.TextFieldRow;

import java.util.UUID;

/**
 * Confirmations, lecture de XML, comparaison, notifications : les dialogues communs aux écrans
 * d'exploitation.
 */
public final class PanelDialogs {

    private PanelDialogs() {
    }

    /** Un geste qui modifie l'état de l'application ne part qu'après confirmation. */
    public static void confirm(PanelContext context, String title, String message, Runnable onConfirm) {
        final Popup popup = new Popup(false, "panel-" + UUID.randomUUID());
        popup.setTitle(title);
        popup.add(new Span(message));

        final Button confirm = button(context.translate("CsConfirm"), ButtonClass.buttonRed, () -> {
            popup.close();
            context.attempt(onConfirm);
        });
        final Button cancel = button(context.translate("CsCancel"), ButtonClass.buttonGrey, popup::close);
        popup.addFooter(confirm, cancel);
        popup.open();
    }

    /**
     * Confirmation renforcée pour une suppression : le geste ne part que si {@code expected} est saisi
     * exactement.
     */
    public static void confirmTyped(PanelContext context, String title, String message, String expected, Runnable onConfirm) {
        final Popup popup = new Popup(false, "panel-" + UUID.randomUUID());
        popup.setTitle(title);
        final TextField typed = new TextField();
        typed.setWidthFull();
        popup.add(new Span(message), new TextFieldRow(context.translate("CsTypeToConfirm") + " " + expected, null, typed, false));

        final Button confirm = button(context.translate("CsConfirm"), ButtonClass.buttonRed, () -> {
            if (!expected.equals(typed.getValue())) {
                notify(context.translate("CsTypeToConfirm") + " " + expected, false);
                return;
            }
            popup.close();
            context.attempt(onConfirm);
        });
        popup.addFooter(confirm, button(context.translate("CsCancel"), ButtonClass.buttonGrey, popup::close));
        popup.open();
    }

    public static void showText(PanelContext context, String title, String text) {
        open(context, title, readOnlyArea(null, text));
    }

    public static void showCompare(PanelContext context, String title, String leftLabel, String left,
                                   String rightLabel, String right) {
        open(context, title, compare(leftLabel, left, rightLabel, right));
    }

    public static Popup open(PanelContext context, String title, Component content) {
        final Popup popup = new Popup(false, "panel-" + UUID.randomUUID());
        popup.setTitle(title);
        popup.add(content);
        popup.addFooter(button(context.translate("CsClose"), ButtonClass.buttonGrey, popup::close));
        popup.open();
        return popup;
    }

    public static HorizontalLayout compare(String leftLabel, String left, String rightLabel, String right) {
        final HorizontalLayout layout = new HorizontalLayout(readOnlyArea(leftLabel, left), readOnlyArea(rightLabel, right));
        layout.setWidthFull();
        return layout;
    }

    public static TextArea readOnlyArea(String label, String value) {
        final TextArea area = label == null ? new TextArea() : new TextArea(label);
        area.setValue(value == null ? "" : value);
        area.setReadOnly(true);
        area.setWidthFull();
        area.setMaxHeight("28em");
        area.getStyle().set("font-family", "monospace");
        return area;
    }

    public static Button button(String text, ButtonClass style, Runnable action) {
        final Button button = new Button(text, event -> action.run());
        button.addClassName(style.name());
        return button;
    }

    public static void notify(String message, boolean success) {
        new SnackBar(message, success ? SnackBar.Type.SUCCESS : SnackBar.Type.ERROR).show();
    }
}
