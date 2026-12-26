/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.configstore.SectionDiff;
import com.projectt48.T9.configstore.SnapshotService;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.row.ImportRow;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Instantanés de la configuration : export sur le serveur, lecture, aperçu des différences, restauration,
 * téléchargement et suppression. Un fichier déposé rejoint la liste sans rien restaurer.
 *
 * <p>Toute restauration exporte d'abord l'état courant : elle se défait en restaurant l'instantané
 * {@code before-restore} qu'elle laisse.
 */
public final class SnapshotPart extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final GridTable<Path> saved;

    public SnapshotPart(PanelContext context) {
        this.context = context;
        this.saved = context.table();
        getContent().setPadding(false);

        saved.addDynamicColumn(context.translate("CsColFile"), path -> path.getFileName().toString());
        saved.addComponentColumn(context.translate("CsColActions"), this::actions);
        saved.setEmptyState(EmptyState.builder(context.translate("CsSnapshotEmpty")).compact(true).build());

        final Rules rules = new Rules();
        final FormComponent form = new FormComponent();
        form.add(rules.createTitle(context.translate("CsSnapshotTitle")),
                PanelDialogs.action(context.translate("CsSnapshotExport"), ButtonClass.buttonGreen, this::export),
                rules.createRuleLabelLeft(context.translate("CsSnapshotSaved") + " — " + context.snapshots().directory()),
                saved,
                ImportRow.builder(new String[]{".xml"}, this::importSnapshot)
                        .label(context.translate("CsSnapshotImport"))
                        .icon(PanelDialogs.uploadIcon())
                        .buttonText(context.translate("CsChooseFile"))
                        .dropText(context.translate("CsDropFile"))
                        .confirm(context.translate("CsSnapshotImport"), context.translate("CsSnapshotImportConfirm"),
                                context.translate("CsConfirm"), context.translate("CsCancel"))
                        .messages(context.translate("CsSnapshotImported"), context.translate("CsActionFailed") + " —",
                                context.translate("CsFileRejected"))
                        .build());
        getContent().add(form);
        refresh();
    }

    private void refresh() {
        saved.setItems(context.snapshots().list());
    }

    private void export() {
        context.attempt(() -> {
            final Path file = context.snapshots().exportToFile(context.currentActor(), null);
            PanelDialogs.notify(context.translate("CsSnapshotExported") + " " + file.getFileName(), true);
            refresh();
        });
    }

    private void importSnapshot(File received, String name) {
        try {
            context.snapshots().importXml(Files.readString(received.toPath(), StandardCharsets.UTF_8), context.currentActor());
        } catch (IOException e) {
            throw new IllegalStateException(name + " : " + e.getMessage(), e);
        }
        refresh();
    }

    private HorizontalLayout actions(Path file) {
        // le téléchargement se fait hors de l'écran, sans session d'où tirer l'utilisateur
        final String actor = context.currentActor();
        final SnapshotService snapshots = context.snapshots();
        return new HorizontalLayout(
                PanelDialogs.button(context.translate("CsView"), () -> context.attempt(() ->
                        PanelDialogs.showText(context, file.getFileName().toString(), context.snapshots().read(file)))),
                PanelDialogs.button(context.translate("CsPreview"), () -> context.attempt(() ->
                        preview(context.snapshots().read(file)))),
                PanelDialogs.button(context.translate("CsRestore"), () -> context.attempt(() ->
                        restore(context.snapshots().read(file)))),
                PanelDownload.button(context.translate("CsDownload"), file.getFileName().toString(), "application/xml",
                        () -> snapshots.download(file, actor).getBytes(StandardCharsets.UTF_8)),
                PanelDialogs.button(context.translate("CsDelete"), () -> PanelDialogs.confirm(context, context.translate("CsDelete"),
                        context.translate("CsDeleteFileConfirm").formatted(file.getFileName()), () -> {
                            context.snapshots().delete(file, context.currentActor());
                            PanelDialogs.notify(context.translate("CsDeleted") + " " + file.getFileName(), true);
                            refresh();
                        })));
    }

    private void preview(String xml) {
        context.attempt(() -> {
            final List<SectionDiff> diffs = context.snapshots().preview(xml);
            final GridTable<SectionDiff> grid = context.table();
            grid.addDynamicColumn(context.translate("CsSection"), diff -> context.name(diff.id()));
            grid.addDynamicColumn(context.translate("CsColKind"), diff -> context.label(diff.kind()));
            grid.addDynamicColumn(context.translate("CsColMode"), diff -> diff.mode() == null ? "—" : context.label(diff.mode()));
            grid.addDynamicColumn(context.translate("CsColError"), SectionDiff::error);
            grid.addComponentColumn(context.translate("CsColActions"), diff -> PanelDialogs.button(context.translate("CsView"),
                    () -> PanelDialogs.showCompare(context, context.name(diff.id()),
                            context.translate("CsCurrent"), diff.currentXml(), context.translate("CsIncoming"), diff.incomingXml())));
            grid.setItems(diffs);
            PanelDialogs.open(context, context.translate("CsPreview"), grid);
        });
    }

    private void restore(String xml) {
        PanelDialogs.confirm(context, context.translate("CsRestore"), context.translate("CsRestoreConfirm"), () -> {
            final List<SectionDiff> diffs = context.snapshots().restore(xml, context.currentActor());
            final long applied = diffs.stream().filter(SectionDiff::applicable).count();
            if (applied == 0) {
                PanelDialogs.notify(context.translate("CsNothingToRestore"), true);
                return;
            }
            if (diffs.stream().anyMatch(diff -> diff.applicable() && diff.mode() == ApplyMode.REDEPLOY)) {
                context.redeployAction().ifPresent(Runnable::run);
            }
            PanelDialogs.notify(context.translate("CsRestored") + " " + applied, true);
            refresh();
        });
    }
}
