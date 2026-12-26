package com.projectt48.T9.view.part;

import com.projectt48.T9.context.I18n;
import com.projectt48.T9.service.UserLifecycleService;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.row.ExportRow;
import com.projectt48.vaadinUi.components.popup.Popup;
import com.projectt48.vaadinUi.utils.FontAwesomeIcon;
import com.projectt48.vaadinUi.utils.FontAwesomeStyle;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * Ce que T9 garde d'un compte, remis à son titulaire quand il récupère l'export de T10.
 *
 * <p>T10 prévient l'application et attend son accord, mais ne transporte pas ses données : son fichier n'a
 * que les siennes. T9 propose donc le sien à côté, dans l'écran où l'export est demandé.
 */
public final class AccountExportPopup {

    private static final String FILE_NAME = "T9-rgpd.json";

    private AccountExportPopup() {
    }

    /**
     * @throws RuntimeException si les données sont illisibles, ou s'il n'y a pas d'écran où les remettre ;
     *                          T10 garde alors la demande au lieu de produire un export incomplet
     */
    public static void offer(String idUser) {
        if (UI.getCurrent() == null) {
            throw new IllegalStateException("export demandé hors d'un écran : T9 ne peut pas remettre ses données");
        }
        final byte[] export = UserLifecycleService.exportUser(idUser).getBytes(StandardCharsets.UTF_8);
        final DownloadHandler download = DownloadHandler.fromInputStream(event ->
                new DownloadResponse(new ByteArrayInputStream(export), FILE_NAME, "application/json", export.length));

        final Popup popup = new Popup(false, "export-" + UUID.randomUUID());
        popup.setTitle(t("T9ExportTitle"));
        popup.add(new Span(t("T9ExportText")),
                ExportRow.builder(ButtonClass.buttonGreen, t("T9ExportDownload"), download).icon(FontAwesomeIcon.of(FontAwesomeStyle.SOLID, "fa-download")).build());
        popup.addFooter(new Button(t("CsClose"), event -> popup.close()));
        popup.open();
    }

    private static String t(String key) {
        return I18n.translate(I18n.Bundle.general, key);
    }
}
