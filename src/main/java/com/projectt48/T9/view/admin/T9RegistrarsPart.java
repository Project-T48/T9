package com.projectt48.T9.view.admin;

import com.projectt48.T9.enums.RegisterNormalised;
import com.projectt48.T9.model.CloudflareConf;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.model.Register;
import com.projectt48.T9.service.CloudflareConfigService;
import com.projectt48.T9.service.RegisterNormalisedService;
import com.projectt48.T9.service.RegisterService;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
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

import static com.projectt48.T9.service.DnsConfigurationService.getAllConfigurationDNS;

/**
 * Les configurations de domaine d'un utilisateur, chez chacun de ses registrars : ajout, changement
 * de jeton, suppression, et entrées DNS. Remplace les deux modes de l'ancien écran d'enregistrement.
 */
public final class T9RegistrarsPart extends Composite<VerticalLayout> {

    private record ConfRow(RegisterNormalised registrar, String idConf, String domain, String zone, int dnsCount) {
    }

    private static final String DELETE_WORD = "DELETE";

    private final PanelContext context;
    private final CloudflareConfigService cloudflare = new CloudflareConfigService();
    private final Select<String> user = new Select<>();
    private final GridTable<ConfRow> grid = new GridTable<>();

    public T9RegistrarsPart(PanelContext context) {
        this.context = context;
        getContent().setPadding(false);

        grid.addDynamicColumn(context.translate("T9PanelColRegistrar"), row -> row.registrar().getValue().getName());
        grid.addDynamicColumn(context.translate("T9PanelDomain"), ConfRow::domain);
        grid.addDynamicColumn(context.translate("T9PanelColZone"), ConfRow::zone);
        grid.addDynamicColumn(context.translate("T9PanelColDnsCount"), row -> String.valueOf(row.dnsCount()));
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

        final List<String> users = T9UserSelect.users(context);
        user.setItems(users);
        if (!users.isEmpty()) user.setValue(users.getFirst());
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
                            dns == null ? 0 : dns.getDnsList().size()));
                }
            }
            grid.setItems(rows);
        });
    }

    private HorizontalLayout actions(ConfRow row) {
        final HorizontalLayout actions = new HorizontalLayout(
                PanelDialogs.button(context.translate("T9PanelShowDns"), () -> context.attempt(() ->
                        PanelDialogs.open(context, row.domain(), new T9DnsGrid(context, user.getValue(), row.idConf())))));
        if (row.registrar() == RegisterNormalised.CloudFlare) {
            actions.add(PanelDialogs.button(context.translate("T9PanelEditConfiguration"), () -> edit(row)));
        }
        actions.add(PanelDialogs.button(context.translate("T9PanelDeleteConfiguration"), () ->
                PanelDialogs.confirmTyped(context, context.translate("formDeleteTitle") + " " + row.domain(),
                        row.registrar().getValue().getName() + " — " + row.idConf(), DELETE_WORD, () -> delete(row))));
        return actions;
    }

    private void add(RegisterNormalised registrar) {
        if (user.isEmpty()) return;
        if (registrar != RegisterNormalised.CloudFlare) {
            PanelDialogs.notify(context.translate("otherSnackbarErrorRegisterNotRecognized") + " " + registrar.getValue().getName(), false);
            return;
        }
        final String idUser = user.getValue();
        final CloudflareRegisterForm form = new CloudflareRegisterForm(registrar.getValue().getIdRegister());
        final Popup popup = PanelDialogs.open(context, context.translate("T9PanelAddConfiguration") + " " + registrar.getValue().getName(), form);
        form.setFormSubmitListener(data -> context.attempt(() -> {
            final CloudflareConfigService.Result result = cloudflare.create(idUser, data.getZoneId(), data.getTokenAuth());
            switch (result.outcome()) {
                case CREATED -> {
                    context.audit("registrar.create", result.idConf(), idUser + " — " + registrar.getValue().getName());
                    PanelDialogs.notify(context.translate("otherSnackbarConfCreated"), true);
                    popup.close();
                    refresh();
                }
                case ALREADY_EXISTS -> PanelDialogs.notify(context.translate("otherSnackbarConfExitPart0") + result.idConf()
                        + "\" " + context.translate("otherSnackbarConfExitPart1"), false);
                case INVALID_CREDENTIALS -> PanelDialogs.notify(context.translate("otherSnackbarErrorIdentifier"), false);
                default -> PanelDialogs.notify(context.translate("otherSnackbarErrorCritical"), false);
            }
        }));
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
