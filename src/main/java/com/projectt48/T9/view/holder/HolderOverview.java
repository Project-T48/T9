package com.projectt48.T9.view.holder;

import com.projectt48.T9.db.ServiceUserDataBase.UserServiceStatus;
import com.projectt48.T9.enums.LogChannel;
import com.projectt48.T9.enums.SyncState;
import com.projectt48.T9.interfaces.UpdateServiceListener;
import com.projectt48.T9.records.Countdown;
import com.projectt48.T9.records.DnsSummary;
import com.projectt48.T9.records.ServiceUser;
import com.projectt48.T9.service.DnsConfigurationService;
import com.projectt48.T9.service.ServiceUserService;
import com.projectt48.T9.service.UpdateService;
import com.projectt48.T9.view.ddns.PublicAddressPanel;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.logFacility.LogAPI;
import com.projectt48.vaadinUi.components.adminpanel.AdminPanel;
import com.projectt48.vaadinUi.components.datadisplay.SpecSheet;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.vaadin.flow.component.AttachEvent;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.DetachEvent;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;

import java.util.List;

/** Où en est le service pour un titulaire : ses mises à jour, suivies en direct, et son adresse publique. */
final class HolderOverview extends Composite<Div> implements UpdateServiceListener {

    private final PanelContext context;
    private final String idUser;
    private final AdminPanel updates;
    private final Span lastSuccess = new Span();
    private final Span nextUpdate = new Span("—");
    private final Span followed = new Span();
    private final Span activeUntil = new Span();

    HolderOverview(PanelContext context, String idUser) {
        this.context = context;
        this.idUser = idUser;
        getContent().getStyle()
                .set("display", "grid")
                .set("grid-template-columns", "repeat(auto-fit, minmax(min(100%, 21rem), 1fr))")
                .set("gap", "var(--space-4)");
        updates = PublicAddressPanel.panel(context.translate("T9PanelOverviewUpdates"), "gears")
                .addContent(new SpecSheet()
                        .add(context.translate("T9PanelOverviewLastSuccess"), () -> List.of(lastSuccess))
                        .add(context.translate("T9PanelColRemaining"), () -> List.of(nextUpdate))
                        .add(context.translate("T9PanelHolderFollowed"), () -> List.of(followed))
                        .add(context.translate("T9PanelHolderActiveUntil"), () -> List.of(activeUntil)));
        getContent().add(updates, new PublicAddressPanel(context, idUser));
        context.attempt(this::refresh);
    }

    /** Aussi appelé par la liste des domaines : c'est elle qui sait quand l'un des siens a changé. */
    void refresh() {
        final DnsSummary summary = DnsConfigurationService.summary(idUser);
        lastSuccess.setText(summary.lastSuccess() == 0 ? context.translate("T9PanelOverviewNever")
                : PanelContext.formatTime(summary.lastSuccess()));
        followed.setText(String.valueOf(summary.followed()));

        final ServiceUser user = ServiceUserService.getUser(idUser).orElse(null);
        final boolean active = user != null && user.status() == UserServiceStatus.userEnabled;
        activeUntil.setText(active ? PanelContext.formatTime(user.expiresAt()) : "—");

        // ce qui empêche tout le reste d'abord
        if (!active) {
            updates.setStatus(context.translate("T9PanelHolderSuspended"), Tone.WARNING);
        } else if (!UpdateService.getInstanceUpdateService().isServiceRunning()) {
            updates.setStatus(context.label(SyncState.STOPPED), Tone.WARNING);
        } else if (!summary.failing().isEmpty()) {
            updates.setStatus(context.line("T9PanelOverviewFailing", summary.failing().size()), Tone.ERROR);
        } else if (summary.followed() == 0) {
            updates.setStatus(context.translate("T9PanelOverviewNoneFollowed"), Tone.NEUTRAL);
        } else {
            updates.setStatus(context.translate("T9PanelOverviewNoFailure"), Tone.SUCCESS);
        }
    }

    // ---------------------------------------------------------------- suivi du moteur

    /** Le moteur appelle depuis son propre fil, sans session : lire et traduire se fait dans celui de l'écran. */
    private void follow() {
        getUI().ifPresent(ui -> ui.access(() -> {
            try {
                refresh();
            } catch (IllegalStateException unreadable) {
                // l'écran garde ses derniers chiffres, et reste abonné au moteur
                LogAPI.warnFor(LogChannel.APPLICATION, LogChannel.globalLog.getValue(), "espace du titulaire non actualisé : " + unreadable.getMessage());
            }
        }));
    }

    @Override
    public void onStatusChanged(SyncState newStatus) {
        // les états d'un cycle ne concernent que les comptes qu'il traite : seuls l'arrêt et la reprise comptent ici
        if (newStatus == SyncState.STOPPED || newStatus == SyncState.IDLE) follow();
    }

    @Override
    public void onCountdownTick(Countdown snapshot) {
        final Long remaining = snapshot.remainingSeconds().get(idUser);
        final boolean counting = remaining != null && UpdateService.getInstanceUpdateService().isServiceRunning();
        final String text = counting ? PanelContext.formatDuration(remaining) : "—";
        getUI().ifPresent(ui -> ui.access(() -> nextUpdate.setText(text)));
    }

    @Override
    protected void onAttach(AttachEvent event) {
        super.onAttach(event);
        UpdateService.getInstanceUpdateService().addListener(this);
    }

    @Override
    protected void onDetach(DetachEvent event) {
        UpdateService.getInstanceUpdateService().removeListener(this);
        super.onDetach(event);
    }
}
