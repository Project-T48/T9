/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.row.ButtonRow;
import com.projectt48.vaadinUi.components.form.row.TextFieldRow;
import com.projectt48.vaadinUi.components.popup.Popup;
import com.projectt48.vaadinUi.components.snackbar.SnackBar;
import com.projectt48.vaadinUi.utils.FontAwesomeIcon;
import com.projectt48.vaadinUi.utils.FontAwesomeStyle;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.textfield.TextArea;
import com.vaadin.flow.component.textfield.TextField;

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

        final Button confirm = button(context.translate("CsConfirm"), () -> {
            popup.close();
            context.attempt(onConfirm);
        });
        final Button cancel = button(context.translate("CsCancel"), popup::close);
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
        popup.add(new Span(message), new TextFieldRow(context.translate("CsTypeToConfirm") + " " + expected, null, typed));

        final Button confirm = button(context.translate("CsConfirm"), () -> {
            if (!expected.equals(typed.getValue())) {
                notify(context.translate("CsTypeToConfirm") + " " + expected, false);
                return;
            }
            popup.close();
            context.attempt(onConfirm);
        });
        popup.addFooter(confirm, button(context.translate("CsCancel"), popup::close));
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
        popup.addFooter(button(context.translate("CsClose"), popup::close));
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

    /**
     * Un geste posé dans un formulaire ou un bandeau : sa ligne d'action vaadinUi, qui lui donne son
     * style. Le style d'un bouton ne se pose pas à la main : c'est la ligne qui l'applique.
     */
    public static ButtonRow action(String text, ButtonClass style, Runnable action) {
        return new ButtonRow(style, button(text, action));
    }

    /**
     * Un bouton nu, là où une ligne d'action n'a pas sa place — cellule de tableau, pied de fenêtre,
     * barre de navigation —, comme les écrans de T10 le font.
     */
    public static Button button(String text, Runnable action) {
        return new Button(text, event -> action.run());
    }

    /** L'icône d'un bouton d'import : {@code ImportRow} ne lui donne pas de texte. */
    public static FontAwesomeIcon uploadIcon() {
        return FontAwesomeIcon.of(FontAwesomeStyle.SOLID, "fa-upload");
    }

    public static void notify(String message, boolean success) {
        new SnackBar(message, success ? SnackBar.Type.SUCCESS : SnackBar.Type.ERROR).show();
    }
}
