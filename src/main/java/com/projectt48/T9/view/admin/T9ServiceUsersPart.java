package com.projectt48.T9.view.admin;

import com.projectt48.T9.records.ServiceUser;
import com.projectt48.T9.service.ServiceUserService;
import com.projectt48.T9.service.UserLifecycleService;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.T9.view.panel.PanelDialogs;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.ButtonClass;
import com.projectt48.vaadinUi.vaadinComposant.formcomposant.FormComposant;
import com.projectt48.vaadinUi.vaadinComposant.gridtable.GridTable;
import com.projectt48.vaadinUi.vaadinComposant.rules.Rules;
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
        grid.addDynamicColumn(context.translate("CsColStatus"), row -> context.translate("T9PanelStatus_" + row.status().name()));
        grid.addDynamicColumn(context.translate("T9PanelColExpire"), row -> row.expiresAt() == 0 ? "—" : PanelContext.formatTime(row.expiresAt()));
        grid.addComponentColumn(context.translate("CsColActions"), this::action);

        final FormComposant form = new FormComposant();
        form.add(new Rules().createTitle(context.translate("T9PanelUsers")),
                PanelDialogs.button(context.translate("CsRefresh"), ButtonClass.buttonGrey, this::refresh),
                grid);
        getContent().add(form);
        refresh();
    }

    private void refresh() {
        context.attempt(() -> grid.setItems(ServiceUserService.getAllUsers()));
    }

    private Button action(ServiceUser row) {
        return switch (row.status()) {
            case userEnabled -> PanelDialogs.button(context.translate("T9PanelUserDisable"), ButtonClass.buttonRed, () ->
                    PanelDialogs.confirm(context, context.translate("T9PanelUserDisable"), row.idUser(), () -> {
                        UserLifecycleService.toggleUserServiceLive(row.idUser());
                        done("ddns.user.disable", row);
                    }));
            case userDisabledManual -> PanelDialogs.button(context.translate("T9PanelUserEnable"), ButtonClass.buttonGreen, () ->
                    context.attempt(() -> {
                        UserLifecycleService.toggleUserServiceLive(row.idUser());
                        done("ddns.user.enable", row);
                    }));
            case userDisabledDelay -> PanelDialogs.button(context.translate("T9PanelUserEnable"), ButtonClass.buttonGreen, () ->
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
