/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.configstore.SectionDiff;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.row.TextAreaRow;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.textfield.TextArea;

import java.nio.file.Path;
import java.util.List;

/**
 * Instantanés de la configuration : export sur le serveur, lecture, aperçu des différences,
 * restauration — depuis un instantané enregistré ou un XML collé.
 *
 * <p>Toute restauration exporte d'abord l'état courant : elle se défait en restaurant l'instantané
 * {@code before-restore} qu'elle laisse.
 */
public final class SnapshotPart extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final GridTable<Path> saved;
    private final TextArea imported = new TextArea();

    public SnapshotPart(PanelContext context) {
        this.context = context;
        this.saved = context.table();
        getContent().setPadding(false);

        saved.addDynamicColumn(context.translate("CsColFile"), path -> path.getFileName().toString());
        saved.addComponentColumn(context.translate("CsColActions"), this::actions);
        saved.setEmptyState(EmptyState.builder(context.translate("CsSnapshotEmpty")).compact(true).build());

        imported.setWidthFull();
        imported.setMinHeight("10em");

        final Rules rules = new Rules();
        final FormComponent form = new FormComponent();
        form.add(rules.createTitle(context.translate("CsSnapshotTitle")),
                PanelDialogs.action(context.translate("CsSnapshotExport"), ButtonClass.buttonGreen, this::export),
                rules.createRuleLabelLeft(context.translate("CsSnapshotSaved") + " — " + context.snapshots().directory()),
                saved,
                rules.createRuleGuideLine(),
                new TextAreaRow(context.translate("CsSnapshotImport"), context.translate("CsSnapshotImportHelp"), imported));
        form.createMultiColumnRow(
                PanelDialogs.action(context.translate("CsPreview"), ButtonClass.buttonBlue, () -> preview(imported.getValue())),
                PanelDialogs.action(context.translate("CsRestore"), ButtonClass.buttonRed, () -> restore(imported.getValue())));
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

    private HorizontalLayout actions(Path file) {
        return new HorizontalLayout(
                PanelDialogs.button(context.translate("CsView"), () -> context.attempt(() ->
                        PanelDialogs.showText(context, file.getFileName().toString(), context.snapshots().read(file)))),
                PanelDialogs.button(context.translate("CsPreview"), () -> context.attempt(() ->
                        preview(context.snapshots().read(file)))),
                PanelDialogs.button(context.translate("CsRestore"), () -> context.attempt(() ->
                        restore(context.snapshots().read(file)))));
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
