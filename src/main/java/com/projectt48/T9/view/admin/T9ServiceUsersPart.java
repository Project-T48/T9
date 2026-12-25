package com.projectt48.T9.view.admin;

import com.projectt48.T9.records.ServiceUser;
import com.projectt48.T9.service.ServiceUserService;
import com.projectt48.T9.service.UserLifecycleService;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.components.feedback.EmptyState;
import com.projectt48.vaadinUi.components.feedback.StatusBadge;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.components.form.ButtonClass;
import com.projectt48.vaadinUi.components.form.FormComponent;
import com.projectt48.vaadinUi.components.gridtable.GridTable;
import com.projectt48.vaadinUi.components.rules.Rules;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.orderedlayout.VerticalLayout;

/**
 * Les utilisateurs du service DDNS : état, échéance, activation et suspension.
 *
 * <p>Actif ↔ suspendu passe par {@code toggleUserServiceLive}, qui arrête ou reprend l'horloge de
 * l'utilisateur sur-le-champ. Un compte expiré est réactivé pour une nouvelle période et rattaché au
 * moteur sur-le-champ.
 */
public final class T9ServiceUsersPart extends Composite<VerticalLayout> {

    private final PanelContext context;
    private final GridTable<ServiceUser> grid = new GridTable<>();

    public T9ServiceUsersPart(PanelContext context) {
        this.context = context;
        getContent().setPadding(false);

        grid.addDynamicColumn(context.translate("T9PanelColUser"), ServiceUser::idUser);
        grid.addComponentColumn(context.translate("CsColStatus"), this::status);
        grid.addDynamicColumn(context.translate("T9PanelColExpire"), row -> row.expiresAt() == 0 ? "—" : PanelContext.formatTime(row.expiresAt()));
        grid.addComponentColumn(context.translate("CsColActions"), this::action);
        grid.setEmptyState(EmptyState.builder(context.translate("T9PanelUsersEmpty")).compact(true).build());

        final FormComponent form = new FormComponent();
        form.add(new Rules().createTitle(context.translate("T9PanelUsers")),
                PanelDialogs.action(context.translate("CsRefresh"), ButtonClass.buttonGrey, this::refresh),
                grid);
        getContent().add(form);
        refresh();
    }

    /** L'état du service pour cet utilisateur, en badge : le libellé traduit, la couleur qui le répète. */
    private StatusBadge status(ServiceUser row) {
        final Tone tone = switch (row.status()) {
            case userEnabled -> Tone.SUCCESS;
            case userDisabledManual -> Tone.NEUTRAL;
            case userDisabledDelay -> Tone.WARNING;
        };
        return new StatusBadge(context.translate("T9PanelStatus_" + row.status().name()), tone);
    }

    private void refresh() {
        context.attempt(() -> grid.setItems(ServiceUserService.getAllUsers()));
    }

    private Button action(ServiceUser row) {
        return switch (row.status()) {
            case userEnabled -> PanelDialogs.button(context.translate("T9PanelUserDisable"), () ->
                    PanelDialogs.confirm(context, context.translate("T9PanelUserDisable"), row.idUser(), () -> {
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
