/*
 *
 */
package com.projectt48.T9.view.panel;

import com.projectt48.T9.configstore.ApplyMode;
import com.projectt48.T9.configstore.ConfigSection;
import com.projectt48.T9.configstore.Revision;
import com.projectt48.T9.configstore.RevisionStatus;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.SelectRow;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;

import java.util.List;

/**
 * L'historique d'une section : chaque révision, son contenu, et le retour à une révision passée —
 * qui crée une révision de plus, appliquée selon le mode de la section.
 */
public final class RevisionHistoryPart extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final Select<ConfigSection<?>> section = new Select<>();
    private final GridTable<Revision> grid;

    public RevisionHistoryPart(PanelContext context) {
        this.context = context;
        this.grid = context.table();
        getContent().setPadding(false);

        final List<ConfigSection<?>> sections = context.store().sections();
        section.setItems(sections);
        section.setItemLabelGenerator(item -> context.name(item.id()) + " — " + context.label(item.mode()));
        section.addValueChangeListener(event -> refresh());

        grid.addDynamicColumn(context.translate("CsColRev"), revision -> "r" + revision.rev());
        grid.addDynamicColumn(context.translate("CsColDate"), revision -> PanelContext.formatTime(revision.timestamp()));
        grid.addDynamicColumn(context.translate("CsColActor"), revision -> context.name(revision.actor()));
        grid.addDynamicColumn(context.translate("CsColMode"), revision -> context.label(revision.applyMode()));
        grid.addDynamicColumn(context.translate("CsColStatus"), revision -> context.label(revision.status()));
        grid.addDynamicColumn(context.translate("CsColComment"), Revision::comment);
        grid.addComponentColumn(context.translate("CsColActions"), this::actions);
        grid.setEmptyState(EmptyState.builder(context.translate("CsHistoryEmpty")).compact(true).build());

        final FormComponent form = new FormComponent(LabelPosition.ASIDE);
        form.add(new Rules().createTitle(context.translate("CsHistoryTitle")),
                new SelectRow<>(context.translate("CsSection"), context.translate("CsSectionHelp"), section),
                PanelDialogs.action(context.translate("CsAdopt"), ButtonClass.buttonGrey, this::adopt),
                grid);
        getContent().add(form);

        if (!sections.isEmpty()) section.setValue(sections.getFirst());
    }

    /**
     * Reprend sans attendre le démarrage un fichier actif ou en attente modifié à la main : il devient
     * une révision, auteur {@code file}, et la valeur active est relue.
     */
    private void adopt() {
        if (section.isEmpty()) return;
        context.attempt(() -> {
            final int adopted = context.store().adoptExternalChanges(section.getValue()).size();
            PanelDialogs.notify(adopted == 0 ? context.translate("CsAdoptNone") : context.translate("CsAdopted") + " " + adopted, true);
            refresh();
        });
    }

    private void refresh() {
        grid.setItems(section.isEmpty() ? List.of() : context.store().history(section.getValue()));
    }

    private HorizontalLayout actions(Revision revision) {
        final ConfigSection<?> current = section.getValue();
        final HorizontalLayout actions = new HorizontalLayout();
        actions.add(PanelDialogs.button(context.translate("CsView"), () ->
                PanelDialogs.showText(context, context.name(current.id()) + " r" + revision.rev(),
                        context.store().revisionXml(current, revision.rev()).orElse(""))));

        if (revision.status() != RevisionStatus.ACTIVE && revision.status() != RevisionStatus.PENDING) {
            actions.add(PanelDialogs.button(context.translate("CsRollback"), () ->
                    PanelDialogs.confirm(context, context.translate("CsRollback"),
                            context.translate("CsRollbackConfirm") + " r" + revision.rev() + " (" + context.label(current.mode()) + ")",
                            () -> rollback(current, revision))));
        }
        return actions;
    }

    private void rollback(ConfigSection<?> current, Revision revision) {
        context.store().rollback(current, revision.rev(), current.mode(), context.currentActor());
        if (current.mode() == ApplyMode.REDEPLOY) context.redeployAction().ifPresent(Runnable::run);
        PanelDialogs.notify(context.translate(current.mode() == ApplyMode.RESTART ? "CsRollbackStaged" : "CsRollbackApplied"), true);
        refresh();
    }
}
