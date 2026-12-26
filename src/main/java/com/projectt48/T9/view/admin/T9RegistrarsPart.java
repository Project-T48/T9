package com.projectt48.T9.view.admin;

import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.model.CloudflareConf;
import com.projectt48.T9.model.DnsEntry;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.model.Register;
import com.projectt48.T9.service.CloudflareConfigService;
import com.projectt48.T9.service.RegisterNormalisedService;
import com.projectt48.T9.service.RegisterService;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.feedback.StatusBadge;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.form.LabelPosition;
import com.projectt48.vaadinUi.components.form.row.SelectRow;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.popup.Popup;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;
import com.vaadin.flow.component.select.Select;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static com.projectt48.T9.service.DnsConfigurationService.getAllConfigurationDNS;

/**
 * Les configurations de domaine d'un utilisateur, chez chacun de ses registrars : ajout, changement
 * de jeton, suppression, et entrées DNS. Remplace les deux modes de l'ancien écran d'enregistrement.
 */
public final class T9RegistrarsPart extends Composite<VerticalLayout> {

    private record ConfRow(RegisterNormalised registrar, String idConf, String domain, String zone, List<DnsEntry> entries) {
    }

    private final PanelContext context;
    private final CloudflareConfigService cloudflare = new CloudflareConfigService();
    private final Select<String> user = new Select<>();
    private final GridTable<ConfRow> grid;

    public T9RegistrarsPart(PanelContext context) {
        this.context = context;
        this.grid = context.table();
        getContent().setPadding(false);

        grid.addDynamicColumn(context.translate("T9PanelColRegistrar"), row -> row.registrar().getValue().getName(), "100px");
        grid.addDynamicColumn(context.translate("T9PanelDomain"), ConfRow::domain);
        grid.addDynamicColumn(context.translate("T9PanelColZone"), ConfRow::zone, "110px");
        grid.addDynamicColumn(context.translate("T9PanelColDnsCount"), row -> String.valueOf(row.entries().size()), "110px");
        grid.addComponentColumn(context.translate("registerState"), this::state);
        grid.addComponentColumn(context.translate("CsColActions"), this::actions);
        grid.setEmptyState(EmptyState.builder(context.translate("T9PanelRegistrarsEmpty")).compact(true).build());

        user.addValueChangeListener(event -> refresh());

        final List<Component> additions = new ArrayList<>();
        for (RegisterNormalised registrar : RegisterNormalised.values()) {
            additions.add(PanelDialogs.action(context.translate("T9PanelAddConfiguration") + " " + registrar.getValue().getName(),
                    ButtonClass.buttonGreen, () -> add(registrar)));
        }

        final FormComponent form = new FormComponent();
        form.add(new Rules().createTitle(context.translate("T9PanelRegistrars")),
                new SelectRow<>(context.translate("T9PanelUser"), context.translate("T9PanelUserHelp"), user).setLabelPosition(LabelPosition.ASIDE));
        form.createMultiColumnRow(additions.toArray(Component[]::new));
        form.add(grid);
        getContent().add(form);

        T9Names.fill(context, user);
    }

    private void refresh() {
        if (user.isEmpty()) {
            grid.setItems(List.of());
            return;
        }
        context.attempt(() -> {
            final String idUser = user.getValue();
            final List<ConfRow> rows = new ArrayList<>();
            for (Register register : RegisterService.getAllConfigurationRegister(idUser)) {
                final RegisterNormalised registrar = RegisterNormalised.fromIdRegister(register.getIdRegister());
                if (registrar == null) continue;
                for (String idConf : register.getListIdConf()) {
                    final DnsList dns = getAllConfigurationDNS(idUser, idConf);
                    final CloudflareConf conf = registrar == RegisterNormalised.CloudFlare ? cloudflare.getConfiguration(idUser, idConf) : null;
                    rows.add(new ConfRow(registrar, idConf,
                            dns == null || dns.getNameDomain().isEmpty() ? idConf : dns.getNameDomain(),
                            conf == null ? "" : conf.getZoneId(),
                            dns == null ? List.of() : dns.getDnsList()));
                }
            }
            grid.setItems(rows);
        });
    }

    private StatusBadge state(ConfRow row) {
        final List<DnsEntry> followed = row.entries().stream().filter(DnsEntry::isDomainVerified).toList();
        final long failing = followed.stream().filter(T9DnsGrid::needsAttention).count();
        if (failing > 0) return new StatusBadge(context.line("T9PanelOverviewFailing", failing), Tone.ERROR);
        return followed.isEmpty() ? new StatusBadge(context.translate("T9PanelOverviewNoneFollowed"), Tone.NEUTRAL)
                : new StatusBadge(context.translate("T9PanelOverviewNoFailure"), Tone.SUCCESS);
    }

    private HorizontalLayout actions(ConfRow row) {
        final HorizontalLayout actions = new HorizontalLayout(
                PanelDialogs.button(context.translate("T9PanelShowDns"), () -> context.attempt(() -> showEntries(row))));
        if (row.registrar() == RegisterNormalised.CloudFlare) {
            actions.add(PanelDialogs.button(context.translate("T9PanelEditConfiguration"), () -> edit(row)));
        }
        actions.add(PanelDialogs.button(context.translate("T9PanelDeleteConfiguration"), () ->
                PanelDialogs.confirmTyped(context, context.translate("formDeleteTitle") + " " + row.domain(),
                        row.registrar().getValue().getName() + " — " + T9Names.user(user.getValue()), context.translate("WordDelete"), () -> delete(row))));
        return actions;
    }

    private void add(RegisterNormalised registrar) {
        if (user.isEmpty()) return;
        if (registrar != RegisterNormalised.CloudFlare) {
            PanelDialogs.notify(context.translate("otherSnackbarErrorRegisterNotRecognized") + " " + registrar.getValue().getName(), false);
            return;
        }
        final String idUser = user.getValue();
        final AtomicReference<Popup> popup = new AtomicReference<>();
        popup.set(PanelDialogs.open(context, context.translate("T9PanelAddConfiguration") + " " + registrar.getValue().getName(),
                new CloudflareDomainWizard(context, idUser, idConf -> {
                    context.audit("registrar.create", idConf, idUser + " — " + registrar.getValue().getName());
                    PanelDialogs.notify(context.translate("otherSnackbarConfCreated"), true);
                    popup.get().close();
                    refresh();
                })));
    }

    /** Les entrées du domaine, dans une fenêtre : la liste se relit à sa fermeture, elles ont pu y changer. */
    private void showEntries(ConfRow row) {
        final T9DnsGrid entries = new T9DnsGrid(context, user.getValue(), row.idConf());
        entries.addDetachListener(event -> refresh());
        PanelDialogs.open(context, row.domain(), entries);
    }

    private void edit(ConfRow row) {
        final String idUser = user.getValue();
        final CloudflareConf conf = cloudflare.getConfiguration(idUser, row.idConf());
        if (conf == null) {
            PanelDialogs.notify(context.translate("otherSnackbarConfNoExist"), false);
            return;
        }
        final CloudflareRegisterForm form = new CloudflareRegisterForm(conf);
        final Popup popup = PanelDialogs.open(context, context.translate("T9PanelEditConfiguration") + " " + row.domain(), form);
        form.setFormSubmitListener(data -> context.attempt(() -> {
            final CloudflareConfigService.Result result = cloudflare.update(idUser, data);
            switch (result.outcome()) {
                case UPDATED -> {
                    context.audit("registrar.update", row.idConf(), idUser);
                    PanelDialogs.notify(context.translate("otherSnackbarConfEditSucess"), true);
                    popup.close();
                    refresh();
                    if (!result.changes().isEmpty()) T9DnsGrid.showChanges(context, result.changes());
                }
                case NOT_FOUND -> PanelDialogs.notify(context.translate("otherSnackbarConfNoExist"), false);
                case INVALID_CREDENTIALS -> PanelDialogs.notify(context.translate("otherSnackbarErrorIdentifier"), false);
                default -> PanelDialogs.notify(context.translate("otherSnackbarConfEditError"), false);
            }
        }));
    }

    private void delete(ConfRow row) {
        final String idUser = user.getValue();
        new RegisterNormalisedService<>(row.registrar()).removeConfigurationConf(idUser, row.idConf());
        context.audit("registrar.delete", row.idConf(), idUser + " — " + row.domain());
        PanelDialogs.notify(context.translate("otherSnackbarDeleteValid") + " " + row.domain(), true);
        refresh();
    }
}
