/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.row.ExportRow;
import com.projectt48.vaadinUi.utils.FontAwesomeIcon;
import com.projectt48.vaadinUi.utils.FontAwesomeStyle;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Anchor;
import com.vaadin.flow.server.streams.DownloadHandler;
import com.vaadin.flow.server.streams.DownloadResponse;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Un fichier remis au navigateur, fabriqué au moment où il est demandé.
 *
 * <p>Il l'est hors du fil de l'écran, sans session : ce qu'il faut traduire ou lire à l'écran — les filtres
 * choisis, l'utilisateur — se retient avant.
 */
public final class PanelDownload {

    @FunctionalInterface
    public interface Content extends Serializable {
        byte[] read() throws IOException;
    }

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm");

    private PanelDownload() {
    }

    /** Dans une cellule de tableau, à côté de ses autres boutons. */
    public static Anchor button(String text, String fileName, String mediaType, Content content) {
        final Anchor link = new Anchor(handler(() -> fileName, mediaType, content), "");
        link.getElement().setAttribute("download", true);
        link.add(new Button(text));
        return link;
    }

    /** Dans un formulaire : le tableau affiché, daté du jour dans son nom. */
    static ExportRow csv(PanelContext context, String prefix, Content content) {
        return ExportRow.builder(ButtonClass.buttonGrey, context.translate("CsExportCsv"),
                        handler(() -> prefix + "-" + LocalDateTime.now().format(STAMP) + ".csv", CsvText.MEDIA_TYPE, content))
                .icon(FontAwesomeIcon.of(FontAwesomeStyle.SOLID, "fa-download"))
                .build();
    }

    private interface Name extends Serializable {
        String now();
    }

    private static DownloadHandler handler(Name name, String mediaType, Content content) {
        return DownloadHandler.fromInputStream(event -> {
            try {
                final byte[] bytes = content.read();
                return new DownloadResponse(new ByteArrayInputStream(bytes), name.now(), mediaType, bytes.length);
            } catch (IOException | RuntimeException gone) {
                // supprimé depuis l'affichage du tableau
                return DownloadResponse.error(404);
            }
        });
    }
}
