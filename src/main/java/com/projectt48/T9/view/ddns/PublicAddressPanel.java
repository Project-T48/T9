package com.projectt48.T9.view.ddns;

import com.projectt48.T9.service.HistoryService;
import com.projectt48.T9.view.panel.PanelContext;
import com.projectt48.vaadinUi.components.adminpanel.AdminPanel;
import com.projectt48.vaadinUi.components.adminpanel.AdminPanelItem;
import com.projectt48.vaadinUi.components.datadisplay.SpecSheet;
import com.projectt48.vaadinUi.components.feedback.Skeleton;
import com.projectt48.vaadinUi.components.feedback.Tone;
import com.projectt48.vaadinUi.utils.FontAwesomeIcon;
import com.projectt48.vaadinUi.utils.FontAwesomeStyle;
import com.vaadin.flow.component.Composite;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Span;

import java.util.List;

/** L'adresse publique vers laquelle T9 fait pointer les entrées d'un compte, demandée aux services qu'il a choisis. */
public final class PublicAddressPanel extends Composite<AdminPanel> {

    private final PanelContext context;
    private final String idUser;
    private final Span ipV4 = new Span();
    private final Span ipV6 = new Span();
    private final Span checkedAt = new Span();
    private int awaitedAnswers;
    private boolean addressFound;

    public PublicAddressPanel(PanelContext context, String idUser) {
        this.context = context;
        this.idUser = idUser;
        getContent().addContent(new SpecSheet()
                        .add("IPv4", () -> List.of(ipV4))
                        .add("IPv6", () -> List.of(ipV6))
                        .add(context.translate("T9PanelOverviewCheckedAt"), () -> List.of(checkedAt)))
                .add(AdminPanelItem.of(context.translate("T9PanelOverviewCheckAgain"),
                        context.translate("T9PanelOverviewCheckAgainHelp"), this::lookUp));
        lookUp();
    }

    @Override
    protected AdminPanel initContent() {
        return panel(context.translate("T9PanelOverviewAddress"), "globe");
    }

    /** Un panneau de vue d'ensemble : la réponse d'abord, les liens ensuite, et la page défile plutôt que lui. */
    public static AdminPanel panel(String title, String icon) {
        final AdminPanel panel = new AdminPanel(title)
                .setIcon(FontAwesomeIcon.of(FontAwesomeStyle.SOLID, icon))
                .setContentFirst(true);
        panel.getStyle().set("--admin-panel-items-height", "none").set("--admin-panel-description-height", "none");
        return panel;
    }

    public PublicAddressPanel add(AdminPanelItem item) {
        getContent().add(item);
        return this;
    }

    private void lookUp() {
        if (awaitedAnswers > 0) return;
        awaitedAnswers = 2;
        addressFound = false;
        getContent().setStatus(null, Tone.NEUTRAL);
        checkedAt.setText("—");
        final UI ui = UI.getCurrent();
        lookUp(ui, true, ipV4, "settingNoIPv4");
        lookUp(ui, false, ipV6, "settingNoIPv6");
    }

    private void lookUp(UI ui, boolean ipv4, Span shown, String missingKey) {
        shown.removeAll();
        shown.add(Skeleton.rect("10rem", "1.2em").setLabel(Skeleton.LABEL_LOADING, context.translate("UiLoading")));
        PublicIpLookup.start(ui, idUser, ipv4, found -> {
            shown.setText(found == null ? context.translate(missingKey) : withDate(found, ipv4));
            addressFound |= found != null;
            if (--awaitedAnswers > 0) return;
            checkedAt.setText(PanelContext.formatTime(System.currentTimeMillis()));
            if (!addressFound) getContent().setStatus(context.translate("T9PanelOverviewNoAddress"), Tone.ERROR);
        });
    }

    /** L'adresse, et depuis quand les fournisseurs donnent la même. */
    private String withDate(String address, boolean ipv4) {
        return HistoryService.latestAddress(ipv4)
                .map(latest -> context.translate("T9PanelOverviewSince").formatted(address, PanelContext.formatTime(latest.since())))
                .orElse(address);
    }
}
