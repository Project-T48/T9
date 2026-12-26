package com.projectt48.T9.view.admin;

import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import com.projectt48.T9.model.DnsList;
import com.projectt48.T9.records.ServiceUser;
import com.projectt48.T9.service.DnsConfigurationService;
import com.projectt48.T9.service.ServiceUserService;
import com.projectt48.T9.service.UserLifecycleService;
import com.projectt48.T9.view.ddns.T9Names;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.components.feedback.Callout;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.feedback.StatusBadge;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.orderedlayout.HorizontalLayout;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

import java.util.Comparator;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Les utilisateurs du service DDNS : état, échéance, activation et suspension.
 *
 * <p>Actif ↔ suspendu passe par {@code toggleUserServiceLive}, qui arrête ou reprend l'horloge de
 * l'utilisateur sur-le-champ. Un compte expiré est réactivé pour une nouvelle période et rattaché au
 * moteur sur-le-champ.
 *
 * <p>Un utilisateur que T10 ne connaît pas est signalé, en tête du tableau, et ses données peuvent être
 * effacées ici. Rien n'est effacé sans ce geste : une base T10 remplacée ou restaurée ferait passer tous
 * les comptes pour inconnus.
 */
public final class T9ServiceUsersPart extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final GridTable<ServiceUser> grid;
    private final Div notice = new Div();
    private Set<String> withoutAccount = Set.of();

    public T9ServiceUsersPart(PanelContext context) {
        this.context = context;
        this.grid = context.table();
        getContent().setPadding(false);

        T9Names.userColumn(context, grid, ServiceUser::idUser);
        grid.addComponentColumn(context.translate("CsColStatus"), this::status);
        grid.addDynamicColumn(context.translate("T9PanelColExpire"), row -> row.expiresAt() == 0 ? "—" : PanelContext.formatTime(row.expiresAt()));
        grid.addComponentColumn(context.translate("CsColActions"), this::actions);
        grid.setSearchable(true);
        grid.setEmptyState(EmptyState.builder(context.translate("T9PanelUsersEmpty")).compact(true).build());

        final FormComponent form = new FormComponent();
        form.add(new Rules().createTitle(context.translate("T9PanelUsers")),
                PanelDialogs.action(context.translate("CsRefresh"), ButtonClass.buttonGrey, this::refresh),
                notice,
                grid);
        notice.setWidthFull();
        notice.getStyle().set("margin-bottom", "1rem");
        getContent().add(form);
        refresh();
    }

    /** L'un sous l'autre : côte à côte, ils poussaient les actions hors de l'écran. */
    private VerticalLayout status(ServiceUser row) {
        final VerticalLayout badges = new VerticalLayout(serviceStatus(row));
        badges.setPadding(false);
        badges.setSpacing("0.25rem");
        if (withoutAccount.contains(row.idUser())) {
            badges.add(new StatusBadge(context.translate("T9PanelUserUnknown"), Tone.ERROR));
        }
        return badges;
    }

    /** L'état du service pour cet utilisateur, en badge : le libellé traduit, la couleur qui le répète. */
    private StatusBadge serviceStatus(ServiceUser row) {
        final Tone tone = switch (row.status()) {
            case userEnabled -> Tone.SUCCESS;
            case userDisabledManual -> Tone.NEUTRAL;
            case userDisabledDelay -> Tone.WARNING;
        };
        return new StatusBadge(context.label(row.status()), tone);
    }

    private void refresh() {
        // à part : si T10 ne répond pas, le tableau reste utilisable et personne n'est signalé
        withoutAccount = Set.of();
        context.attempt(() -> withoutAccount = UserLifecycleService.usersWithoutAccount());
        notice.removeAll();
        if (!withoutAccount.isEmpty()) {
            notice.add(Callout.builder(Tone.WARNING, context.translate("T9PanelUserUnknownNotice"))
                    .title(context.translate("T9PanelUserUnknownTitle") + " " + withoutAccount.size())
                    .build());
        }
        context.attempt(() -> grid.setItems(ServiceUserService.getAllUsers().stream()
                .sorted(Comparator.comparing(row -> !withoutAccount.contains(row.idUser())))
                .toList()));
    }

    private HorizontalLayout actions(ServiceUser row) {
        final HorizontalLayout actions = new HorizontalLayout();
        final boolean unknown = withoutAccount.contains(row.idUser());
        // sans compte, il peut être suspendu mais pas réactivé
        if (!unknown || row.status() == UserServiceStatus.userEnabled) actions.add(serviceAction(row));
        if (unknown) {
            actions.add(PanelDialogs.button(context.translate("T9PanelUserErase"), () -> context.attempt(() -> confirmErase(row))));
        }
        return actions;
    }

    private void confirmErase(ServiceUser row) {
        final String domains = domains(row.idUser());
        PanelDialogs.confirmTyped(context, context.translate("T9PanelUserEraseTitle") + " " + row.idUser(),
                context.translate("T9PanelUserEraseConfirm") + " " + (domains.isEmpty() ? "—" : domains), context.translate("WordDelete"), () -> {
                    UserLifecycleService.eraseUserWithoutAccount(row.idUser());
                    context.audit("ddns.user.erase", row.idUser(), "compte inconnu de T10");
                    PanelDialogs.notify(context.translate("T9PanelUserErased"), true);
                    refresh();
                });
    }

    /** Un identifiant seul ne dit rien : les domaines montrent ce qui va être effacé. */
    private static String domains(String idUser) {
        return DnsConfigurationService.getAllIdConf(idUser).stream()
                .map(idConf -> {
                    final DnsList list = DnsConfigurationService.getAllConfigurationDNS(idUser, idConf);
                    return list == null || list.getNameDomain().isEmpty() ? idConf : list.getNameDomain();
                })
                .collect(Collectors.joining(", "));
    }

    private Button serviceAction(ServiceUser row) {
        return switch (row.status()) {
            case userEnabled -> PanelDialogs.button(context.translate("T9PanelUserDisable"), () ->
                    PanelDialogs.confirm(context, context.translate("T9PanelUserDisable"), T9Names.user(row.idUser()), () -> {
                        UserLifecycleService.toggleUserServiceLive(row.idUser());
                        done("ddns.user.disable", row);
                    }));
            case userDisabledManual -> PanelDialogs.button(context.translate("T9PanelUserEnable"), () ->
                    context.attempt(() -> {
                        UserLifecycleService.toggleUserServiceLive(row.idUser());
                        done("ddns.user.enable", row);
                    }));
            case userDisabledDelay -> PanelDialogs.button(context.translate("T9PanelUserEnable"), () ->
                    context.attempt(() -> {
                        UserLifecycleService.reactivate(row.idUser());
                        done("ddns.user.reactivate", row);
                    }));
        };
    }

    private void done(String action, ServiceUser row) {
        context.audit(action, row.idUser(), "état précédent : " + row.status().name());
        PanelDialogs.notify(context.translate("T9PanelUserUpdated"), true);
        refresh();
    }
}
